-- SATRIA ANATOMI 3D PREMIUM
-- Jalankan di Supabase SQL Editor setelah meninjau kebijakan akses.
-- Tidak menyimpan nomor admin atau secret key di repository.

create table if not exists public.satria_profiles (
  user_id uuid primary key references auth.users(id) on delete cascade,
  phone text not null unique,
  display_name text,
  role text not null default 'user' check (role in ('user','admin')),
  approval_status text not null default 'pending' check (approval_status in ('pending','approved','rejected')),
  legacy_eligible boolean not null default false,
  created_at timestamptz not null default now(),
  reviewed_at timestamptz,
  reviewed_by uuid references auth.users(id)
);

create table if not exists public.satria_licenses (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null unique references auth.users(id) on delete cascade,
  license_type text not null default 'none' check (license_type in ('none','premium_lifetime')),
  license_status text not null default 'inactive' check (license_status in ('inactive','active','revoked')),
  source text not null default 'none' check (source in ('none','legacy_grant','purchase','admin_grant')),
  activated_at timestamptz,
  created_at timestamptz not null default now()
);

create table if not exists public.satria_orders (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references auth.users(id) on delete cascade,
  product_code text not null default 'premium_lifetime',
  amount_idr bigint,
  payment_status text not null default 'pending' check (payment_status in ('pending','paid','rejected','refunded')),
  payment_reference text,
  created_at timestamptz not null default now(),
  reviewed_at timestamptz,
  reviewed_by uuid references auth.users(id)
);

create or replace function public.satria_is_admin()
returns boolean
language sql
stable
security definer
set search_path = ''
as $$
  select exists (
    select 1 from public.satria_profiles p
    where p.user_id = (select auth.uid()) and p.role = 'admin'
      and p.approval_status = 'approved'
  );
$$;

create or replace function public.satria_handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.satria_profiles (user_id, phone, display_name)
  values (new.id, coalesce(new.phone, ''), coalesce(new.raw_user_meta_data ->> 'display_name', ''));
  insert into public.satria_licenses (user_id) values (new.id);
  return new;
end;
$$;

drop trigger if exists satria_auth_user_created on auth.users;
create trigger satria_auth_user_created
after insert on auth.users
for each row execute function public.satria_handle_new_user();

alter table public.satria_profiles enable row level security;
alter table public.satria_licenses enable row level security;
alter table public.satria_orders enable row level security;

drop policy if exists "profile read own or admin" on public.satria_profiles;
create policy "profile read own or admin" on public.satria_profiles
for select to authenticated
using (user_id = (select auth.uid()) or public.satria_is_admin());

drop policy if exists "admin update profiles" on public.satria_profiles;
create policy "admin update profiles" on public.satria_profiles
for update to authenticated
using (public.satria_is_admin())
with check (public.satria_is_admin());

drop policy if exists "license read own or admin" on public.satria_licenses;
create policy "license read own or admin" on public.satria_licenses
for select to authenticated
using (user_id = (select auth.uid()) or public.satria_is_admin());

drop policy if exists "admin manage licenses" on public.satria_licenses;
create policy "admin manage licenses" on public.satria_licenses
for all to authenticated
using (public.satria_is_admin())
with check (public.satria_is_admin());

drop policy if exists "orders read own or admin" on public.satria_orders;
create policy "orders read own or admin" on public.satria_orders
for select to authenticated
using (user_id = (select auth.uid()) or public.satria_is_admin());

drop policy if exists "users create own orders" on public.satria_orders;
create policy "users create own orders" on public.satria_orders
for insert to authenticated
with check (user_id = (select auth.uid()) and payment_status = 'pending');

drop policy if exists "admin manage orders" on public.satria_orders;
create policy "admin manage orders" on public.satria_orders
for update to authenticated
using (public.satria_is_admin())
with check (public.satria_is_admin());

-- PENTING: setelah akun admin didaftarkan melalui aplikasi,
-- promosikan akun admin secara manual di SQL Editor dengan mencocokkan nomor:
-- update public.satria_profiles
-- set role = 'admin', approval_status = 'approved', reviewed_at = now()
-- where phone = '+62XXXXXXXXXXX';
--
-- Jangan pernah menaruh service_role/secret key di aplikasi Android atau repository.
