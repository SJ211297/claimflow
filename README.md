# ClaimFlow

보험금 청구부터 지급심사, 지급까지의 흐름을 Spring Boot로 만들어 보고 있는 사이드 프로젝트입니다.

## 왜 만들었나

- 실제 프로젝트를 하면서 아쉬웠던 점을 더 깊게 Java/Spring boot로 접해보고 싶었습니다.
     - 


## 구현 현황

| 기능 | 상태 |
|---|---|
| 청구 접수·심사 API | ✅ 완료 |
| CI (GitHub Actions) | ✅ 완료 |
| 지급 정산 배치 | ⬜ 예정 |
| 외부 서류 연계 (Outbox) | ⬜ 예정 |
| 마스킹·감사 로그 공통 모듈 | ⬜ 예정 |
| 심사자 화면 (React) | ⬜ 예정 |
| AI 에이전트용 조회 API (MCP) | ⬜ 예정 |

설계 의도와 전체 계획은 [docs/DESIGN.md](docs/DESIGN.md)에 정리했습니다.

## 기술 스택

- Java 21 · Spring Boot 3 · MyBatis · Oracle Database · Flyway · JUnit 5 · Testcontainers

## 실행 방법

JDK 21과 Docker가 필요합니다.

1. `.env.example`을 `.env`로 복사하고 `DB_URL`, `DB_USER`, `DB_PASSWORD`를 채웁니다. 로컬 Docker를 쓸 때의 `DB_URL`은 `jdbc:oracle:thin:@//localhost:1521/FREEPDB1`입니다.

2. DB와 API를 실행합니다. 테이블과 더미 계약은 Flyway가 만듭니다.

```bash
docker compose up -d --wait
./gradlew :claim-api:bootRun
```

3. 청구를 접수합니다.

```bash
curl -X POST http://localhost:8080/api/v1/claims \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-0001" \
  -d '{"policyId": 1, "claimAmount": 500000}'
```

### 테스트

```bash
./gradlew test              # 단위 테스트 (Docker 불필요)
./gradlew integrationTest   # 실제 Oracle을 띄우는 통합 테스트 (Docker 필요)
```

## 트러블슈팅

## AI 개발도구 활용

