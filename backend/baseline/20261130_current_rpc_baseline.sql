-- Current RPC baseline exported from linked Supabase project on 2026-11-30.
-- Apply after the base cinema schema. This file contains no data or secrets.
-- Review in staging before applying to another project.

begin;

CREATE OR REPLACE FUNCTION public.current_user_is_admin()
 RETURNS boolean
 LANGUAGE sql
 STABLE SECURITY DEFINER
 SET search_path TO ''
AS $function$
  select exists(select 1 from public.user_roles ur where ur.user_id=(select auth.uid()) and ur.role='ADMIN')
$function$;

revoke all on function public.current_user_is_admin() from public, anon, authenticated;
grant execute on function public.current_user_is_admin() to authenticated;
grant execute on function public.current_user_is_admin() to service_role;

CREATE OR REPLACE FUNCTION public.confirm_booking_without_payment(p_booking_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user_id uuid := (select auth.uid()); v_booking record; v_showtime_id uuid;
  v_seat_ids uuid[]; v_locked_count int; v_ticket_ids uuid[];
  v_now timestamptz := clock_timestamp();
begin
  if v_user_id is null then raise exception 'AUTH_REQUIRED' using errcode='PT401', hint='Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'; end if;
  if p_booking_id is null then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Mã đơn đặt vé không hợp lệ.'; end if;
  select b.showtime_id into v_showtime_id from public.bookings b where b.id=p_booking_id;
  select array_agg(bi.seat_id order by bi.seat_id) into v_seat_ids from public.booking_items bi where bi.booking_id=p_booking_id;
  if v_showtime_id is null or v_seat_ids is null then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Không tìm thấy đơn đặt vé hoặc danh sách ghế.'; end if;
  perform 1 from public.showtime_seats ss where ss.showtime_id=v_showtime_id and ss.seat_id=any(v_seat_ids) order by ss.seat_id for update;
  select b.id,b.user_id,b.showtime_id,b.status,b.expires_at,b.booking_code,b.total_vnd into v_booking from public.bookings b where b.id=p_booking_id for update;
  if not found then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Không tìm thấy đơn đặt vé.'; end if;
  if v_booking.user_id<>v_user_id then raise exception 'NOT_BOOKING_OWNER' using errcode='PT403', hint='Bạn không có quyền xác nhận đơn đặt vé này.'; end if;
  if v_booking.status='CONFIRMED' then
    select array_agg(t.id order by t.issued_at,t.id) into v_ticket_ids from public.tickets t join public.booking_items bi on bi.id=t.booking_item_id where bi.booking_id=p_booking_id and t.status='ISSUED';
    return jsonb_build_object('success',true,'booking_id',p_booking_id,'booking_code',v_booking.booking_code,'status','CONFIRMED','total_vnd',v_booking.total_vnd,'ticket_ids',coalesce(to_jsonb(v_ticket_ids),'[]'::jsonb),'idempotent_replayed',true);
  end if;
  if v_booking.status<>'PENDING_PAYMENT' then raise exception 'BOOKING_NOT_PENDING' using errcode='PT409', hint='Đơn đặt vé không còn ở trạng thái chờ xác nhận.'; end if;
  if v_booking.expires_at<=v_now then raise exception 'BOOKING_HOLD_EXPIRED' using errcode='PT410', hint='Thời gian giữ ghế đã hết. Vui lòng chọn lại ghế.'; end if;
  select count(*) into v_locked_count from public.showtime_seats ss where ss.showtime_id=v_showtime_id and ss.seat_id=any(v_seat_ids) and ss.state='HELD' and ss.allocation_booking_id=p_booking_id and ss.hold_expires_at>v_now;
  if v_locked_count<>array_length(v_seat_ids,1) then raise exception 'SEATS_NOT_HELD' using errcode='PT409', hint='Một hoặc nhiều ghế không còn được giữ cho đơn này.'; end if;
  update public.bookings set status='CONFIRMED',confirmed_at=v_now,updated_at=v_now where id=p_booking_id;
  update public.showtime_seats set state='BOOKED',hold_expires_at=null,updated_at=v_now where showtime_id=v_showtime_id and seat_id=any(v_seat_ids) and allocation_booking_id=p_booking_id;
  insert into public.tickets(booking_item_id,status,issued_at) select bi.id,'ISSUED',v_now from public.booking_items bi where bi.booking_id=p_booking_id on conflict(booking_item_id) do nothing;
  select array_agg(t.id order by t.issued_at,t.id) into v_ticket_ids from public.tickets t join public.booking_items bi on bi.id=t.booking_item_id where bi.booking_id=p_booking_id and t.status='ISSUED';
  return jsonb_build_object('success',true,'booking_id',p_booking_id,'booking_code',v_booking.booking_code,'status','CONFIRMED','total_vnd',v_booking.total_vnd,'ticket_ids',coalesce(to_jsonb(v_ticket_ids),'[]'::jsonb),'confirmed_at',v_now,'idempotent_replayed',false);
end;
$function$;

revoke all on function public.confirm_booking_without_payment(p_booking_id uuid) from public, anon, authenticated;
grant execute on function public.confirm_booking_without_payment(p_booking_id uuid) to authenticated;
grant execute on function public.confirm_booking_without_payment(p_booking_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.cancel_confirmed_booking_legacy(p_booking_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user_id uuid := (select auth.uid()); v_booking record; v_showtime_id uuid;
  v_starts_at timestamptz; v_seat_ids uuid[]; v_used_count int; v_released_count int;
  v_now timestamptz := clock_timestamp();
begin
  if v_user_id is null then raise exception 'AUTH_REQUIRED' using errcode='PT401', hint='Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.'; end if;
  if p_booking_id is null then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Mã đơn đặt vé không hợp lệ.'; end if;
  select b.showtime_id into v_showtime_id from public.bookings b where b.id=p_booking_id;
  select array_agg(bi.seat_id order by bi.seat_id) into v_seat_ids from public.booking_items bi where bi.booking_id=p_booking_id;
  if v_showtime_id is null or v_seat_ids is null then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Không tìm thấy đơn đặt vé.'; end if;
  perform 1 from public.showtime_seats ss where ss.showtime_id=v_showtime_id and ss.seat_id=any(v_seat_ids) order by ss.seat_id for update;
  select b.id,b.user_id,b.status,b.showtime_id,b.booking_code into v_booking from public.bookings b where b.id=p_booking_id for update;
  if not found then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404', hint='Không tìm thấy đơn đặt vé.'; end if;
  if v_booking.user_id<>v_user_id then raise exception 'NOT_BOOKING_OWNER' using errcode='PT403', hint='Bạn không có quyền hủy đơn đặt vé này.'; end if;
  if v_booking.status='CANCELLED' then return jsonb_build_object('success',true,'booking_id',p_booking_id,'status','CANCELLED','released_seat_count',0,'idempotent_replayed',true); end if;
  if v_booking.status<>'CONFIRMED' then raise exception 'BOOKING_NOT_CONFIRMED' using errcode='PT409', hint='Chỉ có thể hủy đơn đặt vé đã xác nhận.'; end if;
  select sh.starts_at into v_starts_at from public.showtimes sh where sh.id=v_showtime_id;
  if v_starts_at is null or v_starts_at<=v_now then raise exception 'SHOWTIME_ALREADY_STARTED' using errcode='PT422', hint='Không thể hủy vé khi suất chiếu đã bắt đầu.'; end if;
  select count(*) into v_used_count from public.tickets t join public.booking_items bi on bi.id=t.booking_item_id where bi.booking_id=p_booking_id and t.status='USED';
  if v_used_count>0 then raise exception 'TICKET_ALREADY_USED' using errcode='PT409', hint='Không thể hủy vé đã được sử dụng.'; end if;
  update public.tickets t set status='VOID',voided_at=v_now from public.booking_items bi where bi.id=t.booking_item_id and bi.booking_id=p_booking_id and t.status='ISSUED';
  with released as (update public.showtime_seats set state='AVAILABLE',allocation_booking_id=null,hold_expires_at=null,updated_at=v_now where showtime_id=v_showtime_id and seat_id=any(v_seat_ids) and state='BOOKED' and allocation_booking_id=p_booking_id returning seat_id) select count(*) into v_released_count from released;
  update public.bookings set status='CANCELLED',cancelled_at=v_now,cancellation_reason='USER_CANCELLED',updated_at=v_now where id=p_booking_id;
  return jsonb_build_object('success',true,'booking_id',p_booking_id,'status','CANCELLED','released_seat_count',v_released_count,'cancelled_at',v_now,'idempotent_replayed',false);
end;
$function$;

revoke all on function public.cancel_confirmed_booking_legacy(p_booking_id uuid) from public, anon, authenticated;
grant execute on function public.cancel_confirmed_booking_legacy(p_booking_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.admin_archive_cinema(p_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  if exists(select 1 from public.showtimes sh join public.screening_rooms r on r.id=sh.room_id where r.cinema_id=p_id and sh.status='SCHEDULED' and sh.starts_at>clock_timestamp()) then
    raise exception 'CINEMA_HAS_SHOWTIMES' using errcode='PT409',hint='Cụm rạp còn lịch chiếu tương lai, hãy xử lý lịch trước.';
  end if;
  update public.cinemas set is_active=false,updated_at=clock_timestamp() where id=p_id;
  if not found then raise exception 'ENTITY_NOT_FOUND' using errcode='PT404',hint='Không tìm thấy cụm rạp.'; end if;
  return jsonb_build_object('success',true,'id',p_id,'entity','cinemas');
end $function$;

revoke all on function public.admin_archive_cinema(p_id uuid) from public, anon, authenticated;
grant execute on function public.admin_archive_cinema(p_id uuid) to authenticated;
grant execute on function public.admin_archive_cinema(p_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.admin_archive_entity(p_entity text, p_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_count int; v_now timestamptz:=clock_timestamp();
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  case lower(coalesce(p_entity,''))
    when 'movies' then
      if exists(select 1 from public.showtimes where movie_id=p_id and status='SCHEDULED' and starts_at>v_now) then raise exception 'MOVIE_HAS_SHOWTIMES' using errcode='PT409',hint='Phim còn lịch chiếu tương lai, hãy hủy lịch trước.'; end if;
      update public.movies set publication_status='ARCHIVED',updated_at=v_now where id=p_id;
    when 'rooms' then
      if exists(select 1 from public.showtimes where room_id=p_id and status='SCHEDULED' and starts_at>v_now) then raise exception 'ROOM_HAS_SHOWTIMES' using errcode='PT409',hint='Phòng còn lịch chiếu tương lai, hãy hủy lịch trước.'; end if;
      update public.screening_rooms set is_active=false,updated_at=v_now where id=p_id;
    when 'seats' then
      if exists(select 1 from public.showtime_seats ss join public.showtimes sh on sh.id=ss.showtime_id where ss.seat_id=p_id and sh.starts_at>v_now and ss.state in ('HELD','BOOKED')) then raise exception 'SEAT_HAS_BOOKING' using errcode='PT409',hint='Ghế đang thuộc booking tương lai, không thể vô hiệu hóa.'; end if;
      update public.room_seats set is_active=false,updated_at=v_now where id=p_id;
    when 'showtimes' then
      if exists(select 1 from public.bookings where showtime_id=p_id and status='CONFIRMED') then raise exception 'SHOWTIME_HAS_BOOKINGS' using errcode='PT409',hint='Suất chiếu có booking xác nhận, hãy xử lý booking trước.'; end if;
      update public.showtimes set status='CANCELLED',updated_at=v_now where id=p_id and starts_at>v_now;
    else raise exception 'INVALID_ADMIN_ENTITY' using errcode='PT400',hint='Nhóm dữ liệu không hỗ trợ vô hiệu hóa.';
  end case;
  get diagnostics v_count=row_count;
  if v_count=0 then raise exception 'ENTITY_NOT_FOUND' using errcode='PT404',hint='Không tìm thấy dữ liệu hoặc dữ liệu không còn được phép thay đổi.'; end if;
  return jsonb_build_object('success',true,'id',p_id,'entity',lower(p_entity));
end $function$;

revoke all on function public.admin_archive_entity(p_entity text, p_id uuid) from public, anon, authenticated;
grant execute on function public.admin_archive_entity(p_entity text, p_id uuid) to authenticated;
grant execute on function public.admin_archive_entity(p_entity text, p_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.admin_cancel_booking(p_booking_id uuid, p_reason text DEFAULT 'ADMIN_CANCELLED'::text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_booking record; v_seat_ids uuid[]; v_now timestamptz:=clock_timestamp(); v_released int;
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  select b.* into v_booking from public.bookings b where b.id=p_booking_id;
  if not found then raise exception 'BOOKING_NOT_FOUND' using errcode='PT404',hint='Không tìm thấy booking.'; end if;
  if v_booking.status not in ('PENDING_PAYMENT','CONFIRMED','PAYMENT_REVIEW') then raise exception 'BOOKING_ALREADY_TERMINAL' using errcode='PT409',hint='Booking đã ở trạng thái kết thúc, không thể hủy lại.'; end if;
  select array_agg(bi.seat_id order by bi.seat_id) into v_seat_ids from public.booking_items bi where bi.booking_id=p_booking_id;
  if v_seat_ids is not null then perform 1 from public.showtime_seats ss where ss.showtime_id=v_booking.showtime_id and ss.seat_id=any(v_seat_ids) order by ss.seat_id for update; end if;
  perform 1 from public.bookings where id=p_booking_id for update;
  update public.tickets t set status='VOID',voided_at=v_now from public.booking_items bi where bi.id=t.booking_item_id and bi.booking_id=p_booking_id and t.status='ISSUED';
  with released as (
    update public.showtime_seats set state='AVAILABLE',allocation_booking_id=null,hold_expires_at=null,updated_at=v_now
    where showtime_id=v_booking.showtime_id and allocation_booking_id=p_booking_id and state in ('HELD','BOOKED') returning seat_id
  ) select count(*) into v_released from released;
  update public.bookings set status='CANCELLED',cancelled_at=v_now,cancellation_reason=coalesce(nullif(btrim(p_reason),''),'ADMIN_CANCELLED'),updated_at=v_now where id=p_booking_id;
  return jsonb_build_object('success',true,'booking_id',p_booking_id,'status','CANCELLED','released_seat_count',v_released);
end $function$;

revoke all on function public.admin_cancel_booking(p_booking_id uuid, p_reason text) from public, anon, authenticated;
grant execute on function public.admin_cancel_booking(p_booking_id uuid, p_reason text) to authenticated;
grant execute on function public.admin_cancel_booking(p_booking_id uuid, p_reason text) to service_role;

CREATE OR REPLACE FUNCTION public.admin_check_in_booking(p_booking_id uuid, p_booking_code text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_booking record;
  v_now timestamptz := clock_timestamp();
  v_ticket_count integer;
  v_used_count integer;
begin
  if not public.current_user_is_admin() then
    raise exception 'ADMIN_REQUIRED' using errcode = 'PT403', hint = 'Tài khoản không có quyền soát vé.';
  end if;
  select b.id, b.booking_code, b.status, sh.starts_at, sh.ends_at,
         m.title movie_title, r.name room_name, c.name cinema_name
    into v_booking
  from public.bookings b
  join public.showtimes sh on sh.id = b.showtime_id
  join public.movies m on m.id = sh.movie_id
  join public.screening_rooms r on r.id = sh.room_id
  join public.cinemas c on c.id = r.cinema_id
  where b.id = p_booking_id and b.booking_code = btrim(p_booking_code)
  for update of b;
  if not found then
    raise exception 'TICKET_NOT_FOUND' using errcode = 'PT404', hint = 'Mã vé không tồn tại hoặc không khớp đơn đặt.';
  end if;
  if v_booking.status <> 'CONFIRMED' then
    raise exception 'BOOKING_NOT_ACTIVE' using errcode = 'PT409', hint = 'Đơn vé đã hủy, hết hạn hoặc chưa được xác nhận.';
  end if;
  if v_now < v_booking.starts_at - interval '60 minutes' then
    raise exception 'CHECK_IN_TOO_EARLY' using errcode = 'PT422', hint = 'Chỉ được soát vé từ 60 phút trước giờ chiếu.';
  end if;
  if v_now > v_booking.ends_at + interval '30 minutes' then
    raise exception 'CHECK_IN_CLOSED' using errcode = 'PT422', hint = 'Suất chiếu đã kết thúc, mã vé không còn hiệu lực.';
  end if;
  select count(*), count(*) filter (where t.status = 'USED')
    into v_ticket_count, v_used_count
  from public.tickets t
  join public.booking_items bi on bi.id = t.booking_item_id
  where bi.booking_id = p_booking_id;
  if v_ticket_count = 0 then
    raise exception 'TICKET_NOT_ISSUED' using errcode = 'PT409', hint = 'Đơn đặt chưa được phát hành vé.';
  end if;
  if exists(select 1 from public.tickets t join public.booking_items bi on bi.id=t.booking_item_id where bi.booking_id=p_booking_id and t.status='VOID') then
    raise exception 'TICKET_VOID' using errcode = 'PT409', hint = 'Vé đã bị hủy và không thể sử dụng.';
  end if;
  if v_used_count = v_ticket_count then
    return jsonb_build_object('success', true, 'already_used', true, 'booking_id', v_booking.id,
      'booking_code', v_booking.booking_code, 'movie_title', v_booking.movie_title,
      'cinema_name', v_booking.cinema_name, 'room_name', v_booking.room_name,
      'starts_at', v_booking.starts_at, 'ticket_count', v_ticket_count);
  end if;
  update public.tickets t
  set status = 'USED', checked_in_at = v_now, checked_in_by = auth.uid(), updated_at = v_now
  from public.booking_items bi
  where bi.id = t.booking_item_id and bi.booking_id = p_booking_id and t.status = 'ISSUED';
  return jsonb_build_object('success', true, 'already_used', false, 'booking_id', v_booking.id,
    'booking_code', v_booking.booking_code, 'movie_title', v_booking.movie_title,
    'cinema_name', v_booking.cinema_name, 'room_name', v_booking.room_name,
    'starts_at', v_booking.starts_at, 'ticket_count', v_ticket_count, 'checked_in_at', v_now);
end;
$function$;

revoke all on function public.admin_check_in_booking(p_booking_id uuid, p_booking_code text) from public, anon, authenticated;
grant execute on function public.admin_check_in_booking(p_booking_id uuid, p_booking_code text) to authenticated;
grant execute on function public.admin_check_in_booking(p_booking_id uuid, p_booking_code text) to service_role;

CREATE OR REPLACE FUNCTION public.admin_dashboard_stats()
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  return jsonb_build_object(
    'movies', (select count(*) from public.movies where publication_status<>'ARCHIVED'),
    'published_movies',(select count(*) from public.movies where publication_status='PUBLISHED'),
    'rooms',(select count(*) from public.screening_rooms where is_active),
    'seats',(select count(*) from public.room_seats where is_active),
    'upcoming_showtimes',(select count(*) from public.showtimes where status='SCHEDULED' and starts_at>now()),
    'confirmed_bookings',(select count(*) from public.bookings where status='CONFIRMED'),
    'revenue_vnd',(select coalesce(sum(total_vnd),0) from public.bookings where status='CONFIRMED'),
    'server_time',clock_timestamp());
end $function$;

revoke all on function public.admin_dashboard_stats() from public, anon, authenticated;
grant execute on function public.admin_dashboard_stats() to authenticated;
grant execute on function public.admin_dashboard_stats() to service_role;

CREATE OR REPLACE FUNCTION public.admin_list_entities(p_entity text)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_result jsonb;
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  case lower(coalesce(p_entity,''))
    when 'movies' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.updated_at desc),'[]'::jsonb) into v_result from (
        select m.id,m.title,m.original_title,m.synopsis,m.duration_minutes,m.release_date,m.age_rating,m.language_code,m.country_code,m.poster_path,m.backdrop_path,m.trailer_url,m.publication_status,m.updated_at
        from public.movies m) q;
    when 'cinemas' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.name),'[]'::jsonb) into v_result from (
        select c.id,c.name,c.address_line,c.ward,c.city,c.country_code,c.time_zone,c.is_active from public.cinemas c) q;
    when 'rooms' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.cinema_name,q.name),'[]'::jsonb) into v_result from (
        select r.id,r.cinema_id,r.name,r.screen_type,r.is_active,c.name cinema_name,
          (select count(*) from public.room_seats s where s.room_id=r.id and s.is_active) seat_count
        from public.screening_rooms r join public.cinemas c on c.id=r.cinema_id) q;
    when 'seats' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.cinema_name,q.room_name,q.row_label,q.seat_number),'[]'::jsonb) into v_result from (
        select s.id,s.room_id,s.seat_code,s.row_label,s.seat_number,s.seat_category,s.is_accessible,s.is_active,
          r.cinema_id,r.name room_name,c.name cinema_name
        from public.room_seats s join public.screening_rooms r on r.id=s.room_id join public.cinemas c on c.id=r.cinema_id) q;
    when 'showtimes' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.starts_at desc),'[]'::jsonb) into v_result from (
        select sh.id,sh.movie_id,sh.room_id,sh.starts_at,sh.ends_at,sh.status,sh.sales_open_at,sh.sales_close_at,
          m.title movie_title,r.name room_name,c.name cinema_name,
          (select sp.unit_price_vnd from public.showtime_prices sp where sp.showtime_id=sh.id and sp.seat_category='STANDARD') standard_price,
          (select sp.unit_price_vnd from public.showtime_prices sp where sp.showtime_id=sh.id and sp.seat_category='VIP') vip_price,
          (select count(*) from public.bookings b where b.showtime_id=sh.id and b.status='CONFIRMED') confirmed_bookings
        from public.showtimes sh join public.movies m on m.id=sh.movie_id join public.screening_rooms r on r.id=sh.room_id join public.cinemas c on c.id=r.cinema_id) q;
    when 'bookings' then
      select coalesce(jsonb_agg(to_jsonb(q) order by q.created_at desc),'[]'::jsonb) into v_result from (
        select b.id,b.booking_code,b.user_id,b.showtime_id,b.status,b.total_vnd,b.created_at,b.confirmed_at,b.cancelled_at,b.cancellation_reason,
          coalesce(nullif(p.full_name,''),u.email::text,'Khách hàng') customer_name,u.email::text customer_email,
          m.title movie_title,sh.starts_at,r.name room_name,c.name cinema_name,
          (select string_agg(bi.seat_code_snapshot,', ' order by bi.seat_code_snapshot) from public.booking_items bi where bi.booking_id=b.id) seats,
          (select count(*) from public.booking_items bi where bi.booking_id=b.id) ticket_count
        from public.bookings b join auth.users u on u.id=b.user_id left join public.profiles p on p.user_id=b.user_id
        join public.showtimes sh on sh.id=b.showtime_id join public.movies m on m.id=sh.movie_id
        join public.screening_rooms r on r.id=sh.room_id join public.cinemas c on c.id=r.cinema_id) q;
    else raise exception 'INVALID_ADMIN_ENTITY' using errcode='PT400',hint='Nhóm dữ liệu quản trị không hợp lệ.';
  end case;
  return v_result;
end $function$;

revoke all on function public.admin_list_entities(p_entity text) from public, anon, authenticated;
grant execute on function public.admin_list_entities(p_entity text) to authenticated;
grant execute on function public.admin_list_entities(p_entity text) to service_role;

CREATE OR REPLACE FUNCTION public.admin_save_cinema(p_payload jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_id uuid := nullif(p_payload->>'id','')::uuid;
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  if btrim(coalesce(p_payload->>'name',''))='' or btrim(coalesce(p_payload->>'address_line',''))='' or btrim(coalesce(p_payload->>'city',''))='' then
    raise exception 'INVALID_CINEMA' using errcode='PT422',hint='Tên, địa chỉ và thành phố của cụm rạp là bắt buộc.';
  end if;
  if v_id is null then
    insert into public.cinemas(name,address_line,ward,city,country_code,time_zone,is_active)
    values(btrim(p_payload->>'name'),btrim(p_payload->>'address_line'),nullif(btrim(p_payload->>'ward'),''),btrim(p_payload->>'city'),coalesce(nullif(upper(btrim(p_payload->>'country_code')),''),'VN'),coalesce(nullif(btrim(p_payload->>'time_zone'),''),'Asia/Ho_Chi_Minh'),coalesce((p_payload->>'is_active')::boolean,true)) returning id into v_id;
  else
    update public.cinemas set name=btrim(p_payload->>'name'),address_line=btrim(p_payload->>'address_line'),ward=nullif(btrim(p_payload->>'ward'),''),city=btrim(p_payload->>'city'),country_code=coalesce(nullif(upper(btrim(p_payload->>'country_code')),''),'VN'),time_zone=coalesce(nullif(btrim(p_payload->>'time_zone'),''),'Asia/Ho_Chi_Minh'),is_active=coalesce((p_payload->>'is_active')::boolean,true),updated_at=clock_timestamp() where id=v_id;
    if not found then raise exception 'ENTITY_NOT_FOUND' using errcode='PT404',hint='Không tìm thấy cụm rạp.'; end if;
  end if;
  return jsonb_build_object('success',true,'id',v_id,'entity','cinemas');
end $function$;

revoke all on function public.admin_save_cinema(p_payload jsonb) from public, anon, authenticated;
grant execute on function public.admin_save_cinema(p_payload jsonb) to authenticated;
grant execute on function public.admin_save_cinema(p_payload jsonb) to service_role;

CREATE OR REPLACE FUNCTION public.admin_save_entity(p_entity text, p_payload jsonb)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare v_id uuid; v_now timestamptz:=clock_timestamp(); v_start timestamptz; v_end timestamptz; v_std bigint; v_vip bigint; v_first int; v_last int; v_created int:=1;
begin
  if not public.current_user_is_admin() then raise exception 'ADMIN_REQUIRED' using errcode='PT403',hint='Tài khoản không có quyền quản trị.'; end if;
  if p_payload is null then raise exception 'INVALID_PAYLOAD' using errcode='PT400',hint='Dữ liệu không được để trống.'; end if;
  v_id:=nullif(p_payload->>'id','')::uuid;
  case lower(coalesce(p_entity,''))
    when 'movies' then
      if btrim(coalesce(p_payload->>'title',''))='' then raise exception 'TITLE_REQUIRED' using errcode='PT422',hint='Tên phim không được để trống.'; end if;
      if coalesce((p_payload->>'duration_minutes')::int,0) not between 1 and 600 then raise exception 'INVALID_DURATION' using errcode='PT422',hint='Thời lượng phim phải từ 1 đến 600 phút.'; end if;
      if coalesce(nullif(p_payload->>'publication_status',''),'DRAFT') not in ('DRAFT','PUBLISHED','ARCHIVED') then raise exception 'INVALID_MOVIE_STATUS' using errcode='PT422',hint='Trạng thái phim không hợp lệ.'; end if;
      if v_id is null then
        insert into public.movies(title,original_title,synopsis,duration_minutes,release_date,age_rating,language_code,country_code,poster_path,backdrop_path,trailer_url,publication_status)
        values(btrim(p_payload->>'title'),nullif(btrim(p_payload->>'original_title'),''),nullif(btrim(p_payload->>'synopsis'),''),(p_payload->>'duration_minutes')::int,nullif(p_payload->>'release_date','')::date,nullif(btrim(p_payload->>'age_rating'),''),nullif(upper(btrim(p_payload->>'language_code')),''),nullif(upper(btrim(p_payload->>'country_code')),''),nullif(btrim(p_payload->>'poster_path'),''),nullif(btrim(p_payload->>'backdrop_path'),''),nullif(btrim(p_payload->>'trailer_url'),''),coalesce(nullif(p_payload->>'publication_status',''),'DRAFT')) returning id into v_id;
      else
        update public.movies set title=btrim(p_payload->>'title'),original_title=nullif(btrim(p_payload->>'original_title'),''),synopsis=nullif(btrim(p_payload->>'synopsis'),''),duration_minutes=(p_payload->>'duration_minutes')::int,release_date=nullif(p_payload->>'release_date','')::date,age_rating=nullif(btrim(p_payload->>'age_rating'),''),language_code=nullif(upper(btrim(p_payload->>'language_code')),''),country_code=nullif(upper(btrim(p_payload->>'country_code')),''),poster_path=nullif(btrim(p_payload->>'poster_path'),''),backdrop_path=nullif(btrim(p_payload->>'backdrop_path'),''),trailer_url=nullif(btrim(p_payload->>'trailer_url'),''),publication_status=coalesce(nullif(p_payload->>'publication_status',''),'DRAFT'),updated_at=v_now where id=v_id;
      end if;
    when 'rooms' then
      if btrim(coalesce(p_payload->>'name',''))='' then raise exception 'ROOM_NAME_REQUIRED' using errcode='PT422',hint='Tên phòng không được để trống.'; end if;
      if not exists(select 1 from public.cinemas c where c.id=(p_payload->>'cinema_id')::uuid and c.is_active) then raise exception 'INVALID_CINEMA' using errcode='PT422',hint='Cụm rạp không tồn tại hoặc đã ngừng hoạt động.'; end if;
      if v_id is null then insert into public.screening_rooms(cinema_id,name,screen_type,is_active) values((p_payload->>'cinema_id')::uuid,btrim(p_payload->>'name'),coalesce(nullif(p_payload->>'screen_type',''),'STANDARD'),coalesce((p_payload->>'is_active')::boolean,true)) returning id into v_id;
      else update public.screening_rooms set cinema_id=(p_payload->>'cinema_id')::uuid,name=btrim(p_payload->>'name'),screen_type=coalesce(nullif(p_payload->>'screen_type',''),'STANDARD'),is_active=coalesce((p_payload->>'is_active')::boolean,true),updated_at=v_now where id=v_id; end if;
    when 'seats' then
      v_first:=coalesce((p_payload->>'seat_number')::int,0); v_last:=coalesce(nullif(p_payload->>'seat_number_end','')::int,v_first);
      if btrim(coalesce(p_payload->>'row_label',''))='' or v_first<1 or v_last<v_first or v_last-v_first>=50 then raise exception 'INVALID_SEAT_RANGE' using errcode='PT422',hint='Khoảng số ghế phải tăng dần và tối đa 50 ghế.'; end if;
      if not exists(select 1 from public.screening_rooms r where r.id=(p_payload->>'room_id')::uuid and r.is_active) then raise exception 'INVALID_ROOM' using errcode='PT422',hint='Phòng chiếu không tồn tại hoặc đã ngừng hoạt động.'; end if;
      if v_id is not null and exists(select 1 from public.showtime_seats ss join public.showtimes sh on sh.id=ss.showtime_id where ss.seat_id=v_id and sh.starts_at>v_now and ss.state in ('HELD','BOOKED')) then raise exception 'SEAT_HAS_BOOKING' using errcode='PT409',hint='Ghế đang thuộc booking tương lai, không thể chỉnh sửa.'; end if;
      if v_id is null then
        if exists(select 1 from public.room_seats s where s.room_id=(p_payload->>'room_id')::uuid and upper(s.row_label)=upper(btrim(p_payload->>'row_label')) and s.seat_number between v_first and v_last) then raise exception 'SEAT_ALREADY_EXISTS' using errcode='PT409',hint='Một hoặc nhiều ghế trong khoảng đã tồn tại.'; end if;
        with inserted as (
          insert into public.room_seats(room_id,seat_code,row_label,seat_number,seat_category,is_accessible,is_active)
          select (p_payload->>'room_id')::uuid,upper(btrim(p_payload->>'row_label'))||n,upper(btrim(p_payload->>'row_label')),n,coalesce(nullif(p_payload->>'seat_category',''),'STANDARD'),coalesce((p_payload->>'is_accessible')::boolean,false),coalesce((p_payload->>'is_active')::boolean,true)
          from generate_series(v_first,v_last) n returning id
        ) select count(*),min(id::text)::uuid into v_created,v_id from inserted;
        insert into public.showtime_seats(showtime_id,room_id,seat_id,state)
        select sh.id,sh.room_id,s.id,'AVAILABLE' from public.showtimes sh join public.room_seats s on s.room_id=sh.room_id
        where sh.room_id=(p_payload->>'room_id')::uuid and sh.status='SCHEDULED' and sh.starts_at>v_now and upper(s.row_label)=upper(btrim(p_payload->>'row_label')) and s.seat_number between v_first and v_last
        on conflict(showtime_id,seat_id) do nothing;
      else update public.room_seats set room_id=(p_payload->>'room_id')::uuid,seat_code=upper(btrim(p_payload->>'row_label'))||(p_payload->>'seat_number'),row_label=upper(btrim(p_payload->>'row_label')),seat_number=(p_payload->>'seat_number')::int,seat_category=coalesce(nullif(p_payload->>'seat_category',''),'STANDARD'),is_accessible=coalesce((p_payload->>'is_accessible')::boolean,false),is_active=coalesce((p_payload->>'is_active')::boolean,true),updated_at=v_now where id=v_id; end if;
    when 'showtimes' then
      v_start:=(p_payload->>'starts_at')::timestamptz; v_end:=(p_payload->>'ends_at')::timestamptz; v_std:=(p_payload->>'standard_price')::bigint; v_vip:=coalesce((p_payload->>'vip_price')::bigint,v_std);
      if v_end<=v_start then raise exception 'INVALID_SHOWTIME_RANGE' using errcode='PT422',hint='Giờ kết thúc phải sau giờ bắt đầu.'; end if;
      if v_std<=0 or v_vip<=0 then raise exception 'INVALID_PRICE' using errcode='PT422',hint='Giá vé phải lớn hơn 0.'; end if;
      if not exists(select 1 from public.movies m where m.id=(p_payload->>'movie_id')::uuid and m.publication_status='PUBLISHED') then raise exception 'INVALID_MOVIE' using errcode='PT422',hint='Chỉ được xếp lịch cho phim đang phát hành.'; end if;
      if not exists(select 1 from public.screening_rooms r where r.id=(p_payload->>'room_id')::uuid and r.is_active) then raise exception 'INVALID_ROOM' using errcode='PT422',hint='Phòng chiếu không tồn tại hoặc đã ngừng hoạt động.'; end if;
      if exists(select 1 from public.showtimes sh where sh.room_id=(p_payload->>'room_id')::uuid and sh.status='SCHEDULED' and sh.id is distinct from v_id and tstzrange(sh.starts_at,sh.ends_at,'[)') && tstzrange(v_start,v_end,'[)')) then raise exception 'ROOM_TIME_CONFLICT' using errcode='PT409',hint='Phòng đã có suất chiếu trùng khoảng thời gian này.'; end if;
      if v_id is null then insert into public.showtimes(movie_id,room_id,starts_at,ends_at,status,sales_open_at,sales_close_at) values((p_payload->>'movie_id')::uuid,(p_payload->>'room_id')::uuid,v_start,v_end,coalesce(nullif(p_payload->>'status',''),'SCHEDULED'),nullif(p_payload->>'sales_open_at','')::timestamptz,coalesce(nullif(p_payload->>'sales_close_at','')::timestamptz,v_start)) returning id into v_id;
      else
        if exists(select 1 from public.bookings b where b.showtime_id=v_id and b.status='CONFIRMED') then raise exception 'SHOWTIME_HAS_BOOKINGS' using errcode='PT409',hint='Không thể đổi phim, phòng hoặc giờ của suất đã có booking xác nhận.'; end if;
        update public.showtimes set movie_id=(p_payload->>'movie_id')::uuid,room_id=(p_payload->>'room_id')::uuid,starts_at=v_start,ends_at=v_end,status=coalesce(nullif(p_payload->>'status',''),'SCHEDULED'),sales_open_at=nullif(p_payload->>'sales_open_at','')::timestamptz,sales_close_at=coalesce(nullif(p_payload->>'sales_close_at','')::timestamptz,v_start),updated_at=v_now where id=v_id;
      end if;
      insert into public.showtime_prices(showtime_id,seat_category,unit_price_vnd) values(v_id,'STANDARD',v_std),(v_id,'VIP',v_vip) on conflict(showtime_id,seat_category) do update set unit_price_vnd=excluded.unit_price_vnd;
    else raise exception 'INVALID_ADMIN_ENTITY' using errcode='PT400',hint='Nhóm dữ liệu không hỗ trợ lưu.';
  end case;
  if v_id is null
    or (lower(p_entity)='movies' and not exists(select 1 from public.movies where id=v_id))
    or (lower(p_entity)='rooms' and not exists(select 1 from public.screening_rooms where id=v_id))
    or (lower(p_entity)='seats' and not exists(select 1 from public.room_seats where id=v_id))
    or (lower(p_entity)='showtimes' and not exists(select 1 from public.showtimes where id=v_id))
  then raise exception 'ENTITY_NOT_FOUND' using errcode='PT404',hint='Không tìm thấy dữ liệu cần cập nhật.'; end if;
  return jsonb_build_object('success',true,'id',v_id,'entity',lower(p_entity),'created_count',v_created);
end $function$;

revoke all on function public.admin_save_entity(p_entity text, p_payload jsonb) from public, anon, authenticated;
grant execute on function public.admin_save_entity(p_entity text, p_payload jsonb) to authenticated;
grant execute on function public.admin_save_entity(p_entity text, p_payload jsonb) to service_role;

CREATE OR REPLACE FUNCTION public.cancel_confirmed_booking(p_booking_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user_id uuid := (select auth.uid());
  v_owner_id uuid;
  v_status text;
  v_starts_at timestamptz;
  v_payment public.payments%rowtype;
  v_refund public.payment_refunds%rowtype;
  v_result jsonb;
  v_now timestamptz := clock_timestamp();
  v_refund_reference text;
begin
  if v_user_id is null then
    raise exception 'AUTH_REQUIRED' using errcode = 'PT401',
      hint = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  end if;
  if p_booking_id is null then
    raise exception 'BOOKING_NOT_FOUND' using errcode = 'PT404',
      hint = 'Mã đơn đặt vé không hợp lệ.';
  end if;

  perform pg_advisory_xact_lock(hashtextextended(p_booking_id::text, 0));
  select b.user_id, b.status, sh.starts_at
    into v_owner_id, v_status, v_starts_at
  from public.bookings b
  join public.showtimes sh on sh.id = b.showtime_id
  where b.id = p_booking_id;
  if not found then
    raise exception 'BOOKING_NOT_FOUND' using errcode = 'PT404',
      hint = 'Không tìm thấy đơn đặt vé.';
  end if;
  if v_owner_id <> v_user_id then
    raise exception 'NOT_BOOKING_OWNER' using errcode = 'PT403',
      hint = 'Bạn không có quyền hủy đơn đặt vé này.';
  end if;
  if v_status = 'CONFIRMED' and v_starts_at <= v_now + interval '60 minutes' then
    raise exception 'CANCELLATION_CLOSED' using errcode = 'PT422',
      hint = 'Chỉ có thể hủy vé trước giờ chiếu ít nhất 60 phút.';
  end if;

  v_result := public.cancel_confirmed_booking_legacy(p_booking_id);

  select * into v_payment
  from public.payments
  where booking_id = p_booking_id
    and status = 'SUCCEEDED'
    and provider_transaction_id like 'DEMO-%'
  order by paid_at desc nulls last
  limit 1;
  if not found then
    return v_result || jsonb_build_object(
      'refund_status', 'NOT_APPLICABLE',
      'refund_amount_vnd', 0,
      'refund_replayed', false
    );
  end if;

  select * into v_refund
  from public.payment_refunds
  where payment_id = v_payment.id
  order by requested_at desc
  limit 1;
  if found then
    return v_result || jsonb_build_object(
      'refund_id', v_refund.id,
      'refund_status', v_refund.status,
      'refund_amount_vnd', v_refund.amount_vnd,
      'refund_reference', v_refund.provider_refund_id,
      'payment_provider', v_payment.provider,
      'refund_replayed', true
    );
  end if;

  v_refund_reference := 'DEMO-REFUND-' ||
    upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 12));
  insert into public.payment_refunds (
    payment_id, provider_refund_id, idempotency_key, amount_vnd,
    reason, status, requested_by, requested_at, completed_at
  ) values (
    v_payment.id, v_refund_reference, gen_random_uuid(), v_payment.amount_vnd,
    'USER_CANCELLED', 'SUCCEEDED', v_user_id, v_now, v_now
  ) returning * into v_refund;

  return v_result || jsonb_build_object(
    'refund_id', v_refund.id,
    'refund_status', v_refund.status,
    'refund_amount_vnd', v_refund.amount_vnd,
    'refund_reference', v_refund.provider_refund_id,
    'payment_provider', v_payment.provider,
    'refund_replayed', false
  );
end;
$function$;

revoke all on function public.cancel_confirmed_booking(p_booking_id uuid) from public, anon, authenticated;
grant execute on function public.cancel_confirmed_booking(p_booking_id uuid) to authenticated;
grant execute on function public.cancel_confirmed_booking(p_booking_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.confirm_demo_payment(p_booking_id uuid, p_provider text, p_idempotency_key uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
declare
  v_user_id uuid := (select auth.uid());
  v_booking public.bookings%rowtype;
  v_payment public.payments%rowtype;
  v_attempt integer;
  v_reference text;
  v_result jsonb;
  v_now timestamptz := clock_timestamp();
begin
  if v_user_id is null then
    raise exception 'AUTH_REQUIRED' using errcode = 'PT401',
      hint = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  end if;
  if p_booking_id is null or p_idempotency_key is null then
    raise exception 'INVALID_PAYMENT_REQUEST' using errcode = 'PT400',
      hint = 'Dữ liệu thanh toán không hợp lệ.';
  end if;
  p_provider := upper(trim(coalesce(p_provider, '')));
  if p_provider not in ('VNPAY', 'MOMO', 'ZALOPAY') then
    raise exception 'INVALID_PAYMENT_PROVIDER' using errcode = 'PT400',
      hint = 'Phương thức thanh toán không được hỗ trợ.';
  end if;

  select * into v_payment
  from public.payments
  where idempotency_key = p_idempotency_key;
  if found then
    if v_payment.booking_id <> p_booking_id then
      raise exception 'IDEMPOTENCY_CONFLICT' using errcode = 'PT409',
        hint = 'Mã giao dịch đã được dùng cho đơn khác.';
    end if;
    if v_payment.status <> 'SUCCEEDED' then
      raise exception 'PAYMENT_NOT_SUCCEEDED' using errcode = 'PT409',
        hint = 'Giao dịch trước đó chưa thành công.';
    end if;
    v_result := public.confirm_booking_without_payment(p_booking_id);
    return v_result || jsonb_build_object(
      'payment_id', v_payment.id,
      'payment_provider', v_payment.provider,
      'payment_status', v_payment.status,
      'payment_reference', v_payment.provider_transaction_id,
      'payment_replayed', true
    );
  end if;

  select * into v_booking
  from public.bookings
  where id = p_booking_id
  for update;
  if not found then
    raise exception 'BOOKING_NOT_FOUND' using errcode = 'PT404',
      hint = 'Không tìm thấy đơn đặt vé.';
  end if;
  if v_booking.user_id <> v_user_id then
    raise exception 'NOT_BOOKING_OWNER' using errcode = 'PT403',
      hint = 'Bạn không có quyền thanh toán đơn đặt vé này.';
  end if;
  if v_booking.status <> 'PENDING_PAYMENT' then
    raise exception 'BOOKING_NOT_PENDING' using errcode = 'PT409',
      hint = 'Đơn đặt vé không còn ở trạng thái chờ thanh toán.';
  end if;
  if v_booking.expires_at <= v_now then
    raise exception 'BOOKING_HOLD_EXPIRED' using errcode = 'PT410',
      hint = 'Thời gian giữ ghế đã hết. Vui lòng chọn lại ghế.';
  end if;

  select coalesce(max(attempt_no), 0) + 1 into v_attempt
  from public.payments
  where booking_id = p_booking_id;
  v_reference := 'DEMO-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 16));

  insert into public.payments (
    booking_id, provider, attempt_no, provider_order_id,
    provider_transaction_id, idempotency_key, amount_vnd,
    status, initiated_at, paid_at, reconciled_at, updated_at
  ) values (
    p_booking_id, p_provider, v_attempt,
    'DEMO-ORDER-' || replace(p_booking_id::text, '-', ''),
    v_reference, p_idempotency_key, v_booking.total_vnd,
    'SUCCEEDED', v_now, v_now, v_now, v_now
  ) returning * into v_payment;

  v_result := public.confirm_booking_without_payment(p_booking_id);
  return v_result || jsonb_build_object(
    'payment_id', v_payment.id,
    'payment_provider', v_payment.provider,
    'payment_status', v_payment.status,
    'payment_reference', v_payment.provider_transaction_id,
    'payment_replayed', false
  );
end;
$function$;

revoke all on function public.confirm_demo_payment(p_booking_id uuid, p_provider text, p_idempotency_key uuid) from public, anon, authenticated;
grant execute on function public.confirm_demo_payment(p_booking_id uuid, p_provider text, p_idempotency_key uuid) to authenticated;
grant execute on function public.confirm_demo_payment(p_booking_id uuid, p_provider text, p_idempotency_key uuid) to service_role;

CREATE OR REPLACE FUNCTION public.expire_pending_bookings()
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_candidate_ids UUID[];
  v_seat_keys JSONB;
  v_recheck_keys JSONB;
  v_locked_booking RECORD;
  v_scan_time TIMESTAMPTZ := clock_timestamp();
  v_decision_time TIMESTAMPTZ;
  v_total_expired_bookings INT := 0;
  v_total_released_seats INT := 0;
  v_released_count INT;
BEGIN
  -- 1. Batch cố định, discovery không giữ booking locks
  SELECT array_agg(b.id ORDER BY b.id) INTO v_candidate_ids FROM public.bookings b
  WHERE (b.status = 'PENDING_PAYMENT' AND b.expires_at <= v_scan_time)
     OR (b.status = 'EXPIRED' AND EXISTS (
       SELECT 1 FROM public.showtime_seats ss
       WHERE ss.allocation_booking_id = b.id AND ss.state = 'HELD'));

  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_seat_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';

  -- 2. TOÀN BỘ Tier 1, global composite order kể cả nhiều showtime
  PERFORM 1 FROM public.showtime_seats ss
  JOIN jsonb_to_recordset(v_seat_keys) AS k(showtime_id UUID, seat_id UUID)
    ON k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id
  ORDER BY ss.showtime_id ASC, ss.seat_id ASC FOR UPDATE OF ss;

  -- 3. Closure recheck TRƯỚC mọi booking lock
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_recheck_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';
  IF v_recheck_keys IS DISTINCT FROM v_seat_keys THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- 4. TOÀN BỘ Tier 2 một lần, không lấy thêm inventory sau đây
  PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_ids)
  ORDER BY b.id ASC FOR UPDATE;
  v_decision_time := clock_timestamp();

  -- 5. Loop chỉ mutation resources đã khóa, không FOR UPDATE lần nữa
  FOR v_locked_booking IN
    SELECT b.id, b.showtime_id, b.status, b.expires_at
    FROM public.bookings b WHERE b.id = ANY(v_candidate_ids) ORDER BY b.id ASC
  LOOP
    IF (v_locked_booking.status = 'PENDING_PAYMENT'
        AND v_locked_booking.expires_at <= v_decision_time)
       OR v_locked_booking.status = 'EXPIRED' THEN
      WITH released AS (
        UPDATE public.showtime_seats ss
        SET state = 'AVAILABLE', allocation_booking_id = NULL,
            hold_expires_at = NULL, updated_at = v_decision_time
        WHERE ss.showtime_id = v_locked_booking.showtime_id
          AND ss.allocation_booking_id = v_locked_booking.id AND ss.state = 'HELD'
          AND EXISTS (
            SELECT 1 FROM jsonb_to_recordset(v_seat_keys)
              AS k(showtime_id UUID, seat_id UUID)
            WHERE k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id)
        RETURNING ss.seat_id
      ) SELECT count(*) INTO v_released_count FROM released;
      v_total_released_seats := v_total_released_seats + v_released_count;
      IF v_locked_booking.status = 'PENDING_PAYMENT' THEN
        UPDATE public.bookings SET status = 'EXPIRED', updated_at = v_decision_time
        WHERE id = v_locked_booking.id AND status = 'PENDING_PAYMENT';
        v_total_expired_bookings := v_total_expired_bookings + 1;
      END IF;
    END IF;
  END LOOP;

  RETURN jsonb_build_object('success', true,
    'expired_bookings_count', v_total_expired_bookings,
    'released_seats_count', v_total_released_seats, 'executed_at', v_decision_time);
END;
$function$;

revoke all on function public.expire_pending_bookings() from public, anon, authenticated;
grant execute on function public.expire_pending_bookings() to service_role;

CREATE OR REPLACE FUNCTION public.hold_seats_and_create_booking(p_showtime_id uuid, p_seat_ids uuid[], p_client_request_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_user_id UUID;
  v_showtime RECORD;
  v_seat_count INT;
  v_existing_booking RECORD;
  v_existing_seats UUID[];
  v_new_booking_id UUID;
  v_booking_code TEXT;
  v_expires_at TIMESTAMPTZ;
  v_decision_time TIMESTAMPTZ;
  v_total_vnd BIGINT := 0;
  v_seat RECORD;
  v_seat_array JSONB := '[]'::JSONB;
  v_conflict_seats UUID[];
  v_sorted_seat_ids UUID[];
  v_candidate_booking_ids UUID[];
  v_related_seat_ids UUID[];
  v_all_lock_seat_ids UUID[];
  v_all_sorted_seat_ids UUID[];
  v_recheck_booking_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_expired_booking_ids UUID[];
  v_locked_inventory_count INT;
  v_physical_seat_count INT;
  v_updated_count INT;
BEGIN
  -- 1. Xác thực người dùng từ JWT claims
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  -- 2. Null-Safety Guards cho tham số đầu vào (RC02)
  IF p_showtime_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_SHOWTIME'
      USING ERRCODE = 'PT400', HINT = 'Mã suất chiếu (showtime_id) không được để trống.';
  END IF;

  IF p_client_request_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_IDEMPOTENCY_KEY'
      USING ERRCODE = 'PT400', HINT = 'Khóa yêu cầu (client_request_id) không được để trống.';
  END IF;

  v_seat_count := coalesce(array_length(p_seat_ids, 1), 0);
  -- [OPEN DECISION: MAX SEATS BASELINE = 8]
  IF v_seat_count < 1 OR v_seat_count > 8 THEN
    RAISE EXCEPTION 'INVALID_SEAT_COUNT'
      USING ERRCODE = 'PT400', HINT = 'Số lượng ghế giữ phải từ 1 đến 8 ghế.',
            DETAIL = jsonb_build_object('provided_count', v_seat_count)::text;
  END IF;

  -- Sắp xếp và loại trừ trùng lặp ghế yêu cầu
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_sorted_seat_ids FROM unnest(p_seat_ids) AS s;
  IF array_length(v_sorted_seat_ids, 1) <> v_seat_count THEN
    RAISE EXCEPTION 'DUPLICATE_SEATS_REQUESTED'
      USING ERRCODE = 'PT400', HINT = 'Danh sách ghế gửi lên chứa ghế bị trùng lặp.';
  END IF;

  -- 3. Serialize Idempotency bằng Advisory Lock
  PERFORM pg_advisory_xact_lock(hashtext(v_user_id::text || ':' || p_client_request_id::text));

  -- 4. Kiểm tra Idempotency Replay & Null-Safe Comparison (RC02)
  SELECT b.id, b.booking_code, b.showtime_id, b.status, b.total_vnd, b.expires_at
  INTO v_existing_booking
  FROM public.bookings AS b
  WHERE b.user_id = v_user_id AND b.client_request_id = p_client_request_id;

  IF FOUND THEN
    -- So sánh showtime_id null-safe
    IF (v_existing_booking.showtime_id IS DISTINCT FROM p_showtime_id) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một suất chiếu khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- So sánh tập ghế đã sắp xếp null-safe
    SELECT array_agg(bi.seat_id ORDER BY bi.seat_id ASC)
    INTO v_existing_seats
    FROM public.booking_items bi
    WHERE bi.booking_id = v_existing_booking.id;

    IF (v_existing_seats IS DISTINCT FROM v_sorted_seat_ids) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một tập ghế khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- Kiểm tra trạng thái đơn cũ
    IF v_existing_booking.status = 'PENDING_PAYMENT' AND v_existing_booking.expires_at > clock_timestamp() THEN
      SELECT jsonb_agg(jsonb_build_object(
        'seat_id', bi.seat_id,
        'seat_code', bi.seat_code_snapshot,
        'seat_category', bi.seat_category_snapshot,
        'unit_price_vnd', bi.unit_price_vnd
      ))
      INTO v_seat_array
      FROM public.booking_items bi
      WHERE bi.booking_id = v_existing_booking.id;

      RETURN jsonb_build_object(
        'booking_id', v_existing_booking.id,
        'booking_code', v_existing_booking.booking_code,
        'showtime_id', v_existing_booking.showtime_id,
        'status', v_existing_booking.status,
        'currency', 'VND',
        'subtotal_vnd', v_existing_booking.total_vnd,
        'discount_vnd', 0,
        'total_vnd', v_existing_booking.total_vnd,
        'expires_at', v_existing_booking.expires_at,
        'server_time', clock_timestamp(),
        'hold_duration_seconds', GREATEST(0, EXTRACT(EPOCH FROM (v_existing_booking.expires_at - clock_timestamp()))::int),
        'seats', coalesce(v_seat_array, '[]'::JSONB),
        'idempotent_replayed', true
      );
    ELSIF v_existing_booking.status = 'CONFIRMED' THEN
      RAISE EXCEPTION 'BOOKING_ALREADY_CONFIRMED'
        USING ERRCODE = 'PT409', HINT = 'Đơn đặt vé này đã được thanh toán hoàn tất thành công.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    ELSE
      RAISE EXCEPTION 'REQUEST_EXPIRED'
        USING ERRCODE = 'PT410', HINT = 'Yêu cầu giữ chỗ này đã hết hạn hoặc bị hủy. Vui lòng tạo yêu cầu mới.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    END IF;
  END IF;

  -- 5. Pre-lock Discovery: Xác định toàn bộ Resource Set trước khi khóa Tầng 1 (R2-03)
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_candidate_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND ss.state = 'HELD'
    AND ss.allocation_booking_id IS NOT NULL;

  IF v_candidate_booking_ids IS NOT NULL AND array_length(v_candidate_booking_ids, 1) > 0 THEN
    SELECT array_agg(ss.seat_id)
    INTO v_related_seat_ids
    FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.allocation_booking_id = ANY(v_candidate_booking_ids)
      AND ss.state = 'HELD'
      AND ss.seat_id <> ALL(v_sorted_seat_ids);
  END IF;

  v_all_lock_seat_ids := v_sorted_seat_ids || coalesce(v_related_seat_ids, ARRAY[]::UUID[]);
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_all_sorted_seat_ids FROM unnest(v_all_lock_seat_ids) AS s;

  -- 6. Khóa toàn bộ Tier 1; conflict sẽ được tính tại decision time sau Tier 2.
  SELECT count(*) FILTER (WHERE ss.seat_id = ANY(v_sorted_seat_ids))
  INTO v_locked_inventory_count
  FROM (
    SELECT ss.seat_id, ss.state, ss.hold_expires_at, ss.allocation_booking_id
    FROM public.showtime_seats AS ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.seat_id = ANY(v_all_sorted_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE
  ) AS ss;

  -- Kiểm tra đủ số lượng dòng inventory tồn tại cho ghế yêu cầu (RC04)
  IF v_locked_inventory_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không tồn tại trong kho ghế của suất chiếu này.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'found_inventory_count', v_locked_inventory_count)::text;
  END IF;

  -- 7. Closure recheck TRƯỚC booking locks; candidate không phụ thuộc TTL.
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_recheck_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids) AND ss.state = 'HELD';

  SELECT array_agg(DISTINCT q.seat_id ORDER BY q.seat_id) INTO v_recheck_seat_ids
  FROM (
    SELECT unnest(v_sorted_seat_ids) AS seat_id
    UNION
    SELECT ss.seat_id FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id AND ss.state = 'HELD'
      AND ss.allocation_booking_id = ANY(v_recheck_booking_ids)
  ) q;

  IF v_recheck_booking_ids IS DISTINCT FROM v_candidate_booking_ids
     OR v_recheck_seat_ids IS DISTINCT FROM v_all_sorted_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- Khóa Tier 2 (bookings)
  IF v_candidate_booking_ids IS NOT NULL AND array_length(v_candidate_booking_ids, 1) > 0 THEN
    PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
    ORDER BY b.id ASC FOR UPDATE;
  END IF;

  -- 8. Decision time sau đủ khóa; conflict/expiry được recheck ở đây.
  v_decision_time := clock_timestamp();

  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_conflict_seats
  FROM public.showtime_seats ss
  LEFT JOIN public.bookings b ON b.id = ss.allocation_booking_id
  WHERE ss.showtime_id = p_showtime_id AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND NOT (ss.state = 'AVAILABLE' OR
      (ss.state = 'HELD' AND ss.hold_expires_at <= v_decision_time
       AND b.status IN ('PENDING_PAYMENT', 'EXPIRED')
       AND b.expires_at <= v_decision_time));

  IF coalesce(array_length(v_conflict_seats, 1), 0) > 0 THEN
    RAISE EXCEPTION 'SEATS_UNAVAILABLE'
      USING ERRCODE = 'PT409', HINT = 'Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán.',
            DETAIL = jsonb_build_object('conflict_seat_ids', v_conflict_seats)::text;
  END IF;

  SELECT array_agg(b.id ORDER BY b.id) INTO v_expired_booking_ids
  FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
    AND b.status IN ('PENDING_PAYMENT', 'EXPIRED') AND b.expires_at <= v_decision_time;

  -- 9. Xác minh toàn diện Catalog & Suất chiếu dưới quyền Server
  SELECT s.id, s.room_id, s.status, s.starts_at, s.sales_open_at, s.sales_close_at
  INTO v_showtime
  FROM public.showtimes AS s
  JOIN public.movies AS m ON m.id = s.movie_id
  JOIN public.screening_rooms AS sr ON sr.id = s.room_id
  JOIN public.cinemas AS c ON c.id = sr.cinema_id
  WHERE s.id = p_showtime_id
    AND s.status = 'SCHEDULED'
    AND m.publication_status = 'PUBLISHED'
    AND sr.is_active = true
    AND c.is_active = true;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'SHOWTIME_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Suất chiếu không tồn tại hoặc đã bị hủy/ngừng hoạt động.',
            DETAIL = jsonb_build_object('showtime_id', p_showtime_id)::text;
  END IF;

  -- Kiểm tra cửa sổ bán vé & thời gian bắt đầu
  IF v_showtime.starts_at <= v_decision_time
     OR (v_showtime.sales_open_at IS NOT NULL AND v_showtime.sales_open_at > v_decision_time)
     OR (v_showtime.sales_close_at IS NOT NULL AND v_showtime.sales_close_at <= v_decision_time) THEN
    RAISE EXCEPTION 'SHOWTIME_SALES_CLOSED'
      USING ERRCODE = 'PT422', HINT = 'Suất chiếu không trong thời gian mở bán vé.',
            DETAIL = jsonb_build_object('starts_at', v_showtime.starts_at)::text;
  END IF;

  -- 10. Kiểm tra ghế vật lý hợp lệ (RC04)
  SELECT count(*) INTO v_physical_seat_count
  FROM public.room_seats rs
  WHERE rs.room_id = v_showtime.room_id
    AND rs.id = ANY(v_sorted_seat_ids)
    AND rs.is_active = true;

  IF v_physical_seat_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không thuộc phòng chiếu này hoặc đã bị ngừng hoạt động.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'valid_physical_count', v_physical_seat_count)::text;
  END IF;

  -- 11. Tính giá vé & Kiểm tra cấu hình giá PRICING_NOT_CONFIGURED (RC04)
  FOR v_seat IN
    SELECT rs.id AS seat_id, rs.seat_code, rs.seat_category, sp.unit_price_vnd
    FROM public.room_seats AS rs
    LEFT JOIN public.showtime_prices AS sp 
      ON sp.showtime_id = p_showtime_id AND sp.seat_category = rs.seat_category
    WHERE rs.room_id = v_showtime.room_id
      AND rs.id = ANY(v_sorted_seat_ids)
      AND rs.is_active = true
    ORDER BY rs.id ASC
  LOOP
    IF v_seat.unit_price_vnd IS NULL THEN
      RAISE EXCEPTION 'PRICING_NOT_CONFIGURED'
        USING ERRCODE = 'PT422',
              HINT = 'Hệ thống chưa cấu hình giá vé cho hạng ghế này.',
              DETAIL = jsonb_build_object('seat_id', v_seat.seat_id, 'seat_category', v_seat.seat_category)::text;
    END IF;

    v_total_vnd := v_total_vnd + v_seat.unit_price_vnd;
    v_seat_array := v_seat_array || jsonb_build_object(
      'seat_id', v_seat.seat_id,
      'seat_code', v_seat.seat_code,
      'seat_category', v_seat.seat_category,
      'unit_price_vnd', v_seat.unit_price_vnd
    );
  END LOOP;

  -- 12. Reclaim Lifecycle: Terminalize đơn cũ & Giải phóng các ghế sót lại (R2-03)
  IF v_expired_booking_ids IS NOT NULL AND array_length(v_expired_booking_ids, 1) > 0 THEN
    -- Đổi trạng thái đơn cũ sang EXPIRED
    UPDATE public.bookings
    SET status = 'EXPIRED', updated_at = v_decision_time
    WHERE id = ANY(v_expired_booking_ids) AND status = 'PENDING_PAYMENT';

    -- Giải phóng toàn bộ các ghế khác của các đơn cũ đó về AVAILABLE (Đã được khóa từ Tầng 1)
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_decision_time
    WHERE showtime_id = p_showtime_id
      AND seat_id = ANY(v_all_sorted_seat_ids)
      AND allocation_booking_id = ANY(v_expired_booking_ids)
      AND seat_id <> ALL(v_sorted_seat_ids)
      AND state = 'HELD';
  END IF;

  -- 13. Tạo đơn đặt vé PENDING_PAYMENT (TTL đề xuất: 10 phút)
  v_expires_at := v_decision_time + interval '10 minutes';
  v_new_booking_id := gen_random_uuid();
  v_booking_code := 'CIN-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 16));

  INSERT INTO public.bookings (
    id, booking_code, user_id, showtime_id, status, currency,
    subtotal_vnd, discount_vnd, total_vnd, client_request_id,
    expires_at, created_at, updated_at
  ) VALUES (
    v_new_booking_id, v_booking_code, v_user_id, p_showtime_id, 'PENDING_PAYMENT', 'VND',
    v_total_vnd, 0, v_total_vnd, p_client_request_id,
    v_expires_at, v_decision_time, v_decision_time
  );

  -- 14. Tạo chi tiết đơn đặt vé booking_items
  INSERT INTO public.booking_items (
    id, booking_id, showtime_id, seat_id, seat_code_snapshot,
    seat_category_snapshot, unit_price_vnd, created_at
  )
  SELECT 
    gen_random_uuid(),
    v_new_booking_id,
    p_showtime_id,
    (s->>'seat_id')::UUID,
    s->>'seat_code',
    s->>'seat_category',
    (s->>'unit_price_vnd')::BIGINT,
    v_decision_time
  FROM jsonb_array_elements(v_seat_array) AS s;

  -- 15. Cập nhật trạng thái kho ghế sang HELD & Kiểm tra affected rows (RC04)
  UPDATE public.showtime_seats
  SET state = 'HELD',
      allocation_booking_id = v_new_booking_id,
      hold_expires_at = v_expires_at,
      updated_at = v_decision_time
  WHERE showtime_id = p_showtime_id
    AND seat_id = ANY(v_sorted_seat_ids);

  GET DIAGNOSTICS v_updated_count = ROW_COUNT;
  IF v_updated_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVENTORY_UPDATE_MISMATCH'
      USING ERRCODE = 'PT500',
            HINT = 'Lỗi hệ thống: Số lượng ghế được cập nhật không khớp với yêu cầu.',
            DETAIL = jsonb_build_object('expected', v_seat_count, 'actual', v_updated_count)::text;
  END IF;

  -- 16. Trả về kết quả thành công
  RETURN jsonb_build_object(
    'booking_id', v_new_booking_id,
    'booking_code', v_booking_code,
    'showtime_id', p_showtime_id,
    'status', 'PENDING_PAYMENT',
    'currency', 'VND',
    'subtotal_vnd', v_total_vnd,
    'discount_vnd', 0,
    'total_vnd', v_total_vnd,
    'expires_at', v_expires_at,
    'server_time', v_decision_time,
    'hold_duration_seconds', 600,
    'seats', v_seat_array,
    'idempotent_replayed', false
  );
END;
$function$;

revoke all on function public.hold_seats_and_create_booking(p_showtime_id uuid, p_seat_ids uuid[], p_client_request_id uuid) from public, anon, authenticated;
grant execute on function public.hold_seats_and_create_booking(p_showtime_id uuid, p_seat_ids uuid[], p_client_request_id uuid) to authenticated;
grant execute on function public.hold_seats_and_create_booking(p_showtime_id uuid, p_seat_ids uuid[], p_client_request_id uuid) to service_role;

CREATE OR REPLACE FUNCTION public.release_seat_hold(p_booking_id uuid)
 RETURNS jsonb
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
DECLARE
  v_user_id UUID;
  v_booking RECORD;
  v_released_count INT;
  v_booking_seat_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_showtime_id UUID;
  v_now TIMESTAMPTZ := clock_timestamp();
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_booking_id IS NULL THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Mã đơn hàng không được để trống.';
  END IF;

  -- 1. Discovery không booking lock
  SELECT b.showtime_id INTO v_showtime_id
  FROM public.bookings b WHERE b.id = p_booking_id;
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_booking_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';

  -- 2. Khóa Tầng 1: showtime_seats theo thứ tự seat_id ASC (R2-03)
  IF v_booking_seat_ids IS NOT NULL AND array_length(v_booking_seat_ids, 1) > 0 THEN
    PERFORM 1 FROM public.showtime_seats ss
    WHERE ss.showtime_id = v_showtime_id
      AND ss.seat_id = ANY(v_booking_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE;
  END IF;

  -- Closure trước Tier 2; thay đổi tập thì rollback/restart toàn transaction
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_recheck_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';
  IF v_recheck_seat_ids IS DISTINCT FROM v_booking_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- 3. Khóa Tầng 2: bookings row theo id ASC (R2-03)
  SELECT b.id, b.user_id, b.status, b.showtime_id
  INTO v_booking
  FROM public.bookings b
  WHERE b.id = p_booking_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Không tìm thấy thông tin đơn đặt vé.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.user_id <> v_user_id THEN
    RAISE EXCEPTION 'NOT_BOOKING_OWNER'
      USING ERRCODE = 'PT403', HINT = 'Bạn không có quyền thao tác trên đơn hàng này.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.status <> 'PENDING_PAYMENT' THEN
    RAISE EXCEPTION 'BOOKING_ALREADY_TERMINAL'
      USING ERRCODE = 'PT409', HINT = 'Đơn hàng không ở trạng thái chờ thanh toán, không thể hủy.',
            DETAIL = jsonb_build_object('status', v_booking.status)::text;
  END IF;

  v_now := clock_timestamp();

  -- 4. UPDATE chỉ resource set đã khóa, đúng allocation_booking_id
  WITH updated AS (
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_now
    WHERE showtime_id = v_booking.showtime_id
      AND seat_id = ANY(v_booking_seat_ids)
      AND allocation_booking_id = p_booking_id
      AND state = 'HELD'
    RETURNING seat_id
  )
  SELECT count(*) INTO v_released_count FROM updated;

  -- 5. Cập nhật trạng thái đơn sang CANCELLED
  UPDATE public.bookings
  SET status = 'CANCELLED',
      cancelled_at = v_now,
      cancellation_reason = 'USER_RELEASED',
      updated_at = v_now
  WHERE id = p_booking_id;

  RETURN jsonb_build_object(
    'success', true,
    'booking_id', p_booking_id,
    'released_seat_count', v_released_count,
    'message', 'Đã giải phóng ghế giữ thành công.'
  );
END;
$function$;

revoke all on function public.release_seat_hold(p_booking_id uuid) from public, anon, authenticated;
grant execute on function public.release_seat_hold(p_booking_id uuid) to authenticated;
grant execute on function public.release_seat_hold(p_booking_id uuid) to service_role;

commit;
