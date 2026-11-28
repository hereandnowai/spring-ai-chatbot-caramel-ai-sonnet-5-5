-- User accounts, the one durable data store (feature 002, data-model.md, User).
-- Never edit this file after it has run anywhere. Later schema changes are new migrations.
create table users (
    id            uuid         primary key,
    email         varchar(254) not null, -- stored trimmed and lower-cased
    password_hash text         not null, -- encoder output only, never a readable password
    created_at    timestamptz  not null default now()
);

-- Addresses that differ only in letter case are one account. This index is also the final guard
-- against two simultaneous sign-ups for the same address.
create unique index users_email_lower_key on users (lower(email));
