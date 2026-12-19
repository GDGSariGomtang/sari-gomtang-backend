# 하루곰 MVP 데이터 설계

[프로젝트 소개](../README.md) · [OpenAPI 3.1](openapi.yaml) · [현재 구현과 차이](#현재-구현과-차이) · [남은 결정](#남은-결정)

**이 문서는 목표 설계입니다.** 확정된 서비스 정책을 먼저 설명하고, 그 정책을 지키기 위한 테이블과 API 설계안을 제시합니다. 현재 DB는 [Flyway V1~V8](../src/main/resources/db/migration)이 기준입니다. 새 열과 제약은 아직 적용되지 않았습니다.

## 한 사용자의 기록으로 이해하기

| 순서 | 사용자 행동 | 서버가 보존하는 사실 |
|---|---|---|
| 1 | 회원가입 후 첫 일기를 `COURAGE`로 저장 | 아기곰 A와 일기를 연결합니다. 마늘 또는 쑥 한 개를 지급하며 경험 카테고리는 `COURAGE`입니다. |
| 2 | 첫 일기를 `LOVE`로 수정하고 그날 일기를 더 작성 | 달력에는 수정한 분류가 반영됩니다. 첫 먹이는 계속 `COURAGE`이고 추가 보상은 없습니다. |
| 3 | 다른 보상으로 A의 먹이 섭취가 21회에 도달 | A가 인간이 되고 아기곰 B가 바로 생깁니다. A의 일기는 A에 남습니다. |
| 4 | 첫 일기를 삭제한 뒤 보관했던 먹이를 B에게 사용 | A의 회상에서 일기가 사라집니다. 먹이는 여전히 사용할 수 있으며 B의 `COURAGE` 누계가 1 증가합니다. |

이 흐름 때문에 **일기를 쓸 때의 곰**과 **먹이를 받은 곰**을 따로 기록합니다. 일기 카테고리는 수정할 수 있고 먹이 카테고리는 지급 시점의 값으로 고정합니다.

## 읽는 기준

- 관계선은 외래 키를 나타냅니다. `||`는 1건, `|o`와 `o|`는 0~1건, `o{`는 0건 이상, `|{`는 1건 이상입니다. 활성 회원은 육성 중인 곰을 정확히 한 마리 보유하고 인간 캐릭터는 여러 명일 수 있습니다.
- `PK`는 기본 키, `FK`는 외래 키, `UK`는 유일 키입니다. `—`는 명시한 기본값이 없음을 뜻합니다. 표의 NULL 여부는 **목표** 기준입니다. 제약 이름은 기존 SQL에서 추적할 수 있도록 유지했습니다.
- UUID는 `CHAR(36)`, 토큰 해시는 `CHAR(64)`, 인증 만료 시각은 Unix epoch 초인 `BIGINT`입니다. 일기와 먹이의 날짜, 추천 한도의 일 경계는 기존 `Asia/Seoul` 기준을 유지합니다.
- 기존 토큰 수명, 실패 제한, 일기 길이, 추천 한도는 현재 구현값입니다. 계정 연결의 본인 확인 수단 등 미정인 사항은 아래에서 별도로 구분합니다.

## 일기, 보상, 캐릭터

```mermaid
erDiagram
    users ||..|{ characters : "캐릭터 소유"
    users ||..o{ diaries : "일기 작성"
    characters ||..o{ diaries : "작성 당시 육성"
    diaries ||..o| food_rewards : "첫 일기 보상"
    characters |o..o{ food_rewards : "먹이를 받음"

    users {
        char(36) id PK
    }
    characters {
        char(36) id PK
        char(36) user_id FK
        varchar(10) status
        smallint active_slot
    }
    diaries {
        char(36) id PK
        char(36) user_id FK
        char(36) character_id FK
        date diary_date
        varchar(5000) content
        varchar(10) category
        timestamp(6) created_at
        timestamp(6) deleted_at
        char(36) create_request_id
    }
    food_rewards {
        char(36) id PK
        char(36) user_id FK
        char(36) source_diary_id FK, UK
        date reward_date FK
        varchar(10) food_type
        varchar(10) category
        char(36) fed_to_character_id FK
        timestamp(6) fed_at
    }
```

### `users`

내부 사용자 ID의 기준입니다. 일기 작성·수정·삭제, 먹이 사용과 진화, AI 한도 변경 시 이 행을 잠가 동일 사용자의 변경 순서를 맞춥니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `id` | `CHAR(36)` | 불가 | — | 내부 사용자 UUID. 현재 가입은 JPA가 생성합니다. |

- `PK (id)`

### `characters`

곰은 인간이 되어도 같은 ID를 유지합니다. 새 아기곰은 별도 행과 새 ID를 받습니다. 성장 단계와 성향 수치는 섭취한 먹이로 계산하므로 별도 카운터를 동기화할 필요가 없습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `id` | `CHAR(36)` | 불가 | — | 캐릭터 UUID |
| `user_id` | `CHAR(36)` | 불가 | — | 소유자 |
| `status` | `VARCHAR(10)` | 불가 | — | `RAISING` 또는 `HUMAN` |
| `active_slot` | `SMALLINT` | 허용 | — | 육성 중인 곰만 `1` |

- `PK (id)`. `fk_character_user`는 `user_id → users.id`입니다.
- `uq_character_owner_id`는 `UNIQUE (user_id, id)`로 소유자까지 포함한 복합 참조의 기준입니다.
- `uq_character_active_slot`은 `UNIQUE (user_id, active_slot)`입니다. 목표 `ck_character_active_slot`은 `RAISING`이면 슬롯이 NULL이 아닌 `1`이고 `HUMAN`이면 NULL인 두 상태만 허용합니다.
- 유일 키는 **최대 한 마리**만 보장합니다. 가입과 21번째 먹이 처리에서 새 곰 생성까지 커밋해야 **항상 한 마리**가 유지됩니다. 캐릭터를 찾지 못하면 일기 작성을 거절하고 잘못된 연결을 남기지 않습니다.

### `diaries`

사용자가 확정한 경험 유형과 작성 당시 육성 중인 곰을 기록합니다. 같은 날에도 여러 건을 저장할 수 있습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `id` | `CHAR(36)` | 불가 | — | 일기 UUID |
| `user_id` | `CHAR(36)` | 불가 | — | 작성자 |
| `character_id` | `CHAR(36)` | 불가 | — | 서버가 작성 시점에 결정하는 본인 곰. 수정·진화 후에도 유지 |
| `diary_date` | `DATE` | 불가 | — | 서울 기준 작성일 |
| `content` | `VARCHAR(5000)` | 허용 | — | 사용자 본문. 삭제하면 NULL |
| `category` | `VARCHAR(10)` | 불가 | — | 사용자가 선택한 경험 유형 |
| `created_at` | `TIMESTAMP(6)` | 불가 | `CURRENT_TIMESTAMP(6)` | DB가 기록하는 작성 시각 |
| `deleted_at` | `TIMESTAMP(6)` | 허용 | — | 삭제 시각 |
| `create_request_id` | `CHAR(36)` | 허용 | — | 선택 입력인 `Idempotency-Key`의 UUID |

- `PK (id)`. `fk_diary_user`는 `user_id → users.id`입니다. `fk_diary_character`는 `(user_id, character_id) → characters (user_id, id)`이며, 다른 사용자 곰으로 연결할 수 없습니다.
- `uq_diary_owner_id_date`는 `UNIQUE (user_id, id, diary_date)`로 보상이 작성자와 작성일을 함께 검증할 수 있게 합니다. `uq_diary_owner_create_request`는 V3의 유일 인덱스이며 `UNIQUE (user_id, create_request_id)`입니다.
- `ck_diary_category`는 `SUNLIGHT`(햇살), `MOONLIGHT`(달빛), `WISDOM`(지혜), `COURAGE`(용기), `LOVE`(사랑)를 허용합니다.
- `ck_diary_content`는 활성 일기에 본문이 있고 삭제 시각이 NULL이거나, 삭제 시각이 있고 본문이 NULL인 두 상태를 허용합니다. 요청 단계에서 공백 본문을 거절하고 최대 5,000 UTF-16 코드 단위로 제한합니다.

### `food_rewards`

일일 보상 한 건이 먹이 한 개입니다. 같은 행에 지급 출처와 실제 사용 대상을 기록합니다. 일기를 쓸 때 함께 지낸 곰과 나중에 먹이를 받은 곰은 서로 다를 수 있습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `id` | `CHAR(36)` | 불가 | — | 먹이 UUID |
| `user_id` | `CHAR(36)` | 불가 | — | 보상 소유자 |
| `source_diary_id` | `CHAR(36)` | 불가 | — | 지급 근거인 첫 일기 |
| `reward_date` | `DATE` | 불가 | — | 원본 일기와 동일한 서울 기준 날짜 |
| `food_type` | `VARCHAR(10)` | 불가 | — | `GARLIC`(마늘) 또는 `MUGWORT`(쑥) |
| `category` | `VARCHAR(10)` | 불가 | — | 지급 당시 확정한 카테고리. 이후 일기 수정·삭제와 무관 |
| `fed_to_character_id` | `CHAR(36)` | 허용 | — | 먹이를 받은 캐릭터. 사용 전 NULL |
| `fed_at` | `TIMESTAMP(6)` | 허용 | — | 먹이 사용 시각. 사용 전 NULL |

- `PK (id)`, `uq_food_reward_daily`의 `UNIQUE (user_id, reward_date)`, `uq_food_reward_source`의 `UNIQUE (source_diary_id)`를 적용합니다. 일기당 0~1개의 보상, 보상당 정확히 한 개의 원본이 존재합니다.
- `fk_food_reward_diary`는 `(user_id, source_diary_id, reward_date) → diaries (user_id, id, diary_date)`입니다. 보상 소유자는 이 복합 FK와 일기 FK를 통해 `users`에 연결됩니다.
- `fk_food_reward_character`는 `(user_id, fed_to_character_id) → characters (user_id, id)`입니다. `ck_food_reward_feeding`은 사용 대상과 사용 시각이 모두 NULL이거나 둘 다 값이 있도록 제한합니다.
- `ck_food_reward_type`과 `ck_food_reward_category`는 각각 두 먹이 종류와 다섯 경험 유형을 검사합니다. 일기 생성 서비스가 처음 한 번만 분류를 복사합니다. 이후 일기와 보상의 카테고리가 달라도 정상입니다.

## 회원, 로그인 수단과 세션

```mermaid
erDiagram
    users ||--o| password_accounts : "이메일 계정"
    users ||..o{ social_accounts : "명시적 계정 연결"
    password_accounts ||..o{ account_challenges : "이메일 인증과 비밀번호 재설정"
    users ||..o{ auth_sessions : "로그인 세션"
    users ||..o{ app_access_tokens : "접근 토큰"
    auth_sessions ||..o{ auth_refresh_tokens : "갱신 토큰"
    auth_sessions |o..o{ app_access_tokens : "세션 접근 토큰"

    users {
        char(36) id PK
    }
    password_accounts {
        char(36) user_id PK, FK
        varchar(254) email UK
        varchar(255) password_hash
        bigint email_verified_at
        integer failed_attempts
        bigint locked_until
    }
    social_accounts {
        varchar(10) provider PK
        char(64) subject_hash PK
        char(36) user_id FK
    }
    account_challenges {
        char(64) token_hash PK
        char(36) user_id FK
        varchar(20) purpose
        bigint expires_at
    }
    auth_sessions {
        char(36) id PK
        char(36) user_id FK
        bigint expires_at
    }
    auth_refresh_tokens {
        char(64) token_hash PK
        char(36) session_id FK
        bigint used_at
        smallint active_slot
    }
    app_access_tokens {
        char(64) token_hash PK
        char(36) user_id FK
        bigint expires_at
        char(36) session_id FK
    }
```

### `password_accounts`

내부 사용자당 이메일 계정은 최대 한 건입니다. 자체 가입 시 사용자, 이메일 계정, 아기곰 한 마리를 한 트랜잭션에서 만듭니다. 로그인 수단이 늘어나도 일기와 곰의 소유자는 같은 `users.id`입니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `user_id` | `CHAR(36)` | 불가 | — | 내부 사용자와 동일한 PK |
| `email` | `VARCHAR(254)` | 불가 | — | 양끝 공백 제거, 소문자로 정규화한 이메일 |
| `password_hash` | `VARCHAR(255)` | 불가 | — | 버전과 솔트를 포함한 PBKDF2 저장값 |
| `email_verified_at` | `BIGINT` | 허용 | — | 추가 제안. 인증 완료 시각이며 미인증 상태는 NULL |
| `failed_attempts` | `INTEGER` | 불가 | `0` | 연속 로그인 실패 횟수 |
| `locked_until` | `BIGINT` | 허용 | — | 로그인 잠금 해제 시각 |

- `PK (user_id)`. `fk_password_account_user`는 `user_id → users.id`입니다.
- `uq_password_account_email`은 `UNIQUE (email)`입니다. `ck_password_attempts`는 실패 횟수가 0 이상이도록 검사합니다.

### `social_accounts`

기존 공급자 매핑을 재사용합니다. 내부 회원을 찾는 키는 서버가 검증한 공급자와 공급자 고유 식별자의 해시입니다. 이메일이 같아도 자동으로 연결하지 않습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `provider` | `VARCHAR(10)` | 불가 | — | 목표 `CHECK`는 `google`, `kakao`만 허용 |
| `subject_hash` | `CHAR(64)` | 불가 | — | 검증된 공급자 사용자 식별자의 해시 |
| `user_id` | `CHAR(36)` | 불가 | — | `users.id`를 참조하는 내부 사용자 |

- `PK (provider, subject_hash)`는 같은 소셜 계정이 여러 회원에게 연결되는 것을 막습니다. `fk_social_account_user`로 소유자를 확인합니다. `uq_social_account_user_provider`의 `UNIQUE (user_id, provider)`는 기존 제약으로 한 회원이 구글과 카카오를 각각 하나씩 연결할 수 있습니다.
- `POST /auth/social/login`은 연결된 계정의 세션을 발급합니다. `POST /auth/social/link`는 자체 계정의 접근 토큰, 별도 본인 확인, 공급자 인증 결과를 함께 검증하고 사용자가 명시적으로 요청할 때만 연결합니다. 이미 다른 회원에게 연결된 정보는 덮어쓰지 않습니다. 연결로 새 회원이나 곰을 만들지 않습니다.

### `account_challenges` · 신규 설계안

이메일 인증과 비밀번호 재설정은 모두 한 번만 사용하는 증명이 필요하므로 테이블 하나를 공유합니다. 로그인 세션이나 갱신 토큰과는 용도가 다릅니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `token_hash` | `CHAR(64)` | 불가 | — | PK. 전달한 일회용 토큰의 SHA-256 해시 |
| `user_id` | `CHAR(36)` | 불가 | — | FK → `password_accounts.user_id` |
| `purpose` | `VARCHAR(20)` | 불가 | — | `CHECK`로 `VERIFY_EMAIL`, `RESET_PASSWORD` 구분 |
| `expires_at` | `BIGINT` | 불가 | — | 만료 시각 |

요청 응답에는 토큰을 노출하지 않습니다. 확인 시 해시·목적·만료를 검사하고 해당 행을 한 번만 삭제하면서 같은 트랜잭션에서 `email_verified_at` 또는 `password_hash`를 갱신합니다. 비밀번호는 재설정할 때도 솔트를 적용한 해시로만 저장합니다.

| 용도 | 발송 요청 | 확인 요청 | 반영 결과 |
|---|---|---|---|
| `VERIFY_EMAIL` | `POST /auth/email-verifications` | `POST /auth/email-verifications/confirm` | `GET /auth/me`의 `emailVerified`가 true로 바뀝니다. |
| `RESET_PASSWORD` | `POST /auth/password-resets` | `POST /auth/password-resets/confirm` | 새 비밀번호의 해시를 저장합니다. |

두 요청 모두 `/api/v1` 아래에 있습니다. 발송 요청은 가입 여부를 노출하지 않도록 `202`, 확인 성공은 본문 없이 `204`로 제안합니다.

### `auth_sessions`

로그인 세션 하나는 동일 사용자의 토큰 묶음을 관리합니다. 생성 시점부터 30일인 세션 만료는 토큰을 갱신해도 연장되지 않습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `id` | `CHAR(36)` | 불가 | — | 세션 UUID |
| `user_id` | `CHAR(36)` | 불가 | — | 인증된 사용자 |
| `expires_at` | `BIGINT` | 불가 | — | 세션 만료 시각 |

- `PK (id)`. `fk_auth_session_user`는 `user_id → users.id`입니다.
- `uq_auth_session_owner`는 `UNIQUE (id, user_id)`입니다. 접근 토큰이 세션과 동일한 소유자를 가리키게 하는 복합 참조 기준입니다.

### `auth_refresh_tokens`

세션당 활성 갱신 토큰은 최대 한 개입니다. 사용된 토큰의 해시와 시각은 같은 토큰의 재사용을 감지하기 위해 세션에 남습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `token_hash` | `CHAR(64)` | 불가 | — | 갱신 토큰의 SHA-256 해시 |
| `session_id` | `CHAR(36)` | 불가 | — | 해당 로그인 세션 |
| `used_at` | `BIGINT` | 허용 | — | 토큰 소비 시각 |
| `active_slot` | `SMALLINT` | 허용 | — | 활성 토큰이면 `1`, 사용 후 NULL |

- `PK (token_hash)`. `fk_auth_refresh_session`은 `session_id → auth_sessions.id`와 `ON DELETE CASCADE`를 적용합니다.
- `uq_auth_refresh_active`는 `UNIQUE (session_id, active_slot)`입니다. `ck_auth_refresh_state`는 활성 슬롯 `1`과 NULL 소비 시각이 짝을 이루고, 소비 시각이 있으면 슬롯이 NULL이라는 조건을 검사합니다.
- 사용자 ID는 세션을 통해 확인합니다. 별도 만료 열을 두지 않고 해당 세션의 만료 시각을 사용합니다.

### `app_access_tokens`

HTTP Bearer 인증에 사용하는 접근 토큰입니다. 신규 토큰은 세션에 연결되고 수명은 최대 30분입니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `token_hash` | `CHAR(64)` | 불가 | — | 접근 토큰의 SHA-256 해시 |
| `user_id` | `CHAR(36)` | 불가 | — | 인증 대상 사용자 |
| `expires_at` | `BIGINT` | 불가 | — | 접근 토큰 만료 시각 |
| `session_id` | `CHAR(36)` | 허용 | — | 현재 토큰의 세션. 세션 도입 전 토큰이면 NULL |

- `PK (token_hash)`. `fk_app_access_token_user`는 `user_id → users.id`입니다.
- V5의 `fk_app_access_token_session`은 `(session_id, user_id) → auth_sessions (id, user_id)`와 `ON DELETE CASCADE`를 적용합니다. 세션이 없는 기존 토큰은 자신의 만료 시각까지 검증할 수 있습니다.
- 세션은 여러 접근 토큰을 가질 수 있습니다. 갱신 요청이 성공해 새 토큰을 발급해도 이전 접근 토큰은 자신의 만료 시각 또는 세션 폐기 전까지 유효합니다.

## 요청 재시도와 AI 사용량

```mermaid
erDiagram
    users ||--o| ai_request_quotas : "일일 추천 한도"
    characters ||..o{ character_growth_requests : "육성 요청 대상"
    food_rewards ||..o{ character_growth_requests : "사용 요청의 먹이"

    users {
        char(36) id PK
    }
    characters {
        char(36) id PK
        char(36) user_id FK
    }
    food_rewards {
        char(36) id PK
    }
    ai_request_quotas {
        char(36) user_id PK, FK
        date quota_date
        integer attempts
    }
    character_growth_requests {
        char(36) user_id PK, FK
        char(36) request_id PK
        char(36) character_id FK
        char(36) reward_id FK
        varchar(2000) response_json
    }
```

### `ai_request_quotas`

사용자별로 가장 최근에 사용량을 기록한 날짜와 그날의 추천 시도 횟수를 저장합니다. 외부 요청 본문, 사용자 초안과 추천 결과는 여기 저장하지 않습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `user_id` | `CHAR(36)` | 불가 | — | 사용자당 한 행 |
| `quota_date` | `DATE` | 불가 | — | 서울 기준 집계 날짜 |
| `attempts` | `INTEGER` | 불가 | — | 해당 날짜의 외부 요청 예약 횟수 |

- `PK (user_id)`. `fk_ai_request_quota_user`는 `user_id → users.id`입니다.
- `ck_ai_request_quota_attempts`는 `attempts > 0`을 확인합니다. 하루 최대 20건은 서비스가 같은 사용자 행을 잠근 상태에서 적용합니다.

### `character_growth_requests`

키를 지정한 먹이 사용의 성공 응답을 저장합니다. MVP의 육성 요청은 먹이 사용 한 종류이므로 동작 구분 열을 두지 않는 설계입니다. 이후 곰 상태가 바뀌더라도 첫 요청에서 보냈던 JSON을 다시 보낼 수 있습니다.

| 열 | 타입 | NULL | 기본값 | 의미 |
|---|---|---|---|---|
| `user_id` | `CHAR(36)` | 불가 | — | 요청한 사용자 |
| `request_id` | `CHAR(36)` | 불가 | — | 요청의 `Idempotency-Key` UUID |
| `character_id` | `CHAR(36)` | 불가 | — | 먹이를 받은 캐릭터 ID |
| `reward_id` | `CHAR(36)` | 불가 | — | 사용한 보상 ID |
| `response_json` | `VARCHAR(2000)` | 불가 | — | 최초 성공 응답 JSON 문자열 |

- `PK (user_id, request_id)`. 일기 저장 키와 독립적으로 사용자별 요청을 식별합니다.
- `fk_growth_request_character`는 `(user_id, character_id) → characters (user_id, id)`입니다. 사용자와의 관계는 대상 캐릭터의 소유권을 통해 확인합니다.
- `fk_growth_request_reward`는 `reward_id → food_rewards.id`입니다. 먹이 소유권은 서비스가 사용자 ID와 보상 ID를 함께 조회해 검사합니다.

## API와 데이터가 만나는 지점

아래 경로에는 `/api/v1`을 붙입니다. 요청·응답 예시는 [OpenAPI](openapi.yaml)에서 확인할 수 있습니다.

### 일기와 먹이

1. `POST /diaries`는 사용자 행을 잠그고 저장 키를 확인합니다. 서울 기준 작성일과 그때의 `RAISING` 캐릭터를 서버가 정합니다. 소유한 육성 캐릭터가 없으면 `409`로 실패하며 일기와 보상 모두 저장하지 않습니다.
2. 작성 횟수에는 제한이 없습니다. 그날 첫 성공에만 `GARLIC` 또는 `MUGWORT` 중 하나를 각각 50% 확률로 지급합니다. 일기와 먹이를 같은 트랜잭션에서 저장하고 일일 유일 키로 동시 중복 지급을 막습니다.
3. `PATCH /diaries/{diaryId}`는 본인 미삭제 일기의 `content`와 `category` 중 전달된 필드만 갱신합니다. 날짜·작성 당시 캐릭터·보상은 고정합니다. `DELETE`는 본문을 NULL로 바꾸고 삭제 시각을 남깁니다. 먹이 사용 여부, 성장, 지급 이력은 유지됩니다. 재작성해도 그날의 추가 지급은 없습니다.
4. 일기 생성의 `Idempotency-Key`는 기존 키와 현재 저장된 본문·분류가 같으면 같은 일기와 지급 결과를 반환합니다. 삭제됐거나 수정으로 입력이 달라지면 `409`를 반환하는 설계입니다. 이전 본문을 재시도용으로 따로 보관하지 않습니다.

### 먹이 사용과 자동 성장

`GET /food-rewards?state=AVAILABLE`은 사용자의 미사용 보상을 조회합니다. 원본 일기를 쓸 때의 곰과 무관하게 다음 곰에게도 먹일 수 있습니다. `POST /characters/{characterId}/feedings`는 아래 작업 전체를 원자적으로 수행합니다.

1. 일기 작성과 같은 사용자 행을 잠급니다. 같은 키·대상·보상의 재시도는 저장된 응답을 먼저 반환합니다. 키만 같고 대상이나 보상이 다르면 `409`입니다.
2. 본인의 현재 육성 곰과 본인 소유의 미사용 먹이를 확인합니다. `fed_to_character_id IS NULL`인 행 하나만 조건부로 갱신해 대상과 시각을 기록합니다. 이미 사용한 보상은 새 요청에서도 `409`입니다.
3. `feedingCount`는 이 곰이 받은 먹이 수입니다. `personalityCounts`는 그 먹이의 **지급 당시 카테고리**별 누계이고 합계는 `feedingCount`입니다. 마늘과 쑥의 효과는 같습니다. 미접속에 따른 감소나 퇴화는 없습니다.
4. 21회가 되면 기존 행을 `HUMAN`으로 바꾸고 슬롯을 비운 뒤 새 ID의 `RAISING` 행을 슬롯 `1`로 만듭니다. `character`에는 인간이 된 캐릭터, `newBear`에는 모든 누계가 0인 아기곰을 반환합니다. 1~20회에는 `newBear`가 NULL입니다. 키가 있으면 응답까지 함께 저장합니다. 한 단계라도 실패하면 먹이 사용부터 전부 롤백합니다.

| 섭취 횟수 | 0~3 | 4~8 | 9~14 | 15~20 | 21 |
|---|---|---|---|---|---|
| 응답 `stage` | `BABY_BEAR` | `YOUNG_BEAR` | `ADULT_BEAR` | `HALF_HUMAN` | `HUMAN` |
| 저장 `status` | `RAISING` | `RAISING` | `RAISING` | `RAISING` | `HUMAN` |

### 추천, 달력과 회상

- `POST /diary-category-recommendations`는 초안을 분류해 한 가지를 추천합니다. 사용자가 최종 카테고리를 선택해 일기 작성 또는 수정 시 전송합니다. 추천 호출 자체는 일기·먹이를 만들지 않습니다. 현 구현은 외부 요청 전 한도를 예약하고 외부 실패도 사용량에 포함합니다.
- `GET /calendar`는 미삭제 일기의 현재 카테고리를 날짜별로 중복 없이 보여 줍니다. `GET /diaries`는 같은 사용자의 같은 날짜를 작성 시각과 ID 오름차순으로 조회합니다.
- `GET /characters/{characterId}/memories`는 본인 인간 캐릭터에 연결된 미삭제 일기를 최신순으로 읽습니다. `text`는 현재 원문을 인용하고 `diaryId`로 `GET /diaries/{diaryId}`에 연결합니다. 기록에 없는 경험을 만들지 않습니다. 본문을 수정하면 다음 조회부터 새 원문을 사용합니다. 삭제한 일기는 조회 기준 커서로만 쓸 수 있고 결과에는 나오지 않습니다. 회상 전용 저장 테이블은 필요 없습니다.

### 계정과 세션

1. 가입은 이메일의 앞뒤 공백을 제거하고 소문자로 변환한 뒤 유일성을 확인합니다. 비밀번호는 NFC로 정규화하고 PBKDF2-HMAC-SHA256 600,000회와 16바이트 솔트로 해시합니다. `password_hash` 한 열에 식별자 `{pbkdf2-sha256-600000}`과 솔트·해시를 포함한 인코딩 결과를 저장합니다. 신규 계정은 곰 한 마리와 함께 생성됩니다. [인코더 설정](../src/main/java/com/harugom/backend/auth/AuthSecurity.java)
2. 자체 로그인은 비밀번호 검증 후 이메일 계정 행을 잠가 실패 횟수를 변경합니다. 연속 5회 실패하면 5분간 잠기고, 성공하거나 잠금 만료 뒤 다시 시도할 때 카운터를 초기화합니다. 실패 응답을 보내기 전에 카운터 변경을 커밋합니다.
3. 성공 시 30일 세션과 최대 30분 접근 토큰, 갱신 토큰을 발급합니다. 토큰 원문은 응답으로 전달하고 DB에는 해시를 저장합니다. 인증은 접근 토큰의 만료와, 세션이 연결된 경우 세션의 만료도 검사합니다.
4. 갱신 요청은 세션 행을 잠근 뒤 기존 갱신 토큰을 사용 처리하고 슬롯을 비워 새 토큰을 등록합니다. 사용된 토큰을 다시 제출하면 해당 세션을 폐기합니다. 세션 기반 로그아웃과 세션 폐기는 연결된 토큰을 FK 연쇄 삭제로 제거합니다. 세션 없는 기존 토큰은 로그아웃 시 해당 토큰만 제거합니다. 성공적인 로그인에서 그 사용자의 만료 세션을 정리합니다.
5. `DELETE /auth/me`는 본인 회원 탈퇴 요청입니다. 탈퇴가 완료되면 모든 로그인 수단과 세션으로 접근할 수 없어야 합니다. 현재 세션만 폐기하는 로그아웃과 구분합니다. 보존·파기 방식이나 탈퇴 상태 열은 아직 확정하지 않았습니다.

## 인덱스와 주요 조회

| 테이블 | 인덱스 또는 유일 키 | 사용 경로 |
|---|---|---|
| `characters` | `uq_character_active_slot (user_id, active_slot)` | 사용자별 육성 중인 곰 확인 및 중복 육성 차단 |
| `characters` | `uq_character_owner_id (user_id, id)` | 소유자까지 포함한 일기, 먹이, 육성 요청 FK의 참조 대상 |
| `diaries` | `ix_diary_owner_date (user_id, diary_date, deleted_at, created_at, id)` | 일기 날짜별 목록과 월별 달력. 같은 날 목록의 정렬 및 커서 경계를 지원 |
| `diaries` | `ix_diary_memory_page (user_id, character_id, deleted_at, created_at, id)` | 캐릭터별 활성 일기 역순 회상과 커서 조회. V7에서 이전 `ix_diary_character`를 대체 |
| `diaries` | `uq_diary_owner_create_request (user_id, create_request_id)` | 사용자별 일기 저장 재시도 탐색 |
| `diaries` | `uq_diary_owner_id_date (user_id, id, diary_date)` | 일일 보상의 같은 사용자·원본·날짜 복합 FK가 참조 |
| `food_rewards` | `uq_food_reward_daily (user_id, reward_date)`, `uq_food_reward_source (source_diary_id)` | 일일 지급 여부와 일기에서 지급된 먹이 찾기 |
| `password_accounts` | `uq_password_account_email (email)` | 이메일 중복 검사 및 로그인 |
| `auth_sessions` | `ix_auth_session_expiry (user_id, expires_at)`, `uq_auth_session_owner (id, user_id)` | 사용자 로그인 시 만료 세션 정리 및 접근 토큰의 소유권 참조 |
| `auth_refresh_tokens` | `PK (token_hash)`, `uq_auth_refresh_active (session_id, active_slot)` | 갱신 토큰 탐색 및 세션별 단일 활성 토큰 보장 |
| `app_access_tokens` | `PK (token_hash)`, `ix_app_access_token_expiry (user_id, expires_at)` | Bearer 인증 검증 및 로그인 시 만료된 세션 없는 토큰 정리 |
| `ai_request_quotas` | `PK (user_id)` | 사용자별 최근 한도 상태 조회 |
| `character_growth_requests` | `PK (user_id, request_id)` | 먹이 사용의 성공 결과 조회 |
| `social_accounts` | `PK (provider, subject_hash)`, `uq_social_account_user_provider (user_id, provider)` | 소셜 로그인과 사용자별 연결 조회 |
| `account_challenges` | `PK (token_hash)` | 일회용 인증·재설정 증명 조회 제안 |

표는 유지할 기존 키와 신규 인증 테이블의 제안 키를 정리했습니다. 실행 계획은 DB 엔진과 데이터 분포에 따라 달라집니다. 기본 키에서 찾는 일기·캐릭터와 복합 외래 키를 위해 엔진이 보조 인덱스를 만들 수 있습니다.

## 현재 구현과 차이

[현재 마이그레이션](../src/main/resources/db/migration)에는 업무 테이블 12개가 있고 JPA는 10개를 사용합니다. 목표 모델에서는 기존 `social_accounts`를 다시 사용하고 `account_challenges`를 제안합니다. 이전 코드 교환용 `login_grants`는 목표 흐름에 포함하지 않습니다. 이 문서는 기존 테이블이나 데이터를 삭제하지 않습니다.

| 영역 | 현재 V1~V8 및 Java | 목표와 전환 시 주의점 |
|---|---|---|
| 회원 | [자체 가입·로그인](../src/main/java/com/harugom/backend/auth/AuthController.java), 갱신·조회·로그아웃 지원. `POST /auth/credentials`는 기존 사용자의 비밀번호 등록용 | Google·Kakao 로그인 및 명시적 연결, 이메일 인증, 재설정, 탈퇴는 새 작업입니다. 기존 비밀번호 등록 경로는 소셜 연결 API가 아니며 목표 명세에서 제외했습니다. |
| 공급자 | V2의 `ck_social_account_provider`는 `google`과 `naver`만 허용하며 현재 두 소셜 테이블 모두 JPA 매핑이 없습니다. | `google`·`kakao` 제약으로 바꾸려면 기존 공급자 데이터와 식별자 호환성을 먼저 확인해야 합니다. |
| 일기 | [작성 서비스](../src/main/java/com/harugom/backend/diary/DiaryService.java)는 캐릭터가 없으면 `character_id`에 NULL을 허용합니다. 수정 경로가 없습니다. | 신규 저장의 연결을 강제하고 수정 API를 추가해야 합니다. 기존 NULL 행은 처리 기준을 정한 후에만 NOT NULL로 전환할 수 있습니다. |
| 성장 | [성장 서비스](../src/main/java/com/harugom/backend/character/CharacterService.java)는 21회에 `EGG`를 만들고 `egg`를 반환합니다. `POST /characters/{characterId}/hatch`로 부화합니다. | 다음 아기곰을 즉시 생성하고 `newBear`로 응답합니다. 알·수동 부화·가족·계승·꾸미기는 MVP에서 제외합니다. |
| 재시도 | V6에는 `request_action`, `ck_growth_request_action`, NULL 가능한 `reward_id`와 이전 응답 JSON이 있습니다. | 저장된 `HATCH` 요청과 이전 `egg` 응답의 처리 방침을 정한 뒤에만 열·제약을 단순화할 수 있습니다. |
| 추천·회상 | [조회 코드](../src/main/java/com/harugom/backend/insights/InsightsController.java)는 추천과 원문 발췌를 분리합니다. | 원본 ID와 인용을 유지합니다. 수정 후 원문 반영과 삭제 제외를 함께 확인해야 합니다. |

### 현재 JPA 매핑

| 테이블 | 매핑 | 확인한 세부 사항 |
|---|---|---|
| `users` | `UserEntity`, `UserRepository` | UUID 생성, 사용자 행 비관적 쓰기 잠금 |
| `characters` | `BearEntity` | UUID 소유자, 문자열 상태, `Short` 활성 슬롯 |
| `diaries` | `DiaryEntity` | 유형은 문자열 enum, 작성 시각은 DB 기본값, 삭제 시 본문 NULL |
| `food_rewards` | `FoodRewardEntity` | 두 enum의 문자열 매핑, 원본·사용 대상의 UUID |
| `password_accounts` | `PasswordAccount`, `PasswordAccountRepository` | 사용자 ID가 PK, 실패 횟수와 잠금 시각, 이메일 행 비관적 쓰기 잠금 |
| `auth_sessions`, `auth_refresh_tokens`, `app_access_tokens` | `AuthSessionEntity`, `AuthRefreshTokenEntity`, `AuthAccessTokenEntity` | 계정의 UUID형 ID와 동일한 형식의 문자열 ID를 `CHAR(36)`에 매핑하고 해시는 `CHAR(64)`로 저장 |
| `ai_request_quotas` | `AiRequestQuotaEntity` | 사용자 UUID가 PK, 기존 행은 JPA 변경 감지로 갱신 |
| `character_growth_requests` | `GrowthRequestEntity` | `@EmbeddedId`가 `user_id`와 `request_id`를 묶고, 액션은 문자열 enum |
| `social_accounts`, `login_grants` | 현재 매핑 없음 | 과거 마이그레이션과 데이터 보존용 |

저장과 조회는 Spring Data JPA와 JPQL을 사용합니다. 엔티티 간 연결은 사용자·캐릭터 ID를 명시해 조인하고, DB에서 FK·유일 키·CHECK를 검사합니다. UUID 타입 필드는 `SqlTypes.CHAR`로, 경험 유형·먹이 종류·육성 요청 액션은 `EnumType.STRING`과 `SqlTypes.VARCHAR`로 매핑합니다. `ddl-auto=validate`는 매핑의 스키마 일치를 확인하며 FK, CHECK, 인덱스 전체 점검을 대신하지는 않습니다. [Flyway 마이그레이션](../src/main/resources/db/migration) · [JPA 및 데이터소스 설정](../src/main/resources/application.properties)

## 남은 결정

- **인증과 앱 연동** — 아직 연결되지 않은 소셜 계정으로 처음 로그인할 때의 가입 절차, 공급자별 인증 결과 전달 형식, 계정 연결 전 본인 재확인 수단을 합의해야 합니다. 명세의 `providerCredential`과 `currentPassword`는 연동 검토안입니다.
- **이메일과 비밀번호** — 인증 완료 전 허용할 기능, 이메일 증명의 전달 방식·만료·재발급 제한, 비밀번호 재설정 시 기존 세션 처리 기준이 필요합니다.
- **탈퇴와 기존 데이터** — 탈퇴 시 추가 확인 및 데이터별 보존·파기 기준을 정해야 합니다. 실제 기존 데이터가 있다면 이전 소셜 연결, 알, 곰이 없는 일기와 과거 재시도 응답도 전환 방침이 필요합니다.
