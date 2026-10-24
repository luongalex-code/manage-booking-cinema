-- CineApp project otlhrzwjssuciyvetwwl: SQL Editor PRE/POST deployment check.
-- PREPARED ONLY. Copy this entire SELECT into Dashboard > SQL Editor > New query.
-- No psql backslash commands, DDL, RPC calls or booking/seat mutations.
-- Always returns FIVE expected rows. Before deployment, missing rows show false.
-- After deployment every *_ok must be true. Inspect owner/ACLs independently.
WITH expected(signature, expected_names, expected_volatility, user_rpc) AS (
  VALUES
  ('public.hold_seats_and_create_booking(uuid,uuid[],uuid)',
    ARRAY['p_showtime_id','p_seat_ids','p_client_request_id']::text[], 'v', true),
  ('public.get_my_active_hold_seats(uuid)', ARRAY['p_showtime_id']::text[], 's', true),
  ('public.get_booking_hold_status(uuid)', ARRAY['p_booking_id']::text[], 's', true),
  ('public.release_seat_hold(uuid)', ARRAY['p_booking_id']::text[], 'v', true),
  ('public.expire_pending_bookings()', ARRAY[]::text[], 'v', false)
), actual AS (
  SELECT e.*,p.oid,p.prokind,p.proargnames,p.prorettype,p.proretset,p.provolatile,
         p.prosecdef,p.proconfig,p.proowner,p.proacl
  FROM expected e LEFT JOIN pg_proc p ON p.oid=to_regprocedure(e.signature)
)
SELECT signature AS expected_signature, oid IS NOT NULL AS exists_ok,
       oid::regprocedure AS actual_signature,
       proargnames AS actual_argument_names,
       pg_get_function_result(oid) AS actual_result,
       pg_get_userbyid(proowner) AS actual_owner,
       prosecdef AS security_definer,proconfig AS function_settings,
       coalesce(prokind='f' AND NOT proretset AND prorettype='jsonb'::regtype
         AND coalesce(proargnames,ARRAY[]::text[])=expected_names,false) AS signature_ok,
       coalesce(provolatile::text=expected_volatility,false) AS volatility_ok,
       coalesce(prosecdef,false) AS security_definer_ok,
       EXISTS (SELECT 1 FROM unnest(proconfig) AS c(setting)
         WHERE setting IN ('search_path=""','search_path=')) AS search_path_ok,
       CASE WHEN oid IS NULL THEN NULL ELSE
         has_function_privilege(to_regrole('anon'),oid,'EXECUTE') END AS anon_execute,
       CASE WHEN oid IS NULL THEN NULL ELSE
         has_function_privilege(to_regrole('authenticated'),oid,'EXECUTE') END AS authenticated_execute,
       CASE WHEN oid IS NULL THEN NULL ELSE
         has_function_privilege(to_regrole('service_role'),oid,'EXECUTE') END AS service_role_execute,
       CASE WHEN oid IS NULL THEN false ELSE
         has_function_privilege(to_regrole('anon'),oid,'EXECUTE') IS FALSE
         AND has_function_privilege(to_regrole('authenticated'),oid,'EXECUTE')=user_rpc
         AND has_function_privilege(to_regrole('service_role'),oid,'EXECUTE') IS TRUE
         AND NOT EXISTS (SELECT 1 FROM aclexplode(coalesce(proacl,acldefault('f',proowner))) a
           WHERE a.grantee=0 AND a.privilege_type='EXECUTE')
       END AS intended_roles_ok,
       proacl AS explicit_acl,
       ARRAY(SELECT coalesce(r.rolname,'PUBLIC') FROM
         aclexplode(coalesce(proacl,acldefault('f',proowner))) a
         LEFT JOIN pg_roles r ON r.oid=a.grantee
         WHERE a.privilege_type='EXECUTE' AND a.grantee<>proowner
           AND (r.rolname IS NULL OR r.rolname NOT IN ('service_role','authenticated')
             OR (NOT user_rpc AND r.rolname='authenticated'))
       ) AS unexpected_direct_execute_grantees
FROM actual ORDER BY signature;
