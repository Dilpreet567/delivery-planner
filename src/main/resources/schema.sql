create table if not exists projects(id text primary key, revision bigint not null, data jsonb not null);
create table if not exists history(project text, revision bigint, actor text, event text, recorded timestamptz default now(), snapshot jsonb not null, primary key(project,revision));
create table if not exists notices(id text primary key, project text, recipient text, subject text, body text, state text default 'Queued', attempts int default 0, retry timestamptz default now(), created timestamptz default now());
create index if not exists notice_due on notices(state,retry);
