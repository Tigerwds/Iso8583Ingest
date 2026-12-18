-- V1: initial schema for persisted ISO 8583 messages.
-- Matches the AuthMessage entity; Hibernate checks it at startup (ddl-auto: validate).
-- Never edit this file once applied: Flyway stores its checksum. Add V2, V3, ... instead.

-- INCREMENT BY must equal @SequenceGenerator(allocationSize = 50): Hibernate's pooled
-- optimizer hands out 50 ids per nextval, so a mismatch leads to duplicate keys.
create sequence auth_message_seq start with 1 increment by 50;

create table auth_message (
    id          number(19, 0)               not null,
    mti         varchar2(4 char)            not null,
    received_at timestamp(9) with time zone not null,
    constraint pk_auth_message primary key (id)
);

-- One row per ISO 8583 field (@ElementCollection Map<Integer, String>).
-- field_value holds the PAN masked (first 6 + last 4), never in clear text.
create table auth_message_field (
    message_id   number(19, 0)     not null,
    field_number number(10, 0)     not null,
    field_value  varchar2(999 char),
    constraint pk_auth_message_field primary key (message_id, field_number),
    constraint fk_auth_message_field_message
        foreign key (message_id) references auth_message (id)
);
