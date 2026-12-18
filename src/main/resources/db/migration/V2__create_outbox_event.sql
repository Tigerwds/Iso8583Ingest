-- V2: transactional outbox for publishing to Kafka.
-- MessageIngestService inserts one row here in the SAME transaction as auth_message, so the
-- message and its event commit or roll back together. A separate relay sends unsent rows to
-- Kafka and then sets sent_at. Delivery is at-least-once: consumers deduplicate by event id.

-- Matches @SequenceGenerator(allocationSize = 50) on the OutboxEvent entity.
create sequence outbox_event_seq start with 1 increment by 50;

create table outbox_event (
    id             number(19, 0)               not null,  -- event id, also sent as a Kafka header for dedup
    aggregate_type varchar2(50 char)           not null,  -- what the event is about, e.g. 'AuthMessage'
    aggregate_id   number(19, 0)               not null,  -- its id (auth_message.id); used as the Kafka key
    event_type     varchar2(100 char)          not null,  -- e.g. 'AuthMessageReceived'
    topic          varchar2(249 char)          not null,  -- Kafka topic names are at most 249 characters
    payload        varchar2(4000 char)         not null,  -- JSON body; PAN already masked
    created_at     timestamp(9) with time zone not null,
    sent_at        timestamp(9) with time zone,           -- null = not yet published
    constraint pk_outbox_event primary key (id),
    constraint ck_outbox_event_payload_json check (payload is json)
);

-- The relay asks for "unsent rows, oldest first": where sent_at is null order by id.
-- Oracle B-tree indexes skip rows whose indexed columns are ALL null; including the
-- non-null id keeps unsent rows in the index, so the relay doesn't scan the whole table.
create index ix_outbox_event_unsent on outbox_event (sent_at, id);
