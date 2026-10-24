-- T06B verification procedure, Revision 2 — RUNTIME_NOT_TESTED
-- This file has NOT been executed. It does not certify migration syntax/runtime.
-- psql only; ON_ERROR_STOP makes unexpected results fatal. No automatic fixtures.
-- PART A is executable, rollback-only, single-session checks.
-- PART B is a MANUAL multi-session protocol; each commented SQL recipe is copied
-- into the indicated psql connection after loading PART A with run_checks=false.
-- No concurrency result is inferred from the single-session checks.
--
-- PREREQUISITES (separately authorized isolated disposable dev/test DB only):
-- Forward migration installed, schema/ACL/owner inventory approved, no live users,
-- no cron/payment workers/other writers, READ COMMITTED. Login must SET ROLE to
-- authenticated/anon/service_role and inspect tables as admin. Never use production.
-- Fixtures must already exist from a separately approved setup; this file creates
-- no users, catalog, bookings or seed fixtures. Tables use STANDARD/VIP and
-- AVAILABLE/HELD/BOOKED/BLOCKED only. Use these distinct, recorded fixture IDs:
-- user_a, user_b: existing auth users; showtime: eligible active catalog, open
-- sales, correct active seats and prices, starts_at > now()+30min.
-- free1/free2: AVAILABLE inventory in that showtime, no allocation.
-- booking_a: user_a PENDING_PAYMENT holding exactly held1/held2, both expiries
-- > now()+15min (obtain this via approved fixture preparation, not this script).
-- expired_booking: user_a PENDING_PAYMENT or EXPIRED, expired1/expired2 HELD
-- and both seat/booking expiries in past. Retain created_at < expires_at; do not
-- violate the schema CHECK by backdating only expires_at before created_at.
-- terminal_booking: user_a CANCELLED, no remaining allocation, same showtime.
-- key_new/key_fail: fresh UUIDs unused by either user, recorded in manifest.
-- Restore isolated DB snapshot after committed multi-session cases, before reuse.
--
-- FUTURE execution command (fill each value from approved fixture manifest):
-- psql "$DEV_TEST_DSN" -X -v ON_ERROR_STOP=1 -v approved_dev_test=true \
--   -v run_checks=true -v user_a=UUID -v user_b=UUID -v showtime=UUID \
--   -v free1=UUID -v free2=UUID -v held1=UUID -v held2=UUID -v booking_a=UUID \
--   -v expired1=UUID -v expired2=UUID -v expired_booking=UUID \
--   -v terminal_booking=UUID -v key_new=UUID -v key_fail=UUID \
--   -f backend/verification/verify_t06_scenarios.sql
-- Save command/manifest, exit code, SQLSTATE/detail and actual query results.
-- A zero exit code covers ONLY executed PART A assertions, not PART B or HTTP.
\set ON_ERROR_STOP on
\set VERBOSITY verbose
\if :{?approved_dev_test}
\else
  \echo 'STOP: separately approved disposable dev/test environment required.'
  \quit 3
\endif
\if :approved_dev_test
\else
  \quit 3
\endif
-- Missing fixture variables cause a psql/SQL error before any business mutation.
SELECT set_config('t06.user_a', :'user_a'::uuid::text, false),
       set_config('t06.user_b', :'user_b'::uuid::text, false),
       set_config('t06.showtime', :'showtime'::uuid::text, false),
       set_config('t06.free1', :'free1'::uuid::text, false),
       set_config('t06.free2', :'free2'::uuid::text, false),
       set_config('t06.held1', :'held1'::uuid::text, false),
       set_config('t06.held2', :'held2'::uuid::text, false),
       set_config('t06.booking_a', :'booking_a'::uuid::text, false),
       set_config('t06.expired1', :'expired1'::uuid::text, false),
       set_config('t06.expired2', :'expired2'::uuid::text, false),
       set_config('t06.expired_booking', :'expired_booking'::uuid::text, false),
       set_config('t06.terminal_booking', :'terminal_booking'::uuid::text, false),
       set_config('t06.key_new', :'key_new'::uuid::text, false),
       set_config('t06.key_fail', :'key_fail'::uuid::text, false);

-- Session-local helpers only. SECURITY INVOKER preserves the effective test role.
CREATE FUNCTION pg_temp.id(k text) RETURNS uuid LANGUAGE sql AS
$$ SELECT current_setting('t06.' || k)::uuid $$;
CREATE FUNCTION pg_temp.check_true(ok boolean, label text) RETURNS void
LANGUAGE plpgsql AS $$ BEGIN
  IF ok IS DISTINCT FROM true THEN RAISE EXCEPTION 'ASSERTION: %', label; END IF;
END $$;
CREATE FUNCTION pg_temp.as_user(k text) RETURNS void LANGUAGE plpgsql AS $$ BEGIN
  PERFORM set_config('request.jwt.claim.sub', pg_temp.id(k)::text, true);
  PERFORM set_config('request.jwt.claims',
    jsonb_build_object('sub',pg_temp.id(k),'role','authenticated')::text,true);
END $$;
CREATE FUNCTION pg_temp.hold(seats uuid[], k text) RETURNS jsonb LANGUAGE sql AS
$$ SELECT public.hold_seats_and_create_booking(pg_temp.id('showtime'),seats,pg_temp.id(k)) $$;
-- This catches ONLY expected failing calls in exception subtransactions.
-- It is NOT the closure retry mechanism; retries below require ROLLBACK/BEGIN.
CREATE FUNCTION pg_temp.expect_error(stmt text, code text, msg text, metadata jsonb DEFAULT NULL)
RETURNS void LANGUAGE plpgsql AS $$
DECLARE got_code text; got_msg text; got_detail text;
BEGIN
  BEGIN
    EXECUTE stmt;
  EXCEPTION WHEN OTHERS THEN
    GET STACKED DIAGNOSTICS got_code = RETURNED_SQLSTATE,
      got_msg = MESSAGE_TEXT, got_detail = PG_EXCEPTION_DETAIL;
    PERFORM pg_temp.check_true(got_code = code AND (msg IS NULL OR got_msg = msg),
      format('expected %s/%s, got %s/%s',code,msg,got_code,got_msg));
    IF metadata IS NOT NULL THEN
      PERFORM pg_temp.check_true(got_detail::jsonb @> metadata,'error metadata');
    END IF;
    RETURN;
  END;
  RAISE EXCEPTION 'ASSERTION: expected error %, call succeeded: %',code,stmt;
END $$;
-- Grant access only to this connection's temporary helper schema, not public RPCs.
SELECT format('GRANT USAGE ON SCHEMA %I TO authenticated, anon, service_role',nspname)
FROM pg_namespace WHERE oid=pg_my_temp_schema() \gexec

-- Fail before mutations if fixture/role assumptions are not met.
DO $$
DECLARE k text; bid uuid; seats uuid[];
BEGIN
  PERFORM pg_temp.check_true(current_setting('transaction_isolation')='read committed','isolation');
  PERFORM pg_temp.check_true(pg_temp.id('user_a')<>pg_temp.id('user_b'),'distinct users');
  PERFORM pg_temp.check_true((SELECT count(*)=2 FROM auth.users
    WHERE id IN (pg_temp.id('user_a'),pg_temp.id('user_b'))),'fixture users');
  PERFORM pg_temp.check_true((SELECT count(DISTINCT x)=6 FROM unnest(ARRAY[
    pg_temp.id('free1'),pg_temp.id('free2'),pg_temp.id('held1'),pg_temp.id('held2'),
    pg_temp.id('expired1'),pg_temp.id('expired2')]) x),'distinct seats');
  PERFORM pg_temp.check_true((SELECT count(*)=2 FROM public.showtime_seats
    WHERE showtime_id=pg_temp.id('showtime') AND seat_id IN (pg_temp.id('free1'),pg_temp.id('free2'))
      AND state='AVAILABLE' AND allocation_booking_id IS NULL),'free seats');
  PERFORM pg_temp.check_true((SELECT count(*)=6 FROM public.showtime_seats ss
    JOIN public.showtimes sh ON sh.id=ss.showtime_id
    JOIN public.room_seats rs ON rs.id=ss.seat_id AND rs.room_id=sh.room_id AND rs.is_active
    JOIN public.showtime_prices sp ON sp.showtime_id=ss.showtime_id AND sp.seat_category=rs.seat_category
    WHERE ss.showtime_id=pg_temp.id('showtime') AND ss.seat_id=ANY(ARRAY[
      pg_temp.id('free1'),pg_temp.id('free2'),pg_temp.id('held1'),pg_temp.id('held2'),
      pg_temp.id('expired1'),pg_temp.id('expired2')])),'active/priced fixture inventory');
  FOREACH k IN ARRAY ARRAY['booking_a','expired_booking'] LOOP
    bid:=pg_temp.id(k);
    seats:=CASE WHEN k='booking_a' THEN ARRAY[pg_temp.id('held1'),pg_temp.id('held2')]
      ELSE ARRAY[pg_temp.id('expired1'),pg_temp.id('expired2')] END;
    PERFORM pg_temp.check_true((SELECT count(*)=1 FROM public.bookings b
      WHERE b.id=bid AND b.user_id=pg_temp.id('user_a') AND b.showtime_id=pg_temp.id('showtime')
      AND ((k='booking_a' AND b.status='PENDING_PAYMENT' AND b.expires_at>clock_timestamp()+interval '15 minutes')
        OR (k='expired_booking' AND b.status IN ('PENDING_PAYMENT','EXPIRED') AND b.expires_at<clock_timestamp()))),'booking fixture '||k);
    PERFORM pg_temp.check_true((SELECT count(*)=2 AND bool_and(seat_id=ANY(seats))
      AND bool_and(state='HELD') FROM public.showtime_seats WHERE allocation_booking_id=bid),'allocation fixture '||k);
    PERFORM pg_temp.check_true((SELECT bool_and(CASE WHEN k='booking_a'
      THEN hold_expires_at>clock_timestamp()+interval '15 minutes'
      ELSE hold_expires_at<clock_timestamp() END) FROM public.showtime_seats WHERE allocation_booking_id=bid),'seat TTL '||k);
    PERFORM pg_temp.check_true((SELECT count(*)=2 AND bool_and(seat_id=ANY(seats))
      FROM public.booking_items WHERE booking_id=bid),'items fixture '||k);
  END LOOP;
  PERFORM pg_temp.check_true((SELECT count(*)=1 FROM public.bookings WHERE id=pg_temp.id('terminal_booking')
    AND user_id=pg_temp.id('user_a') AND status='CANCELLED')
    AND NOT EXISTS(SELECT 1 FROM public.showtime_seats WHERE allocation_booking_id=pg_temp.id('terminal_booking')),'terminal fixture');
  PERFORM pg_temp.check_true(pg_temp.id('key_new')<>pg_temp.id('key_fail') AND NOT EXISTS (
    SELECT 1 FROM public.bookings WHERE client_request_id IN (pg_temp.id('key_new'),pg_temp.id('key_fail'))),'fresh keys');
  PERFORM pg_temp.check_true(EXISTS (SELECT 1 FROM public.showtimes s
    JOIN public.movies m ON m.id=s.movie_id JOIN public.screening_rooms r ON r.id=s.room_id
    JOIN public.cinemas c ON c.id=r.cinema_id WHERE s.id=pg_temp.id('showtime')
    AND s.status='SCHEDULED' AND m.publication_status='PUBLISHED' AND r.is_active AND c.is_active
    AND s.starts_at>clock_timestamp()+interval '30 minutes'
    AND (s.sales_open_at IS NULL OR s.sales_open_at<=clock_timestamp())
    AND (s.sales_close_at IS NULL OR s.sales_close_at>clock_timestamp()+interval '15 minutes')),'sales/catalog fixture');
END $$;

\if :run_checks
-- PART A1: ACLs, effective roles and claims; no JWT signature verification implied.
DO $$
DECLARE f regprocedure;
BEGIN
  FOREACH f IN ARRAY ARRAY[
    'public.hold_seats_and_create_booking(uuid,uuid[],uuid)'::regprocedure,
    'public.get_my_active_hold_seats(uuid)'::regprocedure,
    'public.get_booking_hold_status(uuid)'::regprocedure,
    'public.release_seat_hold(uuid)'::regprocedure,
    'public.expire_pending_bookings()'::regprocedure] LOOP
    PERFORM pg_temp.check_true(NOT has_function_privilege('anon',f,'EXECUTE'),'anon ACL '||f);
    PERFORM pg_temp.check_true(has_function_privilege('service_role',f,'EXECUTE'),'scheduler ACL '||f);
    PERFORM pg_temp.check_true(has_function_privilege('authenticated',f,'EXECUTE') =
      (f <> 'public.expire_pending_bookings()'::regprocedure),'authenticated ACL '||f);
    PERFORM pg_temp.check_true((SELECT prosecdef AND proconfig @> ARRAY['search_path=""']
      FROM pg_proc WHERE oid=f),'definer/search_path '||f);
  END LOOP;
END $$;
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE anon;
SELECT pg_temp.expect_error('SELECT public.get_my_active_hold_seats(NULL)','42501',NULL);
ROLLBACK;
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','',true),set_config('request.jwt.claims','{}',true);
SELECT pg_temp.expect_error('SELECT public.get_my_active_hold_seats(NULL)','PT401','AUTH_REQUIRED');
SELECT pg_temp.expect_error('SELECT public.expire_pending_bookings()','42501',NULL);
ROLLBACK;
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_b');
SELECT pg_temp.expect_error('SELECT public.get_booking_hold_status(pg_temp.id(''booking_a''))',
  'PT403','NOT_BOOKING_OWNER',jsonb_build_object('booking_id',pg_temp.id('booking_a')));
SELECT pg_temp.expect_error('SELECT public.release_seat_hold(pg_temp.id(''booking_a''))',
  'PT403','NOT_BOOKING_OWNER',jsonb_build_object('booking_id',pg_temp.id('booking_a')));
ROLLBACK;
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_a');
SELECT pg_temp.check_true(public.get_booking_hold_status(pg_temp.id('booking_a'))->>'status'='PENDING_PAYMENT','owner status');
SELECT pg_temp.check_true(public.get_my_active_hold_seats(pg_temp.id('showtime')) @>
  to_jsonb(ARRAY[pg_temp.id('held1'),pg_temp.id('held2')]),'own-hold UUID array');
SELECT pg_temp.expect_error('SELECT public.release_seat_hold(pg_temp.id(''terminal_booking''))',
  'PT409','BOOKING_ALREADY_TERMINAL','{"status":"CANCELLED"}'::jsonb);
ROLLBACK;

-- PART A2: one successful mutation, then read-only replay/mismatch; rollback all.
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_b');
SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')],'key_new') AS first_response \gset
SELECT set_config('t06.first', :'first_response', true);
DO $$
DECLARE x jsonb:=current_setting('t06.first')::jsonb; y jsonb;
BEGIN
  PERFORM pg_temp.check_true(x->>'status'='PENDING_PAYMENT' AND x->>'idempotent_replayed'='false','initial hold');
  y:=pg_temp.hold(ARRAY[pg_temp.id('free1')],'key_new');
  PERFORM pg_temp.check_true(y->>'booking_id'=x->>'booking_id' AND y->>'expires_at'=x->>'expires_at'
    AND y->>'idempotent_replayed'='true' AND y->'seats'=x->'seats','replay identity/TTL/seats');
  PERFORM pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free2'')],''key_new'')',
    'PT409','IDEMPOTENCY_PAYLOAD_MISMATCH',jsonb_build_object('existing_booking_id',x->>'booking_id'));
END $$;
RESET ROLE;
DO $$
DECLARE bid uuid:=(current_setting('t06.first')::jsonb->>'booking_id')::uuid; price bigint;
BEGIN
  PERFORM pg_temp.check_true((SELECT count(*)=1 FROM public.bookings
    WHERE user_id=pg_temp.id('user_b') AND client_request_id=pg_temp.id('key_new')),'one booking');
  PERFORM pg_temp.check_true((SELECT state='HELD' AND allocation_booking_id=bid FROM public.showtime_seats
    WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('free1')),'allocation');
  SELECT sum(sp.unit_price_vnd) INTO price FROM public.booking_items bi
    JOIN public.room_seats rs ON rs.id=bi.seat_id
    JOIN public.showtime_prices sp ON sp.showtime_id=bi.showtime_id AND sp.seat_category=rs.seat_category
    WHERE bi.booking_id=bid;
  PERFORM pg_temp.check_true((SELECT total_vnd=price AND discount_vnd=0 FROM public.bookings WHERE id=bid),'server price');
  PERFORM pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.payments WHERE booking_id=bid)
    AND NOT EXISTS(SELECT 1 FROM public.tickets t JOIN public.booking_items bi ON bi.id=t.booking_item_id
      WHERE bi.booking_id=bid),'no payments/tickets');
END $$;
ROLLBACK;
-- Check cleanup of the successful probe by rollback, as admin.
SELECT pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.bookings WHERE client_request_id=pg_temp.id('key_new')),'rollback removed probe');

-- PART A3: conflict must leave no partial inventory/booking/items.
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_b');
SELECT pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1''),pg_temp.id(''held1'')],''key_fail'')',
  'PT409','SEATS_UNAVAILABLE',jsonb_build_object('conflict_seat_ids',jsonb_build_array(pg_temp.id('held1'))));
RESET ROLE;
SELECT pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.bookings WHERE client_request_id=pg_temp.id('key_fail'))
  AND (SELECT state='AVAILABLE' AND allocation_booking_id IS NULL FROM public.showtime_seats
    WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('free1')),'no partial hold');
ROLLBACK;

-- PART A4: successful owner release, isolated from the hold probe.
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_a');
SELECT pg_temp.check_true((public.release_seat_hold(pg_temp.id('booking_a'))->>'released_seat_count')::int=2,'release count');
RESET ROLE;
SELECT pg_temp.check_true((SELECT status='CANCELLED' FROM public.bookings WHERE id=pg_temp.id('booking_a'))
  AND (SELECT count(*)=2 AND bool_and(state='AVAILABLE' AND allocation_booking_id IS NULL)
    FROM public.showtime_seats WHERE showtime_id=pg_temp.id('showtime') AND seat_id IN (pg_temp.id('held1'),pg_temp.id('held2'))),'release state');
ROLLBACK;

-- PART A5: reclaim one expired seat and clear remaining seat, then rollback.
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_b');
SELECT pg_temp.hold(ARRAY[pg_temp.id('expired1')],'key_new') AS reclaimed \gset
SELECT set_config('t06.reclaimed', :'reclaimed', true);
RESET ROLE;
SELECT pg_temp.check_true((SELECT status='EXPIRED' FROM public.bookings WHERE id=pg_temp.id('expired_booking'))
  AND (SELECT state='AVAILABLE' AND allocation_booking_id IS NULL FROM public.showtime_seats
    WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('expired2'))
  AND (SELECT state='HELD' AND allocation_booking_id=(current_setting('t06.reclaimed')::jsonb->>'booking_id')::uuid
    FROM public.showtime_seats WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('expired1')),'reclaim old/new allocation');
ROLLBACK;
-- Read-only expiry projection must NOT physically clean HELD inventory.
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE authenticated;
SELECT pg_temp.as_user('user_a');
SELECT pg_temp.check_true(public.get_booking_hold_status(pg_temp.id('expired_booking'))->>'status'='EXPIRED','effective expiry');
RESET ROLE;
SELECT pg_temp.check_true((SELECT count(*)=2 FROM public.showtime_seats
  WHERE allocation_booking_id=pg_temp.id('expired_booking') AND state='HELD'),'status is read-only');
ROLLBACK;
BEGIN ISOLATION LEVEL READ COMMITTED;
SET LOCAL ROLE service_role;
SELECT public.expire_pending_bookings();
RESET ROLE;
SELECT pg_temp.check_true((SELECT status='EXPIRED' FROM public.bookings WHERE id=pg_temp.id('expired_booking'))
  AND NOT EXISTS(SELECT 1 FROM public.showtime_seats WHERE allocation_booking_id=pg_temp.id('expired_booking') AND state='HELD'),'scheduler cleanup');
ROLLBACK;
\echo 'PART A reached its end; retain actual assertions/logs. PART B and runtime acceptance remain pending.'
\else
\echo 'Setup only: helpers/fixture preflight loaded; no scenario results claimed.'
\endif

-- PART B — MANUAL MULTI-SESSION PROCEDURES, NOT EXECUTED BY THIS FILE
-- Load setup in each interactive psql connection using the SAME command/variables
-- above but run_checks=false (or \set those variables then \i this file).
-- Use \set ON_ERROR_STOP on and \set VERBOSITY verbose in each session.
-- Each mutation RPC gets its own READ COMMITTED transaction. One expected failing
-- command aborts its transaction; enter ROLLBACK before any retry. Never retry in
-- a DO exception block holding locks. Retain PID, time, response and observer logs.
-- Control barriers by OBSERVING pg_stat_activity/pg_blocking_pids in session O,
-- not by guessing a sleep. O must have pg_read_all_stats/admin visibility.
-- O query (replace session PID from SELECT pg_backend_pid() in each participant):
-- SELECT pid,application_name,state,wait_event_type,wait_event,pg_blocking_pids(pid)
-- FROM pg_stat_activity WHERE application_name LIKE 't06-%';
-- Use SET application_name='t06-holder' / 't06-contender' in the respective sessions.
-- Expected wait: contender active, wait_event_type='Lock', blocker includes holder.
-- If no wait, wrong blocker, timeout, early TTL or unexpected SQLSTATE, STOP and
-- restore fixtures; do not record a concurrency pass.
--
-- B1 — conflict + deterministic closure restart (two sessions H/C, observer O)
-- Fresh free1; H holds the uncommitted new allocation so C discovery sees AVAILABLE.
-- H: BEGIN ISOLATION LEVEL READ COMMITTED;
--    SET LOCAL ROLE authenticated;
--    SELECT pg_temp.as_user('user_a');
--    SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')],'key_new');
--    -- DO NOT COMMIT until O observes C blocked below.
-- C: BEGIN ISOLATION LEVEL READ COMMITTED;
--    SET LOCAL ROLE authenticated;
--    SELECT pg_temp.as_user('user_b');
--    SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')],'key_fail');
-- O: confirm C blocked by H; H: COMMIT;
-- C: must receive SQLSTATE 55P03, MESSAGE RESOURCE_SET_CHANGED (discovery lacked
--    H's allocation, recheck sees it). Any successful C response fails the case.
--    ROLLBACK; then in a NEW transaction repeat identical C role/user/key/payload:
--    BEGIN ISOLATION LEVEL READ COMMITTED;
--    SET LOCAL ROLE authenticated;
--    SELECT pg_temp.as_user('user_b');
--    SELECT pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1'')],''key_fail'')',
--      'PT409','SEATS_UNAVAILABLE',jsonb_build_object('conflict_seat_ids',jsonb_build_array(pg_temp.id('free1'))));
--    ROLLBACK;
-- O: SELECT pg_temp.check_true((SELECT count(*)=1 FROM public.bookings
--      WHERE client_request_id IN (pg_temp.id('key_new'),pg_temp.id('key_fail')))
--      AND (SELECT allocation_booking_id=(SELECT id FROM public.bookings WHERE user_id=pg_temp.id('user_a')
--        AND client_request_id=pg_temp.id('key_new')) AND state='HELD'
--        FROM public.showtime_seats WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('free1')),'only H owns seat');
-- A non-deterministic race may instead return PT409 directly if discovery began
-- after H committed; validate conflict metadata but do not count it as closure
-- restart coverage. 40P01/55P03 lock timeout permit new-transaction retry up to
-- three times with 50/150/300ms backoff; they do not prove RESOURCE_SET_CHANGED.
-- Restore snapshot before B2; never recycle B1 keys against committed rows.
--
-- B2 — same-key concurrency (fresh free1 and key_new, same user in H and C)
-- Restore snapshot; H uses B1 commands, user_a/free1/key_new, leaves open.
-- C uses this INITIAL call to capture the concurrent replay (not a later probe):
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SET LOCAL ROLE authenticated;
-- SELECT pg_temp.as_user('user_a');
-- SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')],'key_new') AS response \gset
-- O confirms C advisory-lock wait on H, THEN H COMMIT. C resumes and runs:
-- SELECT pg_temp.check_true((:'response'::jsonb->>'idempotent_replayed')::boolean,'concurrent replay');
-- RESET ROLE;
-- SELECT pg_temp.check_true((SELECT count(*)=1 FROM public.bookings
--   WHERE user_id=pg_temp.id('user_a') AND client_request_id=pg_temp.id('key_new'))
--   AND (SELECT id=(:'response'::jsonb->>'booking_id')::uuid
--     AND expires_at=(:'response'::jsonb->>'expires_at')::timestamptz
--     FROM public.bookings WHERE user_id=pg_temp.id('user_a') AND client_request_id=pg_temp.id('key_new')),'one stored identity/expiry');
-- ROLLBACK;
-- Compare response.seats to saved H JSON too; changing server_time/remaining
-- seconds is permitted. Mismatch variant: restore, repeat H then C commands
-- replacing free1 with free2 but retaining user_a/key_new. Observe same-key wait;
-- H COMMIT; require PT409 IDEMPOTENCY_PAYLOAD_MISMATCH with DETAIL
-- existing_booking_id=H's captured id. ROLLBACK C; no second booking may exist.
--
-- B3 — reclaim vs release/cleanup and allocation safety
-- Restore expired_booking/expired1/expired2 fixtures. H (user_b) begins, calls
-- hold([expired1],key_new), leaves transaction open. C begins as user_a and calls
-- release_seat_hold(expired_booking). O must see C blocked on H's inventory locks.
-- Explicit H commands:
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SET LOCAL ROLE authenticated;
-- SELECT pg_temp.as_user('user_b');
-- SELECT pg_temp.hold(ARRAY[pg_temp.id('expired1')],'key_new') AS new_hold \gset
-- SELECT set_config('t06.reclaimed', :'new_hold', true);
-- Explicit C commands (start while H transaction remains open):
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SET LOCAL ROLE authenticated;
-- SELECT pg_temp.as_user('user_a');
-- SELECT public.release_seat_hold(pg_temp.id('expired_booking'));
-- H COMMIT after O confirms wait. C must abort with 55P03 RESOURCE_SET_CHANGED; ROLLBACK C, retry release
-- in a new transaction, expecting PT409 BOOKING_ALREADY_TERMINAL, status EXPIRED.
-- Repeat after snapshot restore, substituting C SET LOCAL ROLE service_role;
-- SELECT public.expire_pending_bookings(); for release. First C may abort 55P03
-- after closure changed; rollback and retry in new transaction. After retry commit,
-- assert H's allocation remains and expired2 is AVAILABLE using A5's assertion,
-- with O SELECT set_config('t06.reclaimed', :'new_hold', false) using H's
-- captured new_hold JSON copied into O's psql variable via \set new_hold 'JSON'. Also assert no HELD rows remain
-- for expired_booking. All outcomes must preserve H allocation, not reset it.
-- In O run:
-- SELECT pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.showtime_seats
--   WHERE allocation_booking_id=pg_temp.id('expired_booking') AND state='HELD'),'old allocation absent');
-- Reverse release variant requires expired_booking still PENDING_PAYMENT in the
-- restored snapshot (not already EXPIRED). H calls release (user_a) OR cleanup (service_role),
-- holds before commit; C user_b attempts hold([expired1],key_new). Observe wait,
-- commit H. Require C 55P03 closure restart, ROLLBACK, retry identical payload in
-- NEW transaction -> successful PENDING_PAYMENT/HELD; COMMIT and run A5 assertion
-- using C JSON, but assert old status CANCELLED for release-first and EXPIRED
-- for cleanup-first (A5 itself expects EXPIRED). In both variants assert expired1
-- belongs to the new booking and expired2 is AVAILABLE. Release/cleanup first
-- must never remove subsequent new allocation.
--
-- B4 — TTL crossing while waiting + multi-booking cleanup order
-- Needs separately prepared near-expiry booking_a, not A's >15min fixture, plus
-- two expired bookings in different showtimes with interleaved UUID seat order.
-- Load helpers/preflight on normal fixtures BEFORE preparing near-expiry variants;
-- do not rerun the >15min normal-fixture preflight against near-expiry data.
-- Preserve expires_at > created_at. Do not change TTL in the installed function.
-- H admin: BEGIN; SELECT 1 FROM public.showtime_seats
--   WHERE allocation_booking_id=pg_temp.id('booking_a') ORDER BY showtime_id,seat_id FOR UPDATE;
-- C:
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SET LOCAL ROLE authenticated;
-- SELECT pg_temp.as_user('user_b');
-- SELECT pg_temp.hold(ARRAY[pg_temp.id('held1')],'key_new') AS ttl_response \gset
-- O confirm C waiting before expiry; wait until BOTH recorded booking/inventory
-- expiries pass, then H ROLLBACK. C must lock/reclaim both held1/held2: old booking
-- EXPIRED, held1 allocated to C, held2 AVAILABLE. C then:
-- SELECT set_config('t06.ttl_response', :'ttl_response', true);
-- RESET ROLE;
-- SELECT pg_temp.check_true((SELECT status='EXPIRED' FROM public.bookings WHERE id=pg_temp.id('booking_a'))
--   AND (SELECT state='AVAILABLE' AND allocation_booking_id IS NULL FROM public.showtime_seats
--     WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('held2'))
--   AND (SELECT state='HELD' AND allocation_booking_id=(current_setting('t06.ttl_response')::jsonb->>'booking_id')::uuid
--     FROM public.showtime_seats WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('held1')),'TTL crossing full closure');
-- COMMIT;
-- No post-booking extra seat wait.
-- For batch cleanup run service_role cleanup in H while an observer/second
-- session holds a later inventory key (manual BEGIN/SELECT FOR UPDATE).
-- Observe cleanup waiting at Tier 1; a third session must be able to lock each
-- candidate booking FOR UPDATE NOWAIT in a transaction then ROLLBACK, proving
-- booking locks have not preceded completion of ALL seats. Exact observer probe:
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SELECT 1 FROM public.bookings WHERE id IN (pg_temp.id('expired_booking'), :'second_expired_booking'::uuid)
--   ORDER BY id FOR UPDATE NOWAIT;
-- ROLLBACK;
-- Supply second_expired_booking from the separately approved two-showtime fixture
-- manifest. Probe must return both rows without 55P03; assert row count = 2.
-- Release blocker,
-- commit cleanup, assert all candidate rows EXPIRED/no old HELD allocations.
-- Repeat with competing hold/release and the same snapshot; capture any raw
-- 40P01/55P03 and retry entire invocation. No deadlock-free claim from one run.
--
-- B5 — remaining failure paths (manual, dedicated fixture clones, not production)
-- Missing pricing: snapshot a fixture showtime_prices row/category, remove it in
-- separately approved setup transaction; no other writers. In user_b transaction
-- call hold([free1],key_new), require PT422 PRICING_NOT_CONFIGURED with DETAIL
-- seat_id=free1, seat_category=actual STANDARD/VIP. ROLLBACK; admin assert no new
-- booking/items/key_new, free1 AVAILABLE. Restore price from snapshot immediately.
-- Before price removal, record category in the same psql session:
-- SELECT rs.seat_category AS fixture_category FROM public.room_seats rs
--   WHERE rs.id=pg_temp.id('free1') \gset
-- Exact missing-price call/assertions, after approved price removal and loading
-- setup before the variant (preflight intentionally requires normal prices):
-- BEGIN ISOLATION LEVEL READ COMMITTED;
-- SET LOCAL ROLE authenticated;
-- SELECT pg_temp.as_user('user_b');
-- SELECT pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1'')],''key_new'')',
--   'PT422','PRICING_NOT_CONFIGURED',jsonb_build_object('seat_id',pg_temp.id('free1'),'seat_category', :'fixture_category'));
-- RESET ROLE;
-- SELECT pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.bookings WHERE client_request_id=pg_temp.id('key_new'))
--   AND (SELECT state='AVAILABLE' AND allocation_booking_id IS NULL FROM public.showtime_seats
--     WHERE showtime_id=pg_temp.id('showtime') AND seat_id=pg_temp.id('free1')),'missing-price rollback');
-- ROLLBACK;
-- The metadata assertion checks both seat_id and the recorded seat_category.
-- Sales closed: separate fixture with starts_at past or sales_close_at past,
-- otherwise eligible; same hold call -> PT422 SHOWTIME_SALES_CLOSED, no mutation.
-- Exact sales call (same BEGIN/role/claims as above):
-- SELECT pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1'')],''key_new'')',
--   'PT422','SHOWTIME_SALES_CLOSED');
-- RESET ROLE; assert no booking/free1 unchanged using the query above; ROLLBACK.
-- Inventory missing: separately approved clone with no booking_items referencing
-- free1, remove that inventory row; same call -> PT422 INVALID_SEATS and
-- found_inventory_count=0. ROLLBACK then restore snapshot. Do not weaken FK/CHECK.
-- Exact missing-inventory call (same BEGIN/role/claims as above):
-- SELECT pg_temp.expect_error('SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1'')],''key_new'')',
--   'PT422','INVALID_SEATS','{"requested_count":1,"found_inventory_count":0}'::jsonb);
-- RESET ROLE;
-- SELECT pg_temp.check_true(NOT EXISTS(SELECT 1 FROM public.bookings WHERE client_request_id=pg_temp.id('key_new')),'missing-inventory rollback');
-- ROLLBACK;
-- Restore snapshots between each variant; never apply all fixture mutations together.
-- INVENTORY_UPDATE_MISMATCH is a defensive guard: no safe normal-data reproduction
-- is claimed. Fault injection requires a separate reviewed disposable-DB plan;
-- do not alter approved functions/triggers merely to manufacture a pass.
-- JWT gateway/wire verification is separate from SQL role/claim simulation:
-- in an approved API phase send actual owner/nonowner/expired/no JWT requests,
-- check HTTP PT403/NOT_BOOKING_OWNER, gateway auth errors and raw 55P03/40P01
-- HTTP 500 envelopes. This SQL procedure does not prove signature verification.
--
-- CLEANUP AND EVIDENCE (all scenarios remain RUNTIME_NOT_TESTED in this delivery)
-- PART A transactions end in ROLLBACK. On failure disconnect (psql -f with
-- ON_ERROR_STOP exits; disconnect rolls back), or explicitly ROLLBACK interactively.
-- Session helper functions/settings disappear on disconnect; no public objects
-- are created. PART B commits persist: stop sessions/cron, ROLLBACK open sessions,
-- restore the recorded disposable DB snapshot. Do not DROP RPCs as data cleanup;
-- rollback migration does not remove bookings/items or restore inventory data.
-- If keeping the DB, separately approve manifest-scoped cleanup respecting FKs:
-- resolve/release only test holds via owner RPCs in independent transactions;
-- retain terminal history, or restore snapshot for removal. Never DELETE by
-- broad user/time predicates. Record before/after allocations, bookings/items,
-- payment/ticket absence, role/current_user, SQLSTATE/detail, session barriers and
-- any retries. Incomplete/manual/unobserved scenarios remain NOT RUN, never pass.
