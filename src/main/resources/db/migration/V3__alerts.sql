create table alert_rules (
    id uuid primary key,
    route_id uuid not null,
    active boolean not null default true,

    -- ABSOLUTE threshold rule
    target_price numeric(12,2) not null,
    currency varchar(3) not null,

    cooldown_minutes int not null default 60,
    last_triggered_at timestamptz null,

    created_at timestamptz not null default now()
);

create index idx_alert_rules_route on alert_rules(route_id);

create table alert_events (
    id bigserial primary key,
    rule_id uuid not null references alert_rules(id) on delete cascade,
    snapshot_id bigint not null references price_snapshots(id) on delete cascade,
    triggered_at timestamptz not null default now(),
    delivered boolean not null default false,

    -- prevent duplicates for same snapshot
    constraint uq_rule_snapshot unique (rule_id, snapshot_id)
);

create index idx_alert_events_rule on alert_events(rule_id);
