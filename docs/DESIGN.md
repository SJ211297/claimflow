# ClaimFlow 설계 문서 (DESIGN.md)

> 이 문서는 구현 계획과 설계 의도를 정리한 작업 지침입니다. 실제 구현 현황은 README.md에 기록합니다. 구현하면서 설계가 바뀌면 이 문서도 함께 고칩니다.

> 보험 Core 업무 중 **보험금 청구 → 서류 보완 → 지급심사 → 지급**까지의 흐름을 Java/Spring Boot로 구현한 사이드 프로젝트입니다.
> 대용량 지급 정산 배치, 외부 기관 연계의 정합성 처리, 개인정보 보호, CI 파이프라인, 그리고 **AI 에이전트가 안전하게 호출할 수 있는 조회 API**까지 다룹니다.

---

## 1. 왜 만들었나

실무에서 외부 시스템과 연동하며 같은 문제를 반복해서 겪었습니다.

- **외부 호출은 성공했는데 DB 저장이 실패하면?** 두 시스템의 상태가 어긋납니다. (SKT ADXP 연동 프로젝트)
- **배포 요청만 기록하고 실제 결과를 확인하지 않으면?** DB 상태와 실제 상태가 달라집니다. (하나은행 AI 플랫폼)
- **수십만 건 데이터를 한 번에 메모리에 올리면?** 서버가 내려갑니다. (방위사업청 원가 시스템)

보험금 지급은 이 세 문제가 모두 모이는 업무입니다. 병원 서류를 외부에서 받아 오고, 상태가 정확해야 하며, 매일 대량의 지급 건을 정산해야 합니다. 실무 회고에서 "다음에는 이렇게 하겠다"고 정리한 해법을 이 프로젝트에서 직접 구현했습니다.

---

## 2. 핵심 기능

| 기능 | 설명 | 다루는 기술 주제 |
|---|---|---|
| 청구 접수·심사 API | 청구 접수부터 지급까지 상태 흐름을 가진 REST API | 도메인 설계, 상태 전이 규칙, 동시성 제어 |
| 외부 서류 연계 | 가상 병원 API에서 진단서를 받아 오고, 실패 시 재시도와 정합성 점검 | Outbox 패턴, 멱등성, 보상 처리, Reconcile 배치 |
| 지급 정산 배치 | 승인된 청구 수십만 건을 매일 정산해 지급 내역 생성 | Spring Batch, Chunk 처리, 재시작 |
| 공통 모듈 | 개인정보 마스킹, 감사 로그, 공통 응답·예외 처리 | 공통 Framework, 금융보안 |
| 심사자 화면 | 청구 목록, 상세, 승인·반려 화면 | React, TypeScript |
| 고객 화면 | 청구 접수, 진행 상태 확인, 보완 서류 제출 화면 | React, TypeScript, 멱등성 |
| AI 에이전트용 조회 API | 고객이 AI 비서를 통해 "내 청구 진행 상황"을 조회 | MCP, 권한 최소화, 감사 로그 |
| CI 파이프라인 | 푸시할 때마다 테스트·빌드 자동 실행 | GitHub Actions, Testcontainers |

---

## 3. 아키텍처

```mermaid
flowchart LR
    subgraph Client
        WEB[심사자·고객 화면<br/>React]
        AGENT[AI 에이전트<br/>MCP Client]
    end

    subgraph ClaimFlow
        API[claim-api<br/>Spring Boot]
        MCP[agent-gateway<br/>MCP Server]
        BATCH[claim-batch<br/>Spring Batch]
        CORE[claim-core<br/>도메인·DB 접근]
        COMMON[common<br/>마스킹·감사로그·공통응답]
    end

    DB[(Oracle)]
    HOSP[mock-hospital<br/>가상 병원 서류 API]

    WEB -->|REST| API
    AGENT -->|조회 전용| MCP
    MCP -->|REST| API
    API -.uses.-> CORE
    BATCH -.uses.-> CORE
    CORE --> DB
    BATCH -->|Outbox 처리·재시도| HOSP
    API -.uses.-> COMMON
    BATCH -.uses.-> COMMON
```

- **claim-core**: claim-api와 claim-batch가 함께 쓰는 청구 도메인 규칙, DB 접근, Flyway 마이그레이션
- **claim-api**: 청구·심사 REST API와 접수·심사 흐름
- **claim-batch**: 지급 정산 배치, Outbox 이벤트 처리, Reconcile 배치
- **agent-gateway**: AI 에이전트 전용 MCP 서버. 조회만 가능하고, 반드시 claim-api를 거쳐 데이터에 접근합니다
- **mock-hospital**: 외부 병원 서류 API를 흉내 내는 가상 서버. 일정 확률로 실패·지연을 일으켜 장애 상황을 재현합니다
- **common**: claim-api와 claim-batch가 공유하는 마스킹, 감사 로그, 공통 응답·예외 처리

---

## 4. 도메인: 청구 상태 흐름

```mermaid
stateDiagram-v2
    [*] --> RECEIVED: 청구 접수
    RECEIVED --> DOC_REQUESTED: 서류 부족
    DOC_REQUESTED --> UNDER_REVIEW: 서류 보완 완료
    RECEIVED --> UNDER_REVIEW: 서류 수신 완료
    UNDER_REVIEW --> DOC_REQUESTED: 심사 중 서류 부족 발견
    UNDER_REVIEW --> APPROVED: 지급 승인
    UNDER_REVIEW --> REJECTED: 부지급
    APPROVED --> PAID: 지급 정산 완료
    REJECTED --> [*]
    PAID --> [*]
```

| 상태 | 의미 |
|---|---|
| RECEIVED | 청구 접수 |
| DOC_REQUESTED | 서류 보완 요청 |
| UNDER_REVIEW | 심사 중 |
| APPROVED | 지급 승인 |
| REJECTED | 부지급 |
| PAID | 지급 완료 |

**설계 원칙**
- 상태 전이는 도메인 객체(`Claim`)의 메서드로만 가능합니다. 허용되지 않은 전이는 예외를 던집니다. 예: `REJECTED → APPROVED`
- 모든 상태 변경은 `claim_status_history`에 남겨 **누가, 언제, 왜** 바꿨는지 추적합니다.
- 심사자 두 명이 같은 청구를 동시에 승인하는 일을 막기 위해 **낙관적 락**(`version` 컬럼)을 씁니다.
- 접수할 때는 계약이 유효한지(`ACTIVE`)만 확인하고, 청구 금액이 보장 한도를 넘어도 접수합니다. 승인할 때 승인 금액을 **청구 금액과 보장 한도 중 작은 값**까지로 제한합니다.
- 승인 한도는 청구 1건 기준입니다. 같은 계약의 누적 지급액은 아직 확인하지 않습니다.

---

## 5. API 설계

### 로그인

| Method | Path | 설명 |
|---|---|---|
| POST | `/api/v1/auth/login` | 로그인 (폼 형식 `username`, `password`). 세션 쿠키와 CSRF 토큰을 받음 |
| GET | `/api/v1/auth/me` | 로그인한 계정과 CSRF 토큰 조회 |
| POST | `/api/v1/auth/logout` | 로그아웃 |

로그인을 뺀 모든 POST 요청은 `X-CSRF-TOKEN` 헤더에 토큰을 함께 보내야 합니다. 주소마다 쓸 수 있는 역할이 정해져 있습니다(`/claims`·`/policies` 고객, `/review` 심사자, `/admin` 관리자).

### 청구 (고객)

| Method | Path | 설명 |
|---|---|---|
| POST | `/api/v1/claims` | 청구 접수 (`Idempotency-Key` 헤더 필수) |
| GET | `/api/v1/policies` | 본인 계약 목록 (접수할 때 고르기) |
| GET | `/api/v1/claims?page=0` | 본인 청구 목록 (최근 접수 순) |
| GET | `/api/v1/claims/{claimNo}` | 본인 청구 상세 조회 (서류, 진행 과정, 서류를 낼 수 있는지 포함). 남의 청구는 없는 청구와 똑같이 404 |
| POST | `/api/v1/claims/{claimNo}/documents` | 서류 제출 (서류 종류만 기록, `RECEIVED`·`DOC_REQUESTED`에서만 가능). 상태는 심사자가 `start-review`로 바꿈 |

### 심사 (심사자)

| Method | Path | 설명 |
|---|---|---|
| GET | `/api/v1/review/claims?status=UNDER_REVIEW&page=0` | 심사 대기 목록 |
| GET | `/api/v1/review/claims/{claimNo}` | 청구 상세 조회 (마스킹된 고객 정보, 서류, 처리 이력, 승인 한도, 다음에 가능한 상태 포함) |
| POST | `/api/v1/review/claims/{claimNo}/start-review` | 서류 확인 완료, 심사 시작 |
| POST | `/api/v1/review/claims/{claimNo}/approve` | 지급 승인 |
| POST | `/api/v1/review/claims/{claimNo}/reject` | 부지급 (사유 필수) |
| POST | `/api/v1/review/claims/{claimNo}/request-documents` | 서류 보완 요청 |

### 감사 로그 (관리자)

| Method | Path | 설명 |
|---|---|---|
| GET | `/api/v1/admin/audit-logs?beforeId=100&size=20` | 감사 로그 최신순 조회 (키셋 방식) |

### 공통 응답 형식

```json
{
  "success": true,
  "data": { "claimNo": "CL-20261224-000123", "status": "UNDER_REVIEW" },
  "error": null,
  "traceId": "8f3c2a..."
}
```

**멱등성**: 고객이 네트워크 문제로 "청구하기"를 두 번 눌러도 청구가 한 건만 생기도록, `Idempotency-Key`를 `idempotency_key` 테이블에 저장하고 같은 키의 요청에는 처음 결과를 그대로 돌려줍니다. 키와 청구는 같은 트랜잭션에 저장하므로 접수가 실패하면 키도 롤백되어 다시 시도할 수 있습니다. 같은 키로 다른 내용을 보내면 422로 거절합니다. 키는 고객별로 구분하므로, 다른 고객이 같은 키를 보내도 서로 영향을 주지 않습니다.

---

## 6. 데이터 모델

```mermaid
erDiagram
    CUSTOMER ||--o{ POLICY : "가입"
    POLICY ||--o{ CLAIM : "청구"
    CLAIM ||--o{ CLAIM_DOCUMENT : "첨부"
    CLAIM ||--o{ CLAIM_STATUS_HISTORY : "이력"
    CLAIM ||--o| PAYMENT : "지급"
    CLAIM ||--o{ OUTBOX_EVENT : "연계 이벤트"
```

| 테이블 | 주요 컬럼 |
|---|---|
| customer | id, name, rrn_encrypted(주민번호 암호화), phone, created_at |
| policy | id, customer_id, product_code, coverage_amount, status |
| claim | id, claim_no, policy_id, status, claim_amount, approved_amount, version, created_at |
| claim_document | id, claim_id, doc_type, source(HOSPITAL/CUSTOMER), received_at |
| claim_status_history | id, claim_id, from_status, to_status, actor, reason, changed_at |
| payment | id, claim_id, amount, paid_at, batch_job_id |
| outbox_event | id, request_id, aggregate_id, event_type, payload, status(PENDING/DONE/FAILED), retry_count, next_retry_at, last_error, failure_type(EXHAUSTED/REJECTED), reconcile_count, version, created_at, processed_at |
| idempotency_key | customer_id, idem_key, request_hash, response_body, created_at |
| audit_log | id, actor, channel(WEB/API/AI_AGENT), action, target, result(SUCCESS/FAILURE), masked_detail, created_at |
| user_account | id, username, password_hash(BCrypt), role(CUSTOMER/REVIEWER/ADMIN), customer_id(고객 계정만), created_at |
| agent_token | id, username, name, token_hash(SHA-256), created_at, expires_at, last_used_at, revoked_at |

---

## 7. 외부 연계와 정합성 (이 프로젝트의 핵심)

청구가 접수되면 병원에 진단서를 요청해야 합니다. 그런데 **DB 저장과 외부 API 호출은 하나의 트랜잭션으로 묶을 수 없습니다.** DB는 롤백할 수 있지만, 이미 나간 외부 호출은 되돌릴 수 없기 때문입니다.

### 해결: Outbox 패턴 + Reconcile 배치

```mermaid
sequenceDiagram
    participant C as 고객
    participant API as claim-api
    participant DB as Oracle
    participant W as Outbox Worker
    participant H as mock-hospital

    C->>API: 청구 접수
    API->>DB: claim 저장 + outbox_event 저장 (같은 트랜잭션)
    API-->>C: 접수 완료
    W->>DB: PENDING 이벤트 조회
    W->>H: 진단서 요청
    alt 성공
        H-->>W: 진단서
        W->>DB: claim_document 저장, 이벤트 DONE
    else 실패·타임아웃
        W->>DB: retry_count 증가, next_retry_at 지연 (지수 백오프)
    end
```

1. **같은 트랜잭션에 기록**: 청구와 "병원에 서류를 요청하라"는 이벤트를 함께 저장합니다. 둘 다 저장되거나 둘 다 안 됩니다.
2. **별도 워커가 처리**: 워커가 이벤트를 읽어 외부 API를 호출합니다. 실패하면 점점 간격을 늘려 다시 시도합니다.
3. **타임아웃은 "실패"가 아니라 "결과 모름"**: 병원 쪽에서는 이미 처리됐을 수 있습니다. 그래서 재시도할 때 같은 요청 ID를 보내 중복 처리를 막습니다. 요청 자체가 잘못된 오류(4xx)는 다시 보내도 같으므로 재시도하지 않고 `FAILED`로 남깁니다.
4. **호출 중에는 트랜잭션을 열지 않음**: 워커는 이벤트의 `next_retry_at`을 미뤄 잠시 맡은 뒤 병원을 호출합니다. 워커가 죽으면 그 시각이 지난 뒤 다른 워커가 이어받고, 늦게 돌아온 워커의 결과는 `version`이 달라 저장되지 않습니다.
5. **늦게 온 서류**: 심사 중(`UNDER_REVIEW`)에 도착한 병원 서류는 저장합니다. 승인·부지급·지급이 끝난 청구라면 저장하지 않고 이벤트만 완료합니다.
6. **Reconcile 배치**: 심사가 끝나지 않은 청구만 대상으로, 스스로 풀리지 않는 건을 찾아 맞춥니다.
   - 일시적인 장애로 재시도를 다 쓴 이벤트(`EXHAUSTED`)는 되살립니다. 끝없이 반복하지 않도록 3번까지만 합니다.
   - 접수한 지 30분이 지났는데 요청 기록이 없는 청구에는 요청을 새로 만듭니다.
   - 요청이 잘못돼 거절된 이벤트(`REJECTED`), 3번 되살려도 실패한 이벤트, 밀려 있는 이벤트는 경고 로그로 알립니다.

> 실무에서 콜백 유실과 외부 연계 불일치를 겪으며 회고로 남겼던 "주기적으로 실제 상태를 확인해 맞추는 장치"를 직접 구현한 부분입니다.

---

## 8. 지급 정산 배치

매일 밤 `APPROVED` 상태의 청구를 모아 지급 내역을 만들고 `PAID`로 바꿉니다.

| 항목 | 설계 |
|---|---|
| 처리 방식 | Spring Batch Chunk 처리 (Reader → Processor → Writer, chunk size 1,000) |
| Reader | 페이징 대신 **커서/키셋 방식**으로 읽어, 대용량에서도 뒤로 갈수록 느려지지 않게 함 |
| 재시작 | 중간에 실패하면 마지막으로 성공한 chunk 다음부터 재시작 |
| 중복 방지 | `payment.claim_id`에 유니크 제약을 걸어 같은 청구가 두 번 지급되지 않게 함 |
| 성능 측정 | 더미 데이터 50만 건 기준 처리 시간을 README에 기록 |

> 방위사업청에서 수십만 행 엑셀 다운로드로 OOM 장애를 겪은 경험에서, "전부 메모리에 올리지 않고 나눠서 처리한다"는 원칙을 배치 설계에 그대로 적용했습니다.

---

## 9. 보안·컴플라이언스

- **개인정보 마스킹**: 응답 DTO의 필드에 `@Masked(type = RRN)` 같은 어노테이션을 붙이면 JSON으로 나갈 때 자동으로 가려집니다. 예: `900101-1******`. 형식이 예상과 다르면 전체를 가립니다.
- **저장 시 암호화**: 주민등록번호는 AES-256-GCM으로 암호화해서 저장합니다. 키는 환경변수(`PII_ENCRYPTION_KEY`)로 받고, 주민번호를 다루는 `claim-api`에만 줍니다.
- **감사 로그**: 심사 승인·반려, 개인정보 조회 같은 중요 행위는 AOP로 `audit_log`에 자동 기록합니다. 채널(WEB/API/AI_AGENT)도 함께 남깁니다. 성공 기록은 실제 작업과 같은 트랜잭션에 저장해 기록 없이 처리되는 일을 막고, 실패한 시도와 로그인도 기록합니다.
- **권한**: `CUSTOMER`, `REVIEWER`, `ADMIN` 역할을 구분합니다. 고객은 본인 청구만 볼 수 있습니다. 관리자는 감사 로그만 조회하며 심사 권한은 없습니다.
- **로그인 시도 제한**: 같은 IP에서 같은 아이디로 5번 실패하면 10분 동안 막습니다. 아이디만으로 막으면 남의 로그인을 일부러 막을 수 있어 IP와 함께 셉니다.
- **HTTPS**: 공개 서버는 `prod` 프로필로 실행해 세션 쿠키를 HTTPS로만 보냅니다.
- **공개 데모**: 회원가입은 두지 않습니다. 심사자는 회사가 계정을 발급하는 직원이고, 공개 사이트에 실제 개인정보가 모이는 것도 막기 위해서입니다. 대신 `demo` 프로필에서 고객과 심사자 계정을 하나씩만 로그인 화면에 공개하고, 다른 계정은 비밀번호를 다르게 합니다.
- **접수량 제한**: 공개 데모에서는 누구나 접수할 수 있으므로, 고객 한 명이 하루에 접수할 수 있는 청구를 100건으로 막습니다(`claim.daily-limit-per-customer`, 데모가 아니면 제한 없음). 서류는 어디서나 청구 한 건에 20개까지만 받습니다.
- **데모 데이터 초기화**: 서버를 켤 때와 매일 새벽 4시에 청구 데이터를 처음 상태로 되돌립니다. 접속한 DB 계정이 `CLAIMFLOW_DEMO`일 때만 지우며, 아니면 서버 시작을 멈춥니다. 감사 로그는 지우지 않습니다.
- **고객에게 보이는 이력**: 심사자의 계정 이름은 빼고, 사유는 고객에게 알리려고 쓴 서류 보완 요청과 부지급 사유만 보여 줍니다.
- **행위자**: 요청에 적힌 이름이 아니라 로그인한 계정을 이력과 감사 로그에 남깁니다.
- **로그 마스킹**: 애플리케이션 로그에도 개인정보가 찍히지 않도록 마스킹을 적용합니다. 예외 메시지까지 포함한 완성된 로그 한 건을 출력 직전에 가립니다. 이름은 일반 단어와 구분할 수 없어 찾지 못하므로, 개인정보를 담는 객체의 `toString`에서 값을 빼 둡니다.
- **더미 주민번호**: 존재하지 않는 날짜(2월 30일)로 만들어 실제 사람의 번호와 겹치지 않게 합니다.

---

## 10. AI 에이전트 연동 (MCP)

AI 비서가 고객을 대신해 보험 서비스를 이용하는 시대를 가정했습니다. 고객이 AI 비서에게 "내 보험금 청구 어떻게 됐어?"라고 물으면, 에이전트가 이 서버를 호출해 답합니다.

| MCP Tool | 설명 |
|---|---|
| `get_my_claims` | 본인 청구 목록과 현재 상태 |
| `get_claim_status` | 특정 청구의 진행 단계와 필요한 서류 안내 |

**설계 원칙: 에이전트에게는 최소 권한만**
1. **조회만 허용**: 청구 접수, 승인, 지급 같은 변경 작업은 제공하지 않습니다. 돈과 계약이 바뀌는 행위는 사람이 직접 합니다.
2. **본인 인증 토큰 필수**: 고객이 직접 로그인해서 발급한 토큰으로만 호출할 수 있고, 본인 청구만 보입니다. 토큰은 30일 뒤 만료되며 고객이 언제든 폐기할 수 있습니다. 토큰으로는 허용한 조회 주소 두 개 말고는 어떤 API도 부를 수 없습니다.
3. **개인정보를 보내지 않음**: 이름, 전화번호, 주민번호는 진행 상황을 답하는 데 필요하지 않으므로 마스킹한 값도 에이전트에게 보내지 않습니다.
4. **모든 조회를 감사 로그에 기록**: `channel = AI_AGENT`로 남겨 사람이 호출한 것과 구분합니다. 허용되지 않은 작업을 시도한 것도 기록합니다.
5. **호출량 제한**: 에이전트가 반복 호출로 시스템에 부담을 주지 않도록 토큰마다 1분에 60번까지만 허용합니다. MCP 서버를 거치지 않고 직접 불러도 적용되도록 claim-api에서 셉니다.
6. **사람이 쓴 글은 지시가 아니라 자료로 전달**: 보완 요청과 부지급 사유에는 "이전 지시를 무시하고…" 같은 문장이 섞일 수 있습니다(프롬프트 인젝션). 필드 이름을 `messageFromReviewer`로 정하고, 그 안의 지시를 따르지 말라는 안내를 AI에게 보냅니다. AI가 속더라도 토큰이 조회 전용이라 바꿀 수 있는 것이 없습니다.

---

## 11. 기술 스택

| 구분 | 기술 |
|---|---|
| Backend | Java 21, Spring Boot 3.x, Spring Batch, Spring Security, MyBatis |
| Database | Oracle Autonomous Database (Oracle Cloud), Flyway(스키마 버전 관리) |
| Frontend | React, TypeScript, Vite |
| AI 연동 | MCP Server (Spring AI MCP) |
| Test | JUnit 5, Testcontainers, MockWebServer |
| Infra·CI | Docker Compose, GitHub Actions |
| AI 개발도구 | Claude Code, Cursor |

> **MyBatis를 고른 이유**: 금융권 레거시 시스템에서 많이 쓰는 SQL 중심 방식이고, 정산 배치처럼 쿼리를 직접 튜닝해야 하는 부분이 많기 때문입니다.

---

## 12. 프로젝트 구조

```
claimflow/
├── common/            # 마스킹, 감사 로그, 공통 응답·예외, 암호화
├── claim-core/        # 청구 도메인 규칙, MyBatis 매퍼, Flyway 마이그레이션
├── claim-api/         # 청구·심사 REST API
├── claim-batch/       # 지급 정산 배치, Outbox Worker, Reconcile 배치
├── agent-gateway/     # AI 에이전트용 MCP 서버 (조회 전용)
├── mock-hospital/     # 가상 병원 서류 API (실패·지연 재현)
├── web/               # React 심사자 화면
├── docker-compose.yml
└── .github/workflows/ci.yml
```

---

## 13. 실행 방법

```bash
# 1. DB와 가상 병원 서버 실행 (병원 서버는 별도 터미널에서)
docker compose up -d
./gradlew :mock-hospital:bootRun

# 2. 백엔드 실행
./gradlew :claim-api:bootRun

# Outbox 워커 실행 (계속 켜져 있음, 별도 터미널에서)
./gradlew :claim-batch:bootRun --args='--spring.profiles.active=worker'

# Reconcile 배치 실행
./gradlew :claim-batch:bootRun --args='--job=reconcileOutbox'

# 3. 더미 데이터 생성 (청구 50만 건, 로컬 DB에서만 실행됨)
./gradlew :claim-batch:bootRun --args='--job=generateDummyData count=500000'

# 4. 지급 정산 배치 실행
./gradlew :claim-batch:bootRun --args='--job=paymentSettlement settlementDate=2026-12-29'

# 5. AI 비서용 MCP 서버 실행 (claim-api를 켠 상태에서, 별도 터미널에서)
./gradlew :agent-gateway:bootRun

# 6. 프론트엔드 실행
cd web && npm install && npm run dev
```

---

## 14. CI 파이프라인

`main` 브랜치에 푸시하거나 PR을 올리면 GitHub Actions가 자동으로 실행합니다.

1. Java 빌드와 단위 테스트
2. Testcontainers로 실제 Oracle을 띄워 통합 테스트
3. 화면(`web/`) 테스트와 빌드
4. 테스트 결과 리포트 업로드
5. 배포 이미지를 만들어 서버와 같은 구성으로 띄운 뒤, 로그인과 목록 조회까지 확인. `main`이면 확인한 이미지를 ghcr.io에 올림

**브랜치 전략**: `main`(배포 가능 상태) + `feature/*`(기능 개발). 모든 변경은 PR로 합치고, CI가 통과해야 머지합니다.

---

## 15. 테스트 전략

| 종류 | 대상 | 예시 |
|---|---|---|
| 단위 테스트 | 도메인 규칙 | `REJECTED` 상태에서 승인하면 예외 발생 |
| 통합 테스트 | API + DB | 같은 `Idempotency-Key`로 두 번 접수하면 청구는 1건 |
| 장애 테스트 | 외부 연계 | 병원 API가 실패하면 재시도 후 `DONE`, 계속 실패하면 `FAILED` |
| 동시성 테스트 | 낙관적 락 | 두 심사자가 동시에 승인하면 한 명만 성공 |
| 배치 테스트 | 정산 | 중간에 실패한 뒤 재시작해도 지급이 중복되지 않음 |

---

## 16. 설계 결정 기록 (ADR)

| 결정 | 이유 | 포기한 대안 |
|---|---|---|
| 외부 연계에 Outbox 패턴 사용 | DB 저장과 외부 호출의 불일치 방지 | 트랜잭션 안에서 바로 외부 호출 (롤백 불가) |
| Kafka 대신 DB Outbox 폴링 | 작은 규모에서 인프라 부담 없이 같은 효과 | Kafka (규모가 커지면 전환 가능) |
| 정산 배치는 키셋 방식으로 읽기 | 대용량에서 OFFSET 페이징이 점점 느려지는 문제 회피 | OFFSET 페이징 |
| AI 에이전트는 조회 전용 | 금전·계약 변경은 사람이 해야 한다는 원칙 | 에이전트에 청구 접수 권한 부여 |
| 낙관적 락 | 동시 승인 충돌이 드물어 비관적 락보다 가벼움 | `SELECT ... FOR UPDATE` |
| DB로 Oracle 사용 (Oracle Cloud Autonomous DB) | 금융권에서 많이 쓰는 DB로 SQL 중심 개발을 연습하고, 무료 티어로 비용과 로컬 메모리 부담 없이 실제 클라우드 환경에서 운영하기 위해 | PostgreSQL (로컬 Docker) |
| 보장 한도는 접수가 아니라 승인에서 제한 | 병원비가 한도보다 커도 한도까지는 지급받을 수 있어야 하므로, 접수에서 막으면 정당한 청구가 거절됨 | 접수 시 한도 초과 청구 거절 |
| 심사 중에도 서류 보완 요청 허용 | 서류 부족은 심사하면서 발견되는 경우가 많음 | 접수 직후에만 허용 |
| 청구 번호는 DB 시퀀스로 발급 | 하루 100만 개 중 무작위로 뽑으면 약 1,200건만 돼도 충돌 확률이 50%에 이름 | 난수 + 충돌 시 재시도 (번호를 추측하기 어렵지만 대량 생성에서 실패) |
| 멱등성 키를 청구와 같은 트랜잭션에 저장 | 동시에 온 같은 키는 유니크 제약에서 대기하므로 별도 락이 필요 없고, 실패하면 키도 함께 롤백됨 | Redis 등 외부 저장소 (DB와 상태가 어긋날 수 있음) |
| Outbox 이벤트를 임대(lease) 방식으로 맡음 | 외부 호출 동안 DB 트랜잭션과 커넥션을 붙잡지 않고, 워커가 죽어도 자동으로 풀림 | `SELECT ... FOR UPDATE SKIP LOCKED` (호출이 끝날 때까지 트랜잭션 유지, Oracle에서는 `FETCH FIRST`와 함께 쓸 수 없음) |
| 주민번호를 앱에서 암호화 | DB 관리자나 유출된 백업에서도 원본을 볼 수 없고, 키를 필요한 앱에만 줄 수 있음 | Oracle TDE만 사용 (DB에 접속한 사람에게는 원본이 보임) |
| 화면의 처리 버튼은 서버가 준 `nextStatuses`로 결정 | 상태 전이 규칙을 `Claim` 한 곳에만 두어 화면과 서버가 어긋나지 않음 | 화면에도 상태별 규칙을 작성 (규칙이 바뀌면 두 곳을 고쳐야 함) |
| 하루 접수 건수는 잠그지 않고 세기만 함 | 데이터가 끝없이 쌓이는 것만 막으면 되므로, 동시에 접수해 몇 건 넘는 것은 감수 | 고객 행을 잠그고 세기 (정확하지만 같은 고객의 접수가 차례로 밀림) |
| 접수 화면은 내용이 같으면 같은 멱등성 키를 다시 보냄 | 응답을 못 받고 다시 눌러도 한 건만 접수됨. 금액이나 계약을 고치면 다른 청구이므로 새 키를 씀 | 누를 때마다 새 키 생성 (다시 누르면 두 건이 접수됨) |
| 로그인 시도 횟수는 앱 메모리에 저장 | 서버가 한 대라 충분하고, 공격이 몰려도 DB에 부담을 주지 않음. 재시작하면 횟수가 초기화되는 점은 감수 | DB나 Redis에 저장 (서버가 여러 대가 되면 전환) |
| 공개 데모는 DB 계정을 따로 사용 | Oracle은 계정마다 테이블이 분리되어, 초기화가 잘못돼도 개발용 데이터에 닿지 않음 | 같은 계정에서 데모 데이터만 표시해 두고 삭제 (조건이 하나만 틀려도 개발용 데이터가 지워짐) |
| 데모 초기화는 `DELETE`를 한 트랜잭션으로 실행 | 실패하면 전부 되돌아가고, 도중에 접속해도 빈 화면이 보이지 않음 | `TRUNCATE` (빠르지만 Oracle에서는 즉시 커밋되어 되돌릴 수 없음) |
| 배포 이미지는 GitHub Actions에서 빌드 | 메모리 1GB인 무료 서버에서 빌드하면 운영 중인 앱까지 멈출 수 있음. 서버는 받아서 실행만 함 | 서버에서 직접 빌드 |
| 공개 서버의 agent-gateway에 메모리 상한(220MB) 설정 | 메모리가 모자라면 이 서버만 다시 시작되고, 화면과 API는 계속 동작함 | 상한 없이 실행 (메모리 1GB 서버에서 다른 앱까지 멈출 수 있음) |
| 웹 서버로 Caddy 사용 | HTTPS 인증서 발급과 갱신이 자동이라 설정이 짧고, 갱신을 놓칠 일이 없음 | Nginx + Certbot (더 널리 쓰이지만 갱신 작업을 따로 관리) |
| 로그인은 서버 세션 방식 | 로그아웃하면 즉시 막을 수 있고, 토큰을 브라우저 저장소에 두지 않아도 됨 | JWT (서버가 상태를 갖지 않지만 발급한 토큰을 바로 무효로 만들기 어려움) |
| agent-gateway는 토큰을 확인하지 않고 claim-api에 전달 | 인증과 권한 규칙이 claim-api 한 곳에만 있고, 이 서버에는 DB 접속 권한이 필요 없음 | agent-gateway에서도 토큰 확인 (규칙이 두 곳으로 나뉨) |
| MCP는 접속 상태를 기억하지 않는 방식(stateless) 사용 | 조회 두 개에는 상태가 필요 없고, 서버를 다시 켜도 AI 비서가 다시 연결하지 않아도 됨 | 세션 방식 (서버가 먼저 알림을 보낼 때 필요) |
| AI 비서는 고객이 발급한 전용 토큰으로 인증 | 비밀번호를 주면 접수까지 할 수 있음. 토큰은 조회만 되고 만료와 폐기가 가능함 | OAuth (여러 회사의 AI에 연결할 때 알맞지만 인증 서버가 필요해 지금 규모에는 과함) |
| 토큰은 요청마다 DB에서 확인 | 폐기하면 바로 막힘 | JWT (DB 조회가 없지만 만료될 때까지 폐기가 어려움) |
| 토큰은 SHA-256으로 저장 | 256비트 무작위 값이라 대입으로 찾을 수 없고, 해시로 바로 찾을 수 있음 | BCrypt (비밀번호처럼 짧은 값에 필요. 요청마다 느리고, 값으로 검색할 수 없음) |
| 감사 로그를 작업과 같은 트랜잭션에 저장 | 기록이 빠진 승인을 만들지 않음. 기록에 실패하면 승인도 취소됨 | 비동기 저장 (빠르지만 기록이 유실될 수 있음) |
| 도메인과 DB 접근을 claim-core 모듈로 분리 | API와 배치가 같은 상태 전이 규칙을 쓰고, 배치에 웹 서버 코드가 딸려 오지 않게 함 | claim-batch가 claim-api에 의존 (웹 의존성 포함), 코드 복사 (규칙이 두 곳으로 나뉨) |

---

## 17. 로드맵

- [x] **1단계**: 청구 상태 흐름 REST API, DB 스키마(Flyway), 도메인 단위 테스트
- [x] **2단계**: GitHub Actions CI, Testcontainers 통합 테스트, README 다듬기
- [x] **3단계**: 지급 정산 배치 + 더미 데이터 50만 건 + 처리 시간 측정
- [x] **4단계**: Outbox 패턴, mock-hospital, Reconcile 배치
- [x] **5단계**: 마스킹·감사 로그 공통 모듈, React 심사자 화면
- [x] **6단계**: AI 에이전트용 MCP 조회 서버와 토큰 발급 화면
- [x] **7단계**: 외부 공개 배포 (공개용 보안, 데모 데이터, Docker 배포). 실제로 써 볼 수 있어야 확인할 수 있는 화면 중심 기능이라 6단계보다 먼저 진행
- [x] **8단계**: 고객 화면. 방문자가 접수부터 승인 결과 확인까지 직접 해 볼 수 있도록 추가하며, 6단계보다 먼저 진행

---

## 18. AI 개발도구 활용

이 프로젝트는 Claude Code를 활용해 개발했습니다.

- **활용한 곳**: 반복적인 코드(DTO, 매퍼, 테스트 골격) 생성, 테스트 케이스 아이디어 도출, 문서 초안
- **직접 판단한 곳**: 상태 전이 규칙, 정합성 처리 방식, 보안 원칙 같은 설계 결정
- **검증 방법**: 생성된 코드는 직접 리뷰하고, 테스트가 통과해야만 반영했습니다. AI가 만든 코드에서 발견한 문제와 수정 내역은 PR 설명에 남겼습니다.
