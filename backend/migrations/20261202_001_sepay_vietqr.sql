begin;

alter table public.payments drop constraint payments_provider_check;
alter table public.payments add constraint payments_provider_check
    check (provider in ('VNPAY', 'MOMO', 'ZALOPAY', 'STRIPE', 'SEPAY'));
alter table public.payment_webhook_events drop constraint payment_webhook_events_provider_check;
alter table public.payment_webhook_events add constraint payment_webhook_events_provider_check
    check (provider in ('VNPAY', 'MOMO', 'ZALOPAY', 'STRIPE', 'SEPAY'));
create unique index payments_one_sepay_per_booking on public.payments (booking_id)
    where provider = 'SEPAY';

create table private.sepay_receiver (
    singleton boolean primary key default true check (singleton),
    account_number text not null check (account_number ~ '^[0-9]+$'),
    bank_name text not null,
    holder_name text not null
);
revoke all on private.sepay_receiver from public, anon, authenticated;
insert into private.sepay_receiver (account_number, bank_name, holder_name)
values ('105884779343', 'VietinBank', 'CINEMA DKT');

-- New clients can request payment instructions or poll their own booking.
-- They cannot mark a payment as received or issue a ticket.
create function public.get_sepay_payment(p_booking_id uuid)
returns jsonb language plpgsql security definer set search_path to ''
as $$
declare
    v_user uuid := auth.uid();
    v_booking public.bookings%rowtype;
    v_payment public.payments%rowtype;
    v_receiver private.sepay_receiver%rowtype;
    v_state text;
    v_tickets jsonb := '[]'::jsonb;
begin
    if v_user is null then
        raise exception 'AUTH_REQUIRED' using errcode = 'PT401';
    end if;
    select * into v_booking from public.bookings
    where id = p_booking_id and user_id = v_user for update;
    if not found then
        raise exception 'BOOKING_NOT_FOUND' using errcode = 'PT404';
    end if;

    select * into strict v_receiver from private.sepay_receiver where singleton;
    select * into v_payment from public.payments
    where booking_id = p_booking_id and provider = 'SEPAY';

    if v_booking.status = 'CONFIRMED' and v_payment.status = 'SUCCEEDED' then
        v_state := 'PAID';
        select coalesce(jsonb_agg(t.id order by t.id), '[]'::jsonb) into v_tickets
        from public.tickets t join public.booking_items i on i.id = t.booking_item_id
        where i.booking_id = p_booking_id and t.status in ('ISSUED', 'USED');
    elsif v_booking.status = 'CANCELLED' then
        v_state := 'CANCELLED';
    elsif v_booking.status = 'EXPIRED' or
            (v_booking.status = 'PENDING_PAYMENT' and v_booking.expires_at <= clock_timestamp()) then
        v_state := 'EXPIRED';
        update public.payments set status = 'EXPIRED'
        where id = v_payment.id and status = 'PENDING';
    elsif v_booking.status = 'PENDING_PAYMENT' and v_booking.total_vnd > 0
        and exists (
            select 1 from public.showtimes where id = v_booking.showtime_id
            and status = 'SCHEDULED' and starts_at > clock_timestamp()
        ) and exists (select 1 from public.booking_items where booking_id = p_booking_id)
        and not exists (
            select 1 from public.booking_items i where i.booking_id = p_booking_id and not exists (
                select 1 from public.showtime_seats s where s.showtime_id = i.showtime_id and s.seat_id = i.seat_id
                    and s.allocation_booking_id = p_booking_id and s.state = 'HELD' and s.hold_expires_at > clock_timestamp()
            )
        ) then
        if v_payment.id is null then
            insert into public.payments (
                booking_id, provider, attempt_no, provider_order_id, idempotency_key,
                amount_vnd, status, expires_at
            ) values (
                p_booking_id, 'SEPAY',
                (select coalesce(max(attempt_no), 0) + 1 from public.payments where booking_id = p_booking_id),
                'DKT' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 20)),
                gen_random_uuid(), v_booking.total_vnd, 'PENDING', v_booking.expires_at
            ) returning * into v_payment;
        end if;
        v_state := 'PENDING';
    else
        v_state := 'UNAVAILABLE';
    end if;

    return jsonb_build_object(
        'success', v_state = 'PAID', 'status', v_state, 'booking_id', v_booking.id,
        'booking_code', v_booking.booking_code, 'total_vnd', v_booking.total_vnd,
        'payment_provider', 'SEPAY', 'payment_code', v_payment.provider_order_id,
        'payment_reference', v_payment.provider_transaction_id, 'ticket_ids', v_tickets,
        'bank_name', v_receiver.bank_name, 'account_number', v_receiver.account_number,
        'holder_name', v_receiver.holder_name, 'review_required', v_payment.failure_code is not null
    );
end;
$$;

create function public.apply_sepay_transfer(
    p_event_id text, p_account_number text, p_gateway text, p_amount bigint,
    p_code text, p_paid_at timestamptz, p_reference text
)
returns void language plpgsql security definer set search_path to ''
as $$
declare
    v_event uuid;
    v_payment public.payments%rowtype;
    v_booking public.bookings%rowtype;
    v_receiver private.sepay_receiver%rowtype;
    v_showtime uuid;
    v_seats uuid[];
    v_now timestamptz;
    v_reason text;
begin
    select * into strict v_receiver from private.sepay_receiver where singleton;
    insert into public.payment_webhook_events (
        provider, provider_event_id, event_type, signature_verified, sanitized_payload
    ) values (
        'SEPAY', p_event_id, 'TRANSFER_IN', true,
        jsonb_build_object('code', p_code, 'amount_vnd', p_amount, 'paid_at', p_paid_at,
            'bank_reference', p_reference, 'account_matches', p_account_number = v_receiver.account_number)
    ) on conflict (provider, provider_event_id) do nothing returning id into v_event;
    if v_event is null then return; end if;

    select * into v_payment from public.payments
    where provider = 'SEPAY' and provider_order_id = p_code;
    if p_account_number is distinct from v_receiver.account_number
        or coalesce(regexp_replace(upper(p_gateway), '[^A-Z0-9]', '', 'g'), '') not in ('VIETINBANK', 'ICB') then
        v_reason := 'WRONG_RECEIVER';
        v_payment.id := null;
    elsif v_payment.id is null then
        v_reason := 'UNKNOWN_PAYMENT_CODE';
    else
        -- Match the existing release/expiry lock order: seats first, then booking.
        select showtime_id into v_showtime from public.bookings where id = v_payment.booking_id;
        select array_agg(seat_id order by seat_id) into v_seats
        from public.booking_items where booking_id = v_payment.booking_id;
        perform 1 from public.showtime_seats
        where showtime_id = v_showtime and seat_id = any(v_seats)
        order by seat_id for update;
        select * into strict v_booking from public.bookings where id = v_payment.booking_id for update;
        select * into strict v_payment from public.payments where id = v_payment.id for update;
        v_now := clock_timestamp();

        if v_payment.status = 'SUCCEEDED' then
            v_reason := 'EXTRA_TRANSFER';
        elsif v_payment.status <> 'PENDING' or v_booking.status <> 'PENDING_PAYMENT' or v_booking.expires_at <= v_now then
            v_reason := 'LATE_OR_CLOSED_TRANSFER';
        elsif p_amount is distinct from v_payment.amount_vnd or p_amount is distinct from v_booking.total_vnd then
            v_reason := 'AMOUNT_MISMATCH';
        elsif p_paid_at is null or p_paid_at < date_trunc('second', v_payment.initiated_at)
            or p_paid_at >= v_booking.expires_at or p_paid_at > v_now + interval '1 minute' then
            v_reason := 'INVALID_TRANSFER_TIME';
        elsif v_seats is null or not exists (
            select 1 from public.showtimes where id = v_showtime and status = 'SCHEDULED' and starts_at > v_now
        ) or cardinality(v_seats) <> (
            select count(*) from public.showtime_seats where showtime_id = v_showtime
            and seat_id = any(v_seats) and state = 'HELD' and allocation_booking_id = v_booking.id
            and hold_expires_at > v_now
        ) then
            v_reason := 'SEATS_NO_LONGER_HELD';
        else
            update public.payments set status = 'SUCCEEDED', provider_transaction_id = p_event_id,
                paid_at = p_paid_at, reconciled_at = v_now, updated_at = v_now, failure_code = null
            where id = v_payment.id;
            update public.showtime_seats set state = 'BOOKED', hold_expires_at = null, updated_at = v_now
            where showtime_id = v_showtime and seat_id = any(v_seats) and allocation_booking_id = v_booking.id;
            update public.bookings set status = 'CONFIRMED', confirmed_at = v_now, updated_at = v_now
            where id = v_booking.id;
            insert into public.tickets (booking_item_id, status, issued_at)
            select id, 'ISSUED', v_now from public.booking_items where booking_id = v_booking.id;
        end if;

        if v_reason is not null and v_payment.status <> 'SUCCEEDED' then
            update public.payments set failure_code = v_reason, updated_at = v_now where id = v_payment.id;
        end if;
    end if;

    update public.payment_webhook_events set payment_id = v_payment.id,
        processing_status = case when v_reason is null then 'PROCESSED' else 'IGNORED' end,
        error_message = v_reason, processed_at = clock_timestamp()
    where id = v_event;
end;
$$;

-- Existing cancel endpoints can still release holds and cancel historical demo bookings.
-- Paid bank transfers need operator reconciliation before reversing a booking.
create function private.update_sepay_booking_status()
returns trigger language plpgsql security definer set search_path to ''
as $$
begin
    if old.status = 'CONFIRMED' and new.status <> old.status and exists (
        select 1 from public.payments where booking_id = old.id and provider = 'SEPAY' and status = 'SUCCEEDED'
    ) then
        raise exception 'SEPAY_MANUAL_REFUND_REQUIRED' using errcode = 'PT409',
            hint = 'Đơn đã thanh toán qua SePay. Vui lòng liên hệ rạp để đối soát và xử lý hoàn tiền.';
    end if;
    if new.status is distinct from old.status and new.status in ('CANCELLED', 'EXPIRED') then
        update public.payments set status = new.status
        where booking_id = old.id and provider = 'SEPAY' and status = 'PENDING';
    end if;
    return new;
end;
$$;
create trigger update_sepay_booking_status before update of status on public.bookings
for each row execute function private.update_sepay_booking_status();

revoke execute on function public.get_sepay_payment(uuid) from public, anon, authenticated;
grant execute on function public.get_sepay_payment(uuid) to authenticated;
revoke execute on function public.apply_sepay_transfer(text,text,text,bigint,text,timestamptz,text)
    from public, anon, authenticated;
grant execute on function public.apply_sepay_transfer(text,text,text,bigint,text,timestamptz,text)
    to service_role;
revoke execute on function private.update_sepay_booking_status() from public, anon, authenticated;
revoke execute on function public.confirm_demo_payment(uuid,text,uuid),
    public.confirm_booking_without_payment(uuid) from public, anon, authenticated, service_role;

commit;
