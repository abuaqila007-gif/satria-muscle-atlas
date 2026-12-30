-- Admin-issued premium license records for BODY RECOVERY 007.
create table if not exists public.satria_premium_orders (
  id uuid primary key default gen_random_uuid(),
  license_id uuid not null unique references public.satria_premium_licenses(id) on delete cascade,
  buyer_name text not null,
  buyer_whatsapp text not null,
  amount integer not null default 50000 check (amount = 50000),
  payment_status text not null default 'paid' check (payment_status in ('paid')),
  created_at timestamptz not null default now(),
  paid_at timestamptz not null default now()
);

alter table public.satria_premium_orders enable row level security;
-- No client policies. Only the issue-license Edge Function service role can write.
