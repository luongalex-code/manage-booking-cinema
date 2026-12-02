-- Run on an isolated database with the CineApp baseline and SePay migration.
-- Generates test fixtures inside a transaction and rolls everything back.
begin;

do $$
declare
    v_user uuid := gen_random_uuid();
    v_other uuid := gen_random_uuid();
    v_cinema uuid;
    v_room uuid;
    v_movie uuid;
    v_showtime uuid;
    v_first_seat uuid;
    v_second_seat uuid;
    v_booking uuid;
    v_cancelled uuid;
    v_rebooked uuid;
    v_code text;
    v_cancelled_code text;
    v_rebooked_code text;
    v_account text;
    v_tx text := txid_current()::text;
    v_status jsonb;
begin
    if has_function_privilege('authenticated', 'public.apply_sepay_transfer(text,text,text,bigint,text,timestamptz,text)', 'EXECUTE')
        or has_function_privilege('anon', 'public.get_sepay_payment(uuid)', 'EXECUTE')
        or has_function_privilege('authenticated', 'public.confirm_demo_payment(uuid,text,uuid)', 'EXECUTE')
        or has_function_privilege('authenticated', 'public.confirm_booking_without_payment(uuid)', 'EXECUTE')
        or not has_function_privilege('service_role', 'public.apply_sepay_transfer(text,text,text,bigint,text,timestamptz,text)', 'EXECUTE') then
        raise exception 'Unexpected payment RPC privileges';
    end if;

    insert into auth.users (id, email) values
        (v_user, v_user || '@example.invalid'), (v_other, v_other || '@example.invalid');
    insert into public.cinemas (name, address_line, city) values ('SePay QA', 'Test', 'Test') returning id into v_cinema;
    insert into public.screening_rooms (cinema_id, name) values (v_cinema, 'QA') returning id into v_room;
    insert into public.room_seats (room_id, seat_code, row_label, seat_number)
    values (v_room, 'A1', 'A', 1) returning id into v_first_seat;
    insert into public.room_seats (room_id, seat_code, row_label, seat_number)
    values (v_room, 'A2', 'A', 2) returning id into v_second_seat;
    insert into public.movies (title, duration_minutes, release_date, publication_status)
    values ('SePay QA', 90, current_date - 1, 'PUBLISHED') returning id into v_movie;
    insert into public.showtimes (movie_id, room_id, starts_at, ends_at)
    values (v_movie, v_room, now() + interval '3 hours', now() + interval '5 hours') returning id into v_showtime;
    insert into public.showtime_prices (showtime_id, seat_category, unit_price_vnd) values (v_showtime, 'STANDARD', 90000);
    select account_number into strict v_account from private.sepay_receiver where singleton;
    perform set_config('request.jwt.claim.sub', v_user::text, true);

    v_status := public.hold_seats_and_create_booking(v_showtime, array[v_first_seat], gen_random_uuid());
    v_booking := (v_status->>'booking_id')::uuid;
    if (v_status->>'hold_duration_seconds')::int is distinct from 300
        or not exists (
            select 1 from public.bookings b join public.showtime_seats s on s.allocation_booking_id = b.id
            where b.id = v_booking and b.expires_at - b.created_at = interval '5 minutes'
                and s.hold_expires_at = b.expires_at
        ) then
        raise exception 'Booking and seats must share the same five-minute expiry';
    end if;
    v_status := public.get_sepay_payment(v_booking);
    v_code := v_status->>'payment_code';
    if v_status->>'status' <> 'PENDING' or v_code !~ '^DKT[0-9A-F]{20}$'
        or public.get_sepay_payment(v_booking)->>'payment_code' is distinct from v_code then
        raise exception 'Pending state and repeat request must return the same code';
    end if;
    perform set_config('request.jwt.claim.sub', v_other::text, true);
    begin
        perform public.get_sepay_payment(v_booking);
        raise exception 'Another user could access a private booking';
    exception when sqlstate 'PT404' then null;
    end;
    perform set_config('request.jwt.claim.sub', v_user::text, true);

    perform public.apply_sepay_transfer(v_tx || '01', '000000000000', 'VietinBank', 90000, v_code, clock_timestamp(), 'QA-01');
    perform public.apply_sepay_transfer(v_tx || '02', v_account, 'VietinBank', 89000, v_code, clock_timestamp(), 'QA-02');
    if exists (select 1 from public.tickets t join public.booking_items i on i.id = t.booking_item_id where i.booking_id = v_booking)
        or public.get_sepay_payment(v_booking)->>'review_required' <> 'true'
        or not exists (select 1 from public.payment_webhook_events where provider_event_id = v_tx || '01' and error_message = 'WRONG_RECEIVER') then
        raise exception 'Wrong receiver or amount was not handled safely';
    end if;

    perform public.apply_sepay_transfer(v_tx || '03', v_account, 'VietinBank', 90000, v_code, clock_timestamp(), 'QA-03');
    perform public.apply_sepay_transfer(v_tx || '03', v_account, 'VietinBank', 90000, v_code, clock_timestamp(), 'QA-03');
    perform public.apply_sepay_transfer(v_tx || '04', v_account, 'VietinBank', 90000, v_code, clock_timestamp(), 'QA-04');
    v_status := public.get_sepay_payment(v_booking);
    if v_status->>'status' <> 'PAID' or jsonb_array_length(v_status->'ticket_ids') <> 1
        or (select count(*) from public.payment_webhook_events where provider = 'SEPAY' and provider_event_id = v_tx || '03') <> 1
        or not exists (select 1 from public.payment_webhook_events where provider_event_id = v_tx || '04' and error_message = 'EXTRA_TRANSFER')
        or not exists (select 1 from public.showtime_seats where showtime_id = v_showtime and seat_id = v_first_seat
            and state = 'BOOKED' and allocation_booking_id = v_booking) then
        raise exception 'Successful transfer was not finalized exactly once';
    end if;
    begin
        update public.bookings set status = 'CANCELLED' where id = v_booking;
        raise exception 'A paid SePay booking was cancelled without reconciliation';
    exception when sqlstate 'PT409' then null;
    end;

    v_cancelled := (public.hold_seats_and_create_booking(v_showtime, array[v_second_seat], gen_random_uuid())->>'booking_id')::uuid;
    v_cancelled_code := public.get_sepay_payment(v_cancelled)->>'payment_code';
    perform public.release_seat_hold(v_cancelled);
    v_rebooked := (public.hold_seats_and_create_booking(v_showtime, array[v_second_seat], gen_random_uuid())->>'booking_id')::uuid;
    v_rebooked_code := public.get_sepay_payment(v_rebooked)->>'payment_code';
    perform public.apply_sepay_transfer(v_tx || '05', v_account, 'VietinBank', 90000, v_cancelled_code, clock_timestamp(), 'QA-05');
    if public.get_sepay_payment(v_cancelled)->>'status' <> 'CANCELLED'
        or not exists (select 1 from public.showtime_seats where showtime_id = v_showtime and seat_id = v_second_seat
            and state = 'HELD' and allocation_booking_id = v_rebooked) then
        raise exception 'Late transfer modified a newer seat hold';
    end if;

    update public.bookings set created_at = now() - interval '20 minutes', expires_at = now() - interval '1 minute'
    where id = v_rebooked;
    update public.showtime_seats set hold_expires_at = now() - interval '1 minute'
    where showtime_id = v_showtime and seat_id = v_second_seat;
    perform public.apply_sepay_transfer(v_tx || '06', v_account, 'VietinBank', 90000, v_rebooked_code, clock_timestamp(), 'QA-06');
    if public.get_sepay_payment(v_rebooked)->>'status' <> 'EXPIRED'
        or (select count(*) from public.payment_webhook_events where provider = 'SEPAY' and provider_event_id in (v_tx || '05', v_tx || '06')
            and error_message = 'LATE_OR_CLOSED_TRANSFER') <> 2
        or exists (select 1 from public.tickets t join public.booking_items i on i.id = t.booking_item_id
            where i.booking_id in (v_cancelled, v_rebooked)) then
        raise exception 'Closed or expired transfers were not isolated for reconciliation';
    end if;
    perform public.release_seat_hold(v_rebooked);
    if not exists (select 1 from public.bookings where id = v_rebooked and status = 'EXPIRED' and cancelled_at is null)
        or not exists (select 1 from public.showtime_seats where showtime_id = v_showtime
            and seat_id = v_second_seat and state = 'AVAILABLE' and allocation_booking_id is null) then
        raise exception 'Releasing an expired hold must preserve EXPIRED and free its seats';
    end if;
end;
$$;

rollback;
