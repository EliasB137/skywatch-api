CREATE TABLE users (
    id          UUID                     NOT NULL,
    api_key_hash VARCHAR(64)             NOT NULL,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uq_users_api_key_hash UNIQUE (api_key_hash)
);
