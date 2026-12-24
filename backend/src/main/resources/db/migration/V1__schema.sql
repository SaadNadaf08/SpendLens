create table users (
    id uuid primary key default gen_random_uuid(),
    email text unique not null,
    password_hash text not null,
    created_at timestamptz not null default now()
);

create table categories (
    id smallint primary key,
    name text unique not null
);

create table uploads (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references users,
    filename text not null,
    file_sha256 char(64) not null,
    accepted_count integer not null default 0,
    duplicate_count integer not null default 0,
    rejected_count integer not null default 0,
    created_at timestamptz not null default now()
);

create table rejected_rows (
    id bigint generated always as identity primary key,
    upload_id uuid not null references uploads,
    row_number integer not null,
    raw_line text not null,
    reason text not null
);

create table transactions (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references users,
    upload_id uuid not null references uploads,
    txn_date date not null,
    description text not null,
    normalized_merchant text not null,
    amount_paise bigint not null check (amount_paise > 0),
    direction text not null check (direction in ('DEBIT','CREDIT')),
    balance_paise bigint,
    fingerprint char(64) not null,
    category_id smallint references categories,
    category_source text not null default 'NONE' check (category_source in ('RULE','LLM','USER','NONE')),
    created_at timestamptz not null default now(),
    unique(user_id, fingerprint)
);
create index transactions_date on transactions(user_id, txn_date);
create index transactions_merchant on transactions(user_id, normalized_merchant);

create table merchant_overrides (
    user_id uuid references users,
    normalized_merchant text,
    category_id smallint not null references categories,
    primary key(user_id, normalized_merchant)
);

create table llm_category_cache (
    normalized_merchant text primary key,
    category_id smallint not null references categories,
    confidence numeric not null check (confidence between 0 and 1),
    created_at timestamptz not null default now()
);

create table anomalies (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references users,
    transaction_id uuid not null references transactions,
    type text not null check (type in ('LARGE_FOR_CATEGORY','POSSIBLE_DUPLICATE','NEW_MERCHANT_LARGE')),
    severity text not null check (severity in ('LOW','MEDIUM','HIGH')),
    reason text not null,
    dismissed boolean not null default false,
    created_at timestamptz not null default now(),
    unique(transaction_id, type)
);
