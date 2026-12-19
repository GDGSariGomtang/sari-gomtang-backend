# 하루곰 백엔드

하루곰은 일기를 쓰며 곰을 키우고, 인간으로 성장한 캐릭터와 함께 지난 기록을 돌아보는 GDG 팀 프로젝트입니다.

## 기술 스택

- Java 21, Spring Boot 4.1.3, Spring MVC, Spring Security
- Spring Data JPA, Hibernate, Flyway, 운영 MySQL, 로컬 H2
- Gradle, JUnit, Checkstyle

## 설계 문서

- [ERD와 데이터 규칙](docs/erd.md)
- [OpenAPI 명세](docs/openapi.yaml)

두 문서는 목표 MVP를 기준으로 작성했습니다. [현재 구현과 차이](docs/erd.md#현재-구현과-차이)에서 변경 범위를 먼저 확인하세요. OpenAPI의 `x-implementation`은 기존 동작 유지(`implemented`), 경로는 같지만 변경 필요(`changed`), 신규 구현 필요(`planned`)를 구분합니다.

앱에서 가장 크게 달라지는 부분은 21번째 먹이 응답입니다. 목표 명세에서는 `character`가 기존 곰의 인간 진화 결과를, `newBear`가 다음 아기곰을 담습니다. 앱은 별도의 부화 요청 없이 `newBear.id`로 다음 육성을 시작합니다. 1~20번째에는 `newBear`가 `null`입니다.

## 핵심 기능과 개발 상태

| 영역 | 목표 MVP | 현재 구현 |
| --- | --- | --- |
| 계정 | 이메일·비밀번호 가입, Google·Kakao 로그인, 액세스·갱신 토큰을 지원합니다. 자체 계정에 소셜 로그인을 추가할 때는 본인 인증 후 사용자가 명시적으로 연결합니다. 이메일 인증, 비밀번호 재설정, 회원 탈퇴를 지원하고 비밀번호는 해시로 보관합니다. | 이메일·비밀번호 가입과 로그인, 비밀번호 해시 저장, 토큰 발급·갱신, 내 계정 조회와 로그아웃을 지원합니다. |
| 일기 | 작성 횟수에 제한이 없습니다. 신규 일기는 작성 당시 육성 중인 곰에 연결되며, 저장 후 본문과 카테고리를 편집할 수 있습니다. 일기를 삭제해도 이미 받은 먹이는 유지됩니다. | 일기 작성·조회·삭제와 월별 달력을 지원합니다. 육성 중인 곰이 있을 때 일기를 연결하며, 삭제 후에도 지급한 먹이를 유지합니다. |
| 추천과 회상 | AI가 햇살·달빛·지혜·용기·사랑 중 경험 유형을 추천하고 사용자가 확정합니다. 인간이 된 캐릭터는 자신이 곰이던 시기의 실제 일기 원문만 인용하고 원본으로 연결합니다. 삭제된 일기는 회상에서 제외합니다. | AI 카테고리 추천과 사용자 선택, 삭제된 일기를 제외한 원문 인용 및 원본 일기 ID 반환을 지원합니다. |
| 먹이 | 서울 기준 하루 첫 일기에 마늘·쑥 중 하나를 각각 50% 확률로 지급합니다. 일기를 편집해도 지급 당시 카테고리를 보존합니다. 미사용 먹이는 다음 곰에게도 줄 수 있으며 중복 지급과 사용을 방지합니다. | 하루 첫 일기 보상, 미사용 먹이 보관과 조회, 먹이의 중복 사용 방지를 지원합니다. |
| 성장 | 가입 시 아기곰이 생깁니다. 먹이 0·4·9·15·21개에서 성장 단계가 바뀌고, 먹인 카테고리별 횟수가 성향에 쌓입니다. 21번째 먹이에서 인간으로 진화하고 다음 아기곰이 같은 트랜잭션에서 자동으로 생깁니다. 항상 곰 한 마리를 키우며 퇴화나 패널티는 없습니다. | 가입 시 아기곰을 생성하고 성장 단계와 성향을 집계합니다. 현재 코드는 21회 진화 시 알을 지급하고 부화 요청으로 다음 곰을 시작합니다. |

알·부화·가족·특성 계승·꾸미기는 목표 MVP 범위 밖입니다.

## 로컬 실행

JDK 21을 설치하고 프로젝트 최상위 폴더에서 실행합니다. IntelliJ IDEA나 STS에서는 프로젝트 JDK와 Gradle JVM을 모두 21로 지정합니다.

```bash
./gradlew build
./gradlew bootRun --args='--spring.profiles.active=local'
```

Windows에서는 `gradlew.bat build`와 `gradlew.bat bootRun --args="--spring.profiles.active=local"`을 사용합니다. 첫 빌드에서는 Gradle과 의존성을 내려받습니다.

`local` 프로필은 `127.0.0.1:8080`에서 실행됩니다. Flyway가 파일 기반 H2를 초기화하고 `.local/`의 데이터는 서버를 재시작해도 유지됩니다.

1. `POST /api/v1/auth/signup`에 이메일과 비밀번호를 보내 가입합니다.
2. `POST /api/v1/auth/login`에서 같은 이메일과 비밀번호로 로그인해 `accessToken`을 받습니다.
3. 로그인으로 받은 토큰을 `Authorization: Bearer ...` 헤더에 넣어 보호된 API를 호출합니다.

```bash
curl -i http://127.0.0.1:8080/api/v1/diaries \
  -H "Authorization: Bearer $HARUGOM_ACCESS_TOKEN" \
  -H 'Content-Type: application/json' \
  --data '{"content":"처음으로 팀 발표를 했다.","category":"COURAGE"}'
```

위 명령의 `HARUGOM_ACCESS_TOKEN`에는 로그인 응답의 토큰을 넣습니다. `201 Created` 응답의 `Location`에서 일기를 조회할 수 있습니다. 일기 작성과 먹이 주기에 `Idempotency-Key`로 UUID를 보낼 수 있으며, 네트워크 오류로 같은 요청을 재시도할 때는 동일한 키를 보냅니다.

AI 추천을 실행하려면 `HARUGOM_AI_ENABLED=true`와 `OPENAI_API_KEY`를 설정합니다. 추천을 요청한 초안은 OpenAI에 전달됩니다. `prod` 프로필의 MySQL 연결은 `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`로 설정합니다.

## 팀 개발

- 이슈에 완료 기준을 적고 `유형/이슈번호-작업명` 브랜치에서 작업합니다. PR 본문에 `Closes #이슈번호`를 적고, 리뷰와 CI 통과 후 Squash and merge로 병합합니다.
- 커밋 제목은 `유형: 한국어로 변경 내용` 형식을 사용합니다. 유형은 `feat`, `fix`, `refactor`, `test`, `docs`, `style`, `chore`를 사용합니다.
- Java는 공백 4칸 들여쓰기와 개별 import를 사용합니다. `./gradlew check`로 테스트와 Checkstyle을 실행합니다.
