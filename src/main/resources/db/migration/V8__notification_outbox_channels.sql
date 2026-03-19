alter table notification_outbox
    drop constraint if exists uq_outbox_alert_event;

alter table notification_outbox
    add constraint uq_outbox_alert_event_channel unique (alert_event_id, channel);
