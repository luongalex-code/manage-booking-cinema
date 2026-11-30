-- Read-only contract checks for the RPC baseline. Run in Supabase SQL editor.
do $$
declare
  fn text;
  required_functions text[] := array[
    'hold_seats_and_create_booking(uuid,uuid[],uuid)',
    'release_seat_hold(uuid)',
    'confirm_demo_payment(uuid,text,uuid)',
    'cancel_confirmed_booking(uuid)',
    'admin_dashboard_stats()',
    'admin_list_entities(text)',
    'admin_save_entity(text,jsonb)',
    'admin_archive_entity(text,uuid)',
    'admin_cancel_booking(uuid,text)',
    'admin_check_in_booking(uuid,text)',
    'admin_save_cinema(jsonb)',
    'admin_archive_cinema(uuid)'
  ];
begin
  foreach fn in array required_functions loop
    if to_regprocedure('public.' || fn) is null then
      raise exception 'Missing RPC: public.%', fn;
    end if;
  end loop;

  if exists (
    select 1 from unnest(required_functions) f(signature)
    where not (select p.prosecdef from pg_proc p where p.oid = to_regprocedure('public.' || f.signature))
  ) then
    raise exception 'Every application RPC must remain SECURITY DEFINER';
  end if;

  if exists (
    select 1 from unnest(required_functions) f(signature)
    where has_function_privilege('anon', 'public.' || f.signature, 'EXECUTE')
  ) then
    raise exception 'anon must not execute protected application RPCs';
  end if;

  if not position('r.cinema_id,r.name room_name' in
      pg_get_functiondef('public.admin_list_entities(text)'::regprocedure)) > 0 then
    raise exception 'Seat admin payload must expose cinema_id';
  end if;

  if not position('generate_series(v_first,v_last)' in
      pg_get_functiondef('public.admin_save_entity(text,jsonb)'::regprocedure)) > 0 then
    raise exception 'Seat admin RPC must support transactional bulk generation';
  end if;
end $$;

select 'RPC contract OK' as result;
