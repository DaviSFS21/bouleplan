-- The spaces keep Flyway from skipping the placeholder after a dollar sign; btrim removes them.
-- The seeded local user becomes the owner's account; the placeholder is fed by BOULEPLAN_OWNER_EMAIL.
update app_user
set email = lower(btrim($owner$ ${ownerEmail} $owner$))
where id = '00000000-0000-0000-0000-000000000001';

alter table app_user
    alter column email set not null,
    add column email_verified_at     timestamptz,
    add column terms_accepted_at     timestamptz,
    add column terms_version         text,
    add column deletion_requested_at timestamptz,
    add constraint app_user_email_normalized check (email = lower(btrim(email)) and email <> '');

-- Only the SHA-256 of the cookie token is stored, so a leaked database holds no usable session.
create table user_session (
    id           uuid        primary key,
    user_id      uuid        not null references app_user (id),
    token_hash   bytea       not null unique,
    created_at   timestamptz not null default now(),
    last_seen_at timestamptz not null default now(),
    expires_at   timestamptz not null
);

create index user_session_user_idx on user_session (user_id);

-- A first sign-in has no user yet, so a token belongs to an email address, not to a user.
create table login_token (
    id         uuid         primary key,
    email      varchar(254) not null,
    token_hash bytea        not null unique,
    code_hash  bytea        not null,
    expires_at timestamptz  not null,
    used_at    timestamptz,
    attempts   integer      not null default 0
        constraint login_token_attempts_not_negative check (attempts >= 0),
    created_at timestamptz  not null default now(),
    constraint login_token_email_normalized check (email = lower(btrim(email)) and email <> '')
);

create index login_token_email_created_idx on login_token (email, created_at);

-- Google accounts are keyed by the stable "sub" claim, never by email.
create table user_identity (
    id         uuid        primary key,
    user_id    uuid        not null references app_user (id),
    provider   text        not null
        constraint user_identity_provider_valid check (provider = 'google'),
    subject    text        not null
        constraint user_identity_subject_not_blank check (btrim(subject) <> ''),
    created_at timestamptz not null default now(),
    constraint user_identity_provider_subject_key unique (provider, subject)
);

create index user_identity_user_idx on user_identity (user_id);
