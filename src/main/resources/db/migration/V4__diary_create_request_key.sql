ALTER TABLE diaries ADD COLUMN create_request_id CHAR(36);

CREATE UNIQUE INDEX uq_diary_owner_create_request ON diaries (user_id, create_request_id);
