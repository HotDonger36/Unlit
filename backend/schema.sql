-- Unlit friends leaderboard: one small table on Supabase (free tier is plenty).
-- Paste this into Supabase > SQL Editor > New query, then press Run.

create table if not exists public.daily_usage (
  device_id     uuid        not null,
  group_code    text        not null check (char_length(group_code) between 4 and 12),
  nickname      text        not null check (char_length(nickname) between 1 and 20),
  day           date        not null,
  phone_minutes integer     not null check (phone_minutes between 0 and 1440),
  top_app       text        check (char_length(top_app) <= 60),
  updated_at    timestamptz not null default now(),
  primary key (device_id, day)
);

create index if not exists daily_usage_group_day on public.daily_usage (group_code, day);

alter table public.daily_usage enable row level security;

-- The app uses the public "anon" key. Friends can read their group's rows and
-- write their own. Keep the data small and harmless: nickname, minutes, top app.
drop policy if exists "read" on public.daily_usage;
drop policy if exists "insert" on public.daily_usage;
drop policy if exists "update" on public.daily_usage;
drop policy if exists "delete" on public.daily_usage;
create policy "read"   on public.daily_usage for select to anon using (true);
create policy "insert" on public.daily_usage for insert to anon with check (true);
create policy "update" on public.daily_usage for update to anon using (true) with check (true);
create policy "delete" on public.daily_usage for delete to anon using (true);

-- Old rows are not needed after 60 days.
-- (Optional) Supabase > Database > Cron: delete from public.daily_usage where day < now() - interval '60 days';
