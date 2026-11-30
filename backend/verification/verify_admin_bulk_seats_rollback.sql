-- Rollback-only verification for transactional bulk seat generation.
begin;

do $test$
declare
  v_admin uuid;
  v_room uuid;
  v_row text := 'Z' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 4));
  v_result jsonb;
  v_showtimes int;
  v_inventory int;
begin
  select user_id into v_admin from public.user_roles where role = 'ADMIN' limit 1;
  select r.id into v_room from public.screening_rooms r
  where r.is_active and exists (
    select 1 from public.showtimes sh
    where sh.room_id = r.id and sh.status = 'SCHEDULED' and sh.starts_at > now()
  ) limit 1;
  if v_admin is null or v_room is null then raise exception 'Missing admin or future room fixture'; end if;

  perform set_config('request.jwt.claim.sub', v_admin::text, true);
  perform set_config('request.jwt.claims', jsonb_build_object('sub', v_admin, 'role', 'authenticated')::text, true);
  v_result := public.admin_save_entity('seats', jsonb_build_object(
    'room_id', v_room, 'row_label', v_row, 'seat_number', '901', 'seat_number_end', '903',
    'seat_category', 'STANDARD', 'is_accessible', false, 'is_active', true));

  if (v_result->>'created_count')::int <> 3 then raise exception 'Expected 3 created seats: %', v_result; end if;
  if (select count(*) from public.room_seats where room_id=v_room and row_label=v_row and seat_number between 901 and 903) <> 3 then
    raise exception 'Room seat insert mismatch';
  end if;

  select count(*) into v_showtimes from public.showtimes
  where room_id=v_room and status='SCHEDULED' and starts_at>now();
  select count(*) into v_inventory from public.showtime_seats ss
  join public.room_seats s on s.id=ss.seat_id
  where s.room_id=v_room and s.row_label=v_row and s.seat_number between 901 and 903 and ss.state='AVAILABLE';
  if v_inventory <> v_showtimes*3 then raise exception 'Inventory backfill mismatch'; end if;

  begin
    perform public.admin_save_entity('seats', jsonb_build_object(
      'room_id', v_room, 'row_label', v_row, 'seat_number', '902', 'seat_number_end', '904',
      'seat_category', 'STANDARD', 'is_accessible', false, 'is_active', true));
    raise exception 'Duplicate range unexpectedly succeeded';
  exception when sqlstate 'PT409' then null;
  end;
end $test$;

rollback;
select 'BULK_SEAT_TRANSACTION_OK' result;
