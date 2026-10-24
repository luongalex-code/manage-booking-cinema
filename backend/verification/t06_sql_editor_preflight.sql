-- CineApp SQL Editor read-only preflight. PREPARED, NOT EXECUTED.
-- Select project otlhrzwjssuciyvetwwl in Dashboard before running.
-- Run the complete block to enforce READ ONLY. Inspect/export every result set;
-- if the Editor displays only the last result, run each SELECT separately inside
-- BEGIN READ ONLY / COMMIT to retain its output. No psql commands are present.
-- Contains existing function definition export: save privately, redact before sharing.
-- Do not confuse COMMIT of this READ ONLY inventory with a migration commit.
BEGIN READ ONLY;
SELECT version() AS postgres_version, current_database() AS database_name,
       current_schema() AS current_schema, current_schemas(true) AS schemas,
       current_user AS inspector,
       current_setting('transaction_isolation') AS isolation,
       current_setting('transaction_read_only') AS read_only;
SELECT extname, extversion FROM pg_extension ORDER BY extname;
SELECT to_regprocedure('pg_catalog.gen_random_uuid()') AS builtin_uuid,
       to_regprocedure('auth.uid()') AS auth_uid;

-- Dependencies, column types/defaults/nullability.
SELECT table_schema,table_name,column_name,data_type,udt_name,is_nullable,column_default
FROM information_schema.columns
WHERE table_schema='public' AND table_name IN ('cinemas','screening_rooms','movies',
  'room_seats','showtimes','showtime_prices','showtime_seats','bookings',
  'booking_items','payments','tickets','seat_availability')
ORDER BY table_name,ordinal_position;
SELECT c.relname,con.conname,con.contype,pg_get_constraintdef(con.oid) AS definition
FROM pg_constraint con JOIN pg_class c ON c.oid=con.conrelid
JOIN pg_namespace n ON n.oid=c.relnamespace
WHERE n.nspname='public' AND c.relname IN ('showtimes','showtime_prices',
  'room_seats','showtime_seats','bookings','booking_items','payments','tickets')
ORDER BY c.relname,con.conname;
SELECT schemaname,tablename,indexname,indexdef FROM pg_indexes
WHERE schemaname='public' AND tablename IN ('showtime_seats','bookings','booking_items');
SELECT c.relname,t.tgname,pg_get_triggerdef(t.oid) AS definition
FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid
JOIN pg_namespace n ON n.oid=c.relnamespace
WHERE n.nspname='public' AND NOT t.tgisinternal
  AND c.relname IN ('showtime_seats','bookings','booking_items','showtimes');

-- Includes every overload, not just the expected identity signatures.
SELECT n.nspname AS function_schema,p.oid::regprocedure AS identity,p.proargnames,
       pg_get_function_arguments(p.oid) AS arguments,pg_get_function_result(p.oid) AS result,
       pg_get_userbyid(p.proowner) AS owner,p.prosecdef,p.provolatile,p.proconfig,p.proacl,
       pg_get_functiondef(p.oid) AS existing_definition_backup
FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
WHERE p.proname IN ('hold_seats_and_create_booking',
  'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')
ORDER BY p.proname,p.oid;
WITH wanted(signature) AS (VALUES
 ('public.hold_seats_and_create_booking(uuid,uuid[],uuid)'),
 ('public.get_my_active_hold_seats(uuid)'),('public.get_booking_hold_status(uuid)'),
 ('public.release_seat_hold(uuid)'),('public.expire_pending_bookings()'))
SELECT signature,to_regprocedure(signature) AS actual_identity FROM wanted;
SELECT p.oid::regprocedure AS identity,r.rolname,
       has_function_privilege(r.oid,p.oid,'EXECUTE') AS effective_execute
FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
CROSS JOIN pg_roles r
WHERE n.nspname='public' AND p.proname IN ('hold_seats_and_create_booking',
  'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')
  AND r.rolname IN ('anon','authenticated','service_role') ORDER BY 1,2;
SELECT r.rolname,r.rolsuper,r.rolinherit,r.rolbypassrls
FROM pg_roles r WHERE r.rolname IN ('anon','authenticated','service_role')
 OR r.oid IN (SELECT p.proowner FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
   WHERE n.nspname='public' AND p.proname IN ('hold_seats_and_create_booking',
     'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings'));
SELECT member::regrole,roleid::regrole,admin_option FROM pg_auth_members;
SELECT c.relname,pg_get_userbyid(c.relowner) AS owner,c.relrowsecurity,
       c.relforcerowsecurity,c.relacl
FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace
WHERE n.nspname='public' AND c.relname IN ('showtime_seats','bookings','booking_items',
  'seat_availability','showtime_prices','payments','tickets');
SELECT schemaname,tablename,policyname,roles,cmd,qual,with_check FROM pg_policies
WHERE schemaname='public' AND tablename IN ('showtime_seats','bookings','booking_items',
 'showtime_prices','payments','tickets');
SELECT grantee,table_name,privilege_type FROM information_schema.role_table_grants
WHERE table_schema='public' AND table_name IN ('showtime_seats','bookings','booking_items');
SELECT state,count(*) FROM public.showtime_seats GROUP BY state;
SELECT status,count(*) FROM public.bookings GROUP BY status;
SELECT count(*) AS stale_held_allocations FROM public.showtime_seats
WHERE state='HELD' AND hold_expires_at<=clock_timestamp();

-- SELECT-only dependency inventory (dynamic SQL/external callers need manual review).
SELECT pg_describe_object(d.classid,d.objid,d.objsubid) AS dependent,
       pg_describe_object(d.refclassid,d.refobjid,d.refobjsubid) AS referenced,d.deptype
FROM pg_depend d
WHERE (d.classid='pg_proc'::regclass AND d.objid IN (
 SELECT oid FROM pg_proc WHERE proname IN ('hold_seats_and_create_booking',
 'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')))
OR (d.refclassid='pg_proc'::regclass AND d.refobjid IN (
 SELECT oid FROM pg_proc WHERE proname IN ('hold_seats_and_create_booking',
 'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')));
COMMIT;
