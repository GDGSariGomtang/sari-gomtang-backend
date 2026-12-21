CREATE TABLE users (
    id CHAR(36) PRIMARY KEY
);

CREATE TABLE characters (
    id CHAR(36) PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    status VARCHAR(10) NOT NULL,
    active_slot SMALLINT,
    CONSTRAINT fk_character_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT uq_character_owner_id UNIQUE (user_id, id),
    CONSTRAINT uq_character_active_slot UNIQUE (user_id, active_slot),
    CONSTRAINT ck_character_active_slot CHECK (
        (status = 'RAISING' AND active_slot IS NOT NULL AND active_slot = 1)
        OR (status IN ('EGG', 'HUMAN') AND active_slot IS NULL)
    )
);

CREATE TABLE diaries (
    id CHAR(36) PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    character_id CHAR(36),
    diary_date DATE NOT NULL,
    content VARCHAR(5000),
    category VARCHAR(10) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at TIMESTAMP(6),
    CONSTRAINT fk_diary_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_diary_character FOREIGN KEY (user_id, character_id) REFERENCES characters (user_id, id),
    CONSTRAINT uq_diary_owner_id_date UNIQUE (user_id, id, diary_date),
    CONSTRAINT ck_diary_category CHECK (category IN ('SUNLIGHT', 'MOONLIGHT', 'WISDOM', 'COURAGE', 'LOVE')),
    CONSTRAINT ck_diary_content CHECK (
        (deleted_at IS NULL AND content IS NOT NULL)
        OR (deleted_at IS NOT NULL AND content IS NULL)
    )
);

CREATE INDEX ix_diary_owner_date ON diaries (user_id, diary_date, deleted_at, created_at, id);
CREATE INDEX ix_diary_character ON diaries (user_id, character_id, deleted_at);

CREATE TABLE food_rewards (
    id CHAR(36) PRIMARY KEY,
    user_id CHAR(36) NOT NULL,
    source_diary_id CHAR(36) NOT NULL,
    reward_date DATE NOT NULL,
    food_type VARCHAR(10) NOT NULL,
    category VARCHAR(10) NOT NULL,
    fed_to_character_id CHAR(36),
    fed_at TIMESTAMP(6),
    CONSTRAINT uq_food_reward_daily UNIQUE (user_id, reward_date),
    CONSTRAINT uq_food_reward_source UNIQUE (source_diary_id),
    CONSTRAINT fk_food_reward_diary FOREIGN KEY (user_id, source_diary_id, reward_date)
        REFERENCES diaries (user_id, id, diary_date),
    CONSTRAINT fk_food_reward_character FOREIGN KEY (user_id, fed_to_character_id)
        REFERENCES characters (user_id, id),
    CONSTRAINT ck_food_reward_type CHECK (food_type IN ('GARLIC', 'MUGWORT')),
    CONSTRAINT ck_food_reward_category CHECK (category IN ('SUNLIGHT', 'MOONLIGHT', 'WISDOM', 'COURAGE', 'LOVE')),
    CONSTRAINT ck_food_reward_feeding CHECK (
        (fed_to_character_id IS NULL AND fed_at IS NULL)
        OR (fed_to_character_id IS NOT NULL AND fed_at IS NOT NULL)
    )
);
