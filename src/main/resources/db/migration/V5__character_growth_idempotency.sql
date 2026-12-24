CREATE TABLE character_growth_requests (
    user_id CHAR(36) NOT NULL,
    request_id CHAR(36) NOT NULL,
    request_action VARCHAR(5) NOT NULL,
    character_id CHAR(36) NOT NULL,
    reward_id CHAR(36),
    response_json VARCHAR(2000) NOT NULL,
    PRIMARY KEY (user_id, request_id),
    CONSTRAINT fk_growth_request_character FOREIGN KEY (user_id, character_id)
        REFERENCES characters (user_id, id),
    CONSTRAINT fk_growth_request_reward FOREIGN KEY (reward_id) REFERENCES food_rewards (id),
    CONSTRAINT ck_growth_request_action CHECK (
        (request_action = 'FEED' AND reward_id IS NOT NULL)
        OR (request_action = 'HATCH' AND reward_id IS NULL)
    )
);
