create table stock_balances (
    id bigserial primary key,
    account_id varchar(120) not null,
    sku varchar(160) not null,
    available integer not null check (available >= 0),
    updated_at timestamptz not null,
    version bigint not null default 0,
    constraint uk_stock_balances_account_sku unique (account_id, sku)
);

create table received_events (
    id bigserial primary key,
    event_id varchar(160) not null,
    type varchar(60) not null,
    status varchar(40) not null,
    occurred_at timestamptz not null,
    received_at timestamptz not null,
    account_id varchar(120) not null,
    sku varchar(160) not null,
    marketplace varchar(120),
    external_order_id varchar(160),
    quantity integer,
    available integer,
    quantity_sent integer,
    reason varchar(500),
    logical_key varchar(700),
    message varchar(1000),
    constraint uk_received_events_event_id unique (event_id),
    constraint uk_received_events_logical_key unique (logical_key)
);

create index idx_received_events_status on received_events (status, received_at);
create index idx_received_events_stock on received_events (account_id, sku, occurred_at);

create table stock_audit_entries (
    id bigserial primary key,
    event_id varchar(160) not null,
    type varchar(60) not null,
    status varchar(40) not null,
    occurred_at timestamptz not null,
    recorded_at timestamptz not null,
    account_id varchar(120) not null,
    sku varchar(160) not null,
    marketplace varchar(120),
    external_order_id varchar(160),
    delta integer,
    balance_after integer,
    message varchar(1000)
);

create index idx_stock_audit_stock_timeline on stock_audit_entries (account_id, sku, occurred_at, recorded_at);
