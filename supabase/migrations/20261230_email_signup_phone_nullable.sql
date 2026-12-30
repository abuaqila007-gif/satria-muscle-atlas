-- SATRIA ANATOMI 3D: compatibility fix for email/password registration
-- Run once in Supabase SQL Editor.
alter table public.satria_profiles alter column phone drop not null;

create or replace function public.satria_handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.satria_profiles (user_id, phone, display_name)
  values (
    new.id,
    nullif(coalesce(new.phone, new.raw_user_meta_data ->> 'phone', ''), ''),
    coalesce(new.raw_user_meta_data ->> 'display_name', '')
  );
  insert into public.satria_licenses (user_id) values (new.id)
  on conflict (user_id) do nothing;
  return new;
end;
$$;
