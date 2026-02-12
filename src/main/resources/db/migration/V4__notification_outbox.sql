create table notification_outbox (
     id bigserial primary key,

-- link to what triggered it (idempotency anchor)
     alert_event_id bigint not null references alert_events(id) on delete cascade,
     constraint uq_outbox_alert_event unique (alert_event_id),

-- “where to send” (Phase 7 keeps it global; later we’ll make it per-user)
     channel varchar(20) not null default 'WEBHOOK',

-- payload to deliver
     payload text not null,

     status varchar(20) not null default 'PENDING', -- PENDING, SENT, DEAD
     attempts int not null default 0,
     next_attempt_at timestamptz not null default now(),
     last_error text null,

     created_at timestamptz not null default now(),
     sent_at timestamptz null
);

create index idx_outbox_pending on notification_outbox(status, next_attempt_at);
