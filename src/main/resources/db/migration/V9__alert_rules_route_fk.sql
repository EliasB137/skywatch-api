delete from alert_rules ar
where not exists (
    select 1
    from routes r
    where r.id = ar.route_id
);

alter table alert_rules
    add constraint fk_alert_rules_route
        foreign key (route_id) references routes(id) on delete cascade;
