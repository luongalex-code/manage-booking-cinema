begin;

-- Keep the deployed locking and booking logic. Change only the timeout and the
-- final state when the existing release RPC is called after the deadline.
do $$
declare
    hold_sql text := pg_get_functiondef('public.hold_seats_and_create_booking(uuid,uuid[],uuid)'::regprocedure);
    release_sql text := pg_get_functiondef('public.release_seat_hold(uuid)'::regprocedure);
    old_release constant text := $old$SET status = 'CANCELLED',[[:space:]]+cancelled_at = v_now,[[:space:]]+cancellation_reason = 'USER_RELEASED',$old$;
begin
    if strpos(hold_sql, 'v_expires_at := v_decision_time + interval ''10 minutes'';') = 0
        or strpos(hold_sql, '''hold_duration_seconds'', 600,') = 0
        or release_sql !~ old_release then
        raise exception 'Unexpected booking RPC version. Apply the CineApp RPC baseline before this migration.';
    end if;

    hold_sql := replace(hold_sql, 'v_expires_at := v_decision_time + interval ''10 minutes'';',
        'v_expires_at := v_decision_time + interval ''5 minutes'';');
    hold_sql := replace(hold_sql, '''hold_duration_seconds'', 600,', '''hold_duration_seconds'', 300,');
    execute hold_sql;

    release_sql := regexp_replace(release_sql, old_release, $new$SET status = case when expires_at <= v_now then 'EXPIRED' else 'CANCELLED' end,
      cancelled_at = case when expires_at > v_now then v_now else cancelled_at end,
      cancellation_reason = case when expires_at > v_now then 'USER_RELEASED' else cancellation_reason end,$new$);
    execute release_sql;
end;
$$;

commit;
