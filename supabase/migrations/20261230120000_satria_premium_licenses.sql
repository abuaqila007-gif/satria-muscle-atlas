-- SATRIA Premium license schema
create extension if not exists pgcrypto;

create table if not exists public.satria_premium_licenses (
  id uuid primary key default gen_random_uuid(),
  token_hash text not null unique,
  license_type text not null check (license_type in ('master','standard')),
  is_active boolean not null default true,
  max_devices integer not null default 2 check (max_devices >= 1),
  note text,
  created_at timestamptz not null default now()
);

create table if not exists public.satria_premium_activations (
  id uuid primary key default gen_random_uuid(),
  license_id uuid not null references public.satria_premium_licenses(id) on delete cascade,
  device_hash text not null,
  first_activated_at timestamptz not null default now(),
  last_seen_at timestamptz not null default now(),
  unique (license_id, device_hash)
);

alter table public.satria_premium_licenses enable row level security;
alter table public.satria_premium_activations enable row level security;
-- No client policies: only the Edge Function service role can read/write these tables.

create or replace function public.satria_activate_license(p_token_hash text, p_device_hash text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  lic public.satria_premium_licenses%rowtype;
  device_count integer;
begin
  select * into lic
  from public.satria_premium_licenses
  where token_hash = p_token_hash and is_active = true
  for update;

  if not found then
    return jsonb_build_object('ok', false, 'reason', 'invalid');
  end if;

  if exists (
    select 1 from public.satria_premium_activations
    where license_id = lic.id and device_hash = p_device_hash
  ) then
    update public.satria_premium_activations
      set last_seen_at = now()
      where license_id = lic.id and device_hash = p_device_hash;
    return jsonb_build_object('ok', true, 'license_type', lic.license_type, 'max_devices', lic.max_devices);
  end if;

  select count(*) into device_count
  from public.satria_premium_activations
  where license_id = lic.id;

  if lic.license_type <> 'master' and device_count >= lic.max_devices then
    return jsonb_build_object('ok', false, 'reason', 'device_limit', 'max_devices', lic.max_devices);
  end if;

  insert into public.satria_premium_activations(license_id, device_hash)
  values (lic.id, p_device_hash);

  return jsonb_build_object('ok', true, 'license_type', lic.license_type, 'max_devices', lic.max_devices);
end;
$$;

revoke all on function public.satria_activate_license(text,text) from public, anon, authenticated;
grant execute on function public.satria_activate_license(text,text) to service_role;

-- Master token SATRIA (admin + pengguna lama), unlimited devices.
insert into public.satria_premium_licenses(token_hash, license_type, max_devices, note)
values ('1636a45e16db3560216e31b50fe753713b4433a8f8831dc4f9a5dbcba88a071e', 'master', 2147483647, 'Master SATRIA: admin dan pengguna lama; unlimited devices')
on conflict (token_hash) do update
set license_type='master', is_active=true, max_devices=2147483647,
    note='Master SATRIA: admin dan pengguna lama; unlimited devices';
