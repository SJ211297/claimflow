# ClaimFlow

보험금 청구부터 지급심사, 지급까지의 흐름을 Spring Boot로 만들어 보고 있는 사이드 프로젝트입니다.

**데모: <https://claimflow-pri.duckdns.org>**

가입 없이 로그인 화면의 버튼으로 바로 써 볼 수 있습니다.

1. "고객으로 체험"을 눌러 보험금을 청구합니다.
2. 로그아웃하고 "심사자로 체험"을 눌러, 방금 접수한 청구를 승인하거나 서류 보완을 요청합니다.
3. 다시 고객으로 들어가 결과를 확인합니다.

모두 가상 데이터이며 매일 새벽 4시에 처음 상태로 돌아갑니다. 공개 서버에는 정산 배치와 병원 서류 연계를 올리지 않아, 새로 접수한 청구는 승인까지만 진행됩니다.

AI 비서로도 써 볼 수 있습니다. 고객으로 들어가 "AI 비서에게 진행 상황 물어보기"에서 토큰을 만들면 연결 명령어가 나옵니다. Claude Code를 연결해 실제로 물어본 결과입니다.

> **질문**: 내 보험금 청구 어떻게 됐어? 가장 최근 것부터 3건만 짧게 알려줘.
>
> **답변**: 최근 3건 모두 12월 30일에 접수됐고, 아직 지급이 결정된 건은 없습니다.
> 1. CL-20261230-000047 (184,300원): 서류 보완 요청. 심사 담당자가 입퇴원 확인서를 내 달라고 했습니다. ClaimFlow 화면에서 직접 제출하셔야 심사가 이어집니다. (이하 생략)

**고객 화면**

| 내 청구 | 청구하기 | 진행 과정 |
|---|---|---|
| <img src="docs/images/customer-list.png" width="240" alt="금액과 상태를 카드로 보여 주는 내 청구 목록"> | <img src="docs/images/customer-new.png" width="240" alt="계약을 고르고 금액을 입력하는 청구 화면"> | <img src="docs/images/customer-progress.png" width="240" alt="서류 보완 요청 사유가 보이는 진행 과정 화면"> |

**심사자 화면**

| 청구 목록 | 심사 |
|---|---|
| ![상태별 청구 목록 화면](docs/images/review-list.png) | ![청구 상세와 승인 금액을 입력하는 화면](docs/images/review-detail.png) |

## 왜 만들었나

- 실제 프로젝트를 하면서 아쉬웠던 점을 더 깊게 Java/Spring boot로 접해보고 싶었습니다.
     - 


## 구현 현황

| 기능 | 상태 |
|---|---|
| 청구 접수·심사 API | ✅ 완료 |
| CI (GitHub Actions) | ✅ 완료 |
| 지급 정산 배치 | ✅ 완료 |
| 외부 서류 연계 (Outbox) | ✅ 완료 |
| 개인정보 암호화·마스킹 | ✅ 완료 |
| 로그인·감사 로그 | ✅ 완료 |
| 심사자 화면 (React) | ✅ 완료 |
| 외부 공개 배포 (Docker, HTTPS) | ✅ 완료 |
| 고객 화면 (React) | ✅ 완료 |
| AI 비서용 조회 서버 (MCP) | ✅ 완료 |

설계 의도와 전체 계획은 [docs/DESIGN.md](docs/DESIGN.md)에 정리했습니다.

## 기술 스택

- Java 21 · Spring Boot 3 · MyBatis · Oracle Database · Flyway · JUnit 5 · Testcontainers
- React · TypeScript · Vite · Vitest
- Spring AI (MCP 서버)
- Docker · Caddy · GitHub Actions · Oracle Cloud

## 실행 방법

JDK 21과 Docker가 필요합니다.

1. `.env.example`을 `.env`로 복사하고 `DB_URL`, `DB_USER`, `DB_PASSWORD`, `PII_ENCRYPTION_KEY`, `DEMO_USER_PASSWORD`를 채웁니다. `PII_ENCRYPTION_KEY`는 `openssl rand -base64 32`로 만든 값이고, `DEMO_USER_PASSWORD`는 데모 계정의 비밀번호로 직접 정합니다. 로컬 Docker를 쓸 때의 `DB_URL`은 `jdbc:oracle:thin:@//localhost:1521/FREEPDB1`입니다.

2. DB와 API를 실행합니다. 테이블과 더미 계약은 Flyway가 만듭니다.

```bash
docker compose up -d --wait
./gradlew :claim-api:bootRun
```

3. 고객 계정으로 로그인합니다. 데모 계정은 고객 `customer1`, `customer2`, 심사자 `reviewer1`, `reviewer2`, 관리자 `admin1`입니다.

```bash
curl -c cookies.txt http://localhost:8080/api/v1/auth/login \
  -d "username=customer1" --data-urlencode "password=<DEMO_USER_PASSWORD>"
```

4. 응답의 `csrfToken`을 헤더에 넣어 청구를 접수합니다.

```bash
curl -b cookies.txt -X POST http://localhost:8080/api/v1/claims \
  -H "X-CSRF-TOKEN: <csrfToken>" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-0001" \
  -d '{"policyId": 1, "claimAmount": 500000}'
```

5. 접수 응답의 `claimNo`로 청구를 조회합니다. 고객 정보는 `900230-1******`처럼 가려져 나옵니다.

```bash
curl -b cookies.txt http://localhost:8080/api/v1/claims/<claimNo>
```

### 심사자 화면

Node.js 24 이상이 필요합니다. `claim-api`를 켜 둔 채 다른 터미널에서 실행하고, <http://localhost:3000>에서 심사자 계정(`reviewer1`)으로 로그인합니다.

```bash
cd web
npm install
npm run dev
```

### 지급 정산 배치

승인된 청구를 모두 지급 처리하고 종료합니다. 이미 성공한 정산일로 다시 실행하면 거절합니다.

```bash
./gradlew :claim-batch:bootRun "--args=--job=paymentSettlement settlementDate=2026-12-29"
```

### 외부 병원 서류 연계

청구를 접수하면 병원에 진단서를 요청합니다. 가상 병원 서버와 워커를 각각 다른 터미널에서 실행합니다. 병원을 끈 채 접수해도 요청은 남아 있다가, 병원이 켜지면 자동으로 처리됩니다.

```bash
./gradlew :mock-hospital:bootRun
./gradlew :claim-batch:bootRun "--args=--spring.profiles.active=worker"
```

워커가 재시도를 포기한 요청과 누락된 요청은 Reconcile 배치가 찾아 복구합니다.

```bash
./gradlew :claim-batch:bootRun "--args=--job=reconcileOutbox"
```

### AI 비서 연결

`claim-api`를 켜 둔 채 MCP 서버를 다른 터미널에서 실행합니다.

```bash
./gradlew :agent-gateway:bootRun
```

화면에서 고객 계정으로 로그인해 "AI 비서에게 진행 상황 물어보기"에서 토큰을 만들고, 화면에 나온 명령어로 Claude Code에 연결합니다. 토큰으로는 내 청구 조회만 할 수 있고, 언제든 연결을 끊을 수 있습니다.

```bash
claude mcp add --transport http claimflow http://localhost:3000/mcp --header "Authorization: Bearer <토큰>"
```

### 테스트

```bash
./gradlew test              # 단위 테스트 (Docker 불필요)
./gradlew integrationTest   # 실제 Oracle을 띄우는 통합 테스트 (Docker 필요)
cd web && npm test          # 화면 테스트
```

## 배포

`main`에 머지하면 GitHub Actions가 API, 화면, MCP 서버의 Docker 이미지를 만들고, 임시 Oracle과 함께 띄워 로그인, 목록 조회, AI 비서의 조회까지 확인한 뒤 ghcr.io에 올립니다. 메모리 1GB인 서버에서는 빌드하지 않고 이미지를 받아 실행만 합니다.

```text
브라우저 ── HTTPS ──> Caddy ──┬── 화면 파일
AI 비서 ─┘                    ├── /api ──> claim-api ──> Oracle Autonomous DB
                              └── /mcp ──> agent-gateway ──> claim-api
```

서버에서 새 버전을 반영하는 명령어입니다. 설정은 [deploy/compose.yml](deploy/compose.yml)에, 필요한 환경변수는 [deploy/.env.example](deploy/.env.example)에 있습니다.

```bash
sudo docker compose pull
sudo docker compose up -d
```

서버 메모리를 아끼기 위해 데모에는 화면, API, MCP 서버만 올렸습니다. 정산 배치와 병원 연계 워커는 로컬에서 실행할 수 있고, 데모의 지급 내역과 병원 서류는 미리 만들어 둔 데이터입니다.

## 성능 측정

승인된 청구 50만 건을 정산하는 데 평균 26.2초가 걸렸습니다(초당 약 1만 9천 건).

| | 1회 | 2회 | 3회 | 평균 |
|---|---|---|---|---|
| 정산 (읽기 + 상태 변경·지급 내역·이력 저장) | 24.7초 | 25.3초 | 28.5초 | 26.2초 |
| 50만 건 읽기: 키셋 (사용 중) | 1.4초 | 1.3초 | 1.3초 | 1.3초 |
| 50만 건 읽기: OFFSET (비교용) | 37.7초 | 34.2초 | 37.0초 | 36.3초 |

- 환경: GitHub Actions 서버(CPU 4개, 메모리 15GB)에서 앱과 Oracle Free 컨테이너를 함께 실행. 매번 새 서버와 빈 DB에서 측정
- 조건: 배치 최대 힙 256MB, 1,000건씩 처리. 읽기 비교는 DB 캐시를 채운 뒤 측정
- 정산 후 지급 건수, 금액, 이력이 50만 건 모두 맞는지 함께 검증
- 측정 기록: [GitHub Actions 실행 결과](https://github.com/SJ211297/claimflow/actions/runs/52456543257)

```bash
./gradlew :claim-batch:benchmark   # Docker 필요
```

## 트러블슈팅

## AI 개발도구 활용

