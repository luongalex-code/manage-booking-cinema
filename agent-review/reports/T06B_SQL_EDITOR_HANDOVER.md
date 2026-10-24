# T06B — Manual SQL Editor handover: make booking RPC available

Prepared: **24 October 2026 (Asia/Bangkok)**.

**Next action: the Project Owner opens the existing Supabase project
`otlhrzwjssuciyvetwwl` → SQL Editor → New query, pastes the complete contents of
[t06_sql_editor_rpc_check.sql](../../backend/verification/t06_sql_editor_rpc_check.sql)
and runs it. This is a SELECT-only check; it does not hold/release seats.**
It returns exactly five rows even when all functions are missing. Return those
results without credentials to establish the actual installation/signature state.
There is no database administration connection in this session; these scripts
are a manual handover, not executed database results or another access request.

No Android changes, migration execution, booking requests or Emulator tests were
performed. **RUNTIME_NOT_TESTED.** The Owner performs booking tests manually later.

## 1. First check: five expected PostgreSQL identities

Open [SQL Editor for the target project](https://supabase.com/dashboard/project/otlhrzwjssuciyvetwwl/sql/new).
Confirm the Dashboard project ref exactly matches the URL above. Database name
`postgres`, current_user or successful HTTPS alone cannot identify dev/test.
Use an authorized database operator for metadata inspection.

Run [t06_sql_editor_rpc_check.sql](../../backend/verification/t06_sql_editor_rpc_check.sql)
as one complete query. It has no psql backslash commands and is suitable for
SQL Editor. It inspects pg_proc/ACLs and never calls a booking function.

| Expected public function | Exact input argument names | Result | Expected volatility |
| --- | --- | --- | --- |
| hold_seats_and_create_booking(uuid,uuid[],uuid) | p_showtime_id, p_seat_ids, p_client_request_id | jsonb scalar | volatile |
| get_my_active_hold_seats(uuid) | p_showtime_id | jsonb scalar (UUID array payload) | stable |
| get_booking_hold_status(uuid) | p_booking_id | jsonb scalar | stable |
| release_seat_hold(uuid) | p_booking_id | jsonb scalar | volatile |
| expire_pending_bookings() | no arguments | jsonb scalar | volatile |

Interpret output:

- `exists_ok=false`: the exact **public name + input types** is absent. This
  does not alone exclude a same-name function with different input types/schema.
- `exists_ok=true`, `signature_ok=false`: wrong argument names, function kind
  or return type. PostgREST uses **argument names**, not Java positional order.
- `security_definer_ok`, `search_path_ok`, `volatility_ok`: must be true after
  deployment. Expected search_path is the empty path, not public.
- `intended_roles_ok`: anon/PUBLIC denied; authenticated allowed for the four
  user RPCs only; service_role allowed, cleanup restricted. False or NULL needs
  investigation, not a broad GRANT. Output includes effective EXECUTE checks.
- `unexpected_direct_execute_grantees`: must be empty after review. Owner's
  inherent rights are excluded from this list; approve the owner separately.
  The effective-role checks include inheritance for intended client roles.

These are expected properties from the actual 754-line migration, SHA-256
`7d2daf8f917a1c5955485ffd7dc6ee9f0e2f9f66902581a697e3fa4f5ec658ef`.
Actual deployed signatures/owners remain unknown until the Owner runs the query.

## 2. Preflight existing schema, dependencies and conflicts

Run [t06_sql_editor_preflight.sql](../../backend/verification/t06_sql_editor_preflight.sql).
It is a SQL Editor version of the existing inventory: BEGIN READ ONLY, SELECTs,
COMMIT; no DDL or application data writes. If only the final result is shown,
run each SELECT in its own BEGIN READ ONLY / COMMIT block and retain that result.
Do not mistake this read-only COMMIT for migration execution evidence.

It provides PostgreSQL version, database/schema/isolation, column types/defaults,
constraints/indexes, inventory/booking triggers, extensions/UUID/auth.uid,
same-name functions **across schemas**, definitions/owners/ACLs, effective role
privileges, RLS/table permissions, dependency edges and aggregate allocation
states. Queries require appropriate read privileges. If any statement fails,
ROLLBACK that inspection transaction before continuing. Do not grant extra
client rights to make inspection succeed.

Check against approved source before deployment:

- Tables: public cinemas, screening_rooms, movies, room_seats, showtimes,
  showtime_prices, showtime_seats, bookings and booking_items. Verify every
  referenced column/type using the source and supplied reference schema.
- Inventory: composite showtime/seat key, room/showtime FKs and
  allocation_booking_id/showtime FK; HELD requires allocation and expiry.
  States AVAILABLE/HELD/BOOKED/BLOCKED; seat categories STANDARD/VIP.
- Bookings: auth ownership, pending/terminal status values,
  UNIQUE(user_id,client_request_id), ID/showtime FK target and expiry CHECK.
  Items retain seat/category/price snapshots and inventory/booking FKs.
- UUID dependency: inspect pg_catalog.gen_random_uuid() and installed
  extensions. Do not install pgcrypto just from an assumption; built-in UUID
  generation may already satisfy the dependency. auth.uid() must exist.
- RLS and existing grants remain unchanged at table level. Confirm an approved
  SECURITY DEFINER owner has required schema/table/auth privileges; an existing
  owner is retained by CREATE OR REPLACE. Review role inheritance and any extra
  function grants that replacing a function will retain.
- Runtime READ COMMITTED, one mutation RPC per transaction, immutable booking
  membership/showtime and cooperating allocation writers remain required.
  Do not invoke hold/release/cleanup to test these during this handover.
- Review triggers/dependent objects and external callers/cron manually as well;
  pg_depend does not find all dynamic SQL or external clients. No statement in
  the forward migration schedules cron, modifies existing bookings, seeds data,
  changes tables/RLS or issues tickets. Later RPC execution can mutate existing
  allocations, so test records still require Owner selection.

**Conflict handling:** do not DROP functions or change the contract to suppress
an error. Export existing definitions/owners/ACLs first. Same-signature argument
renames or changed return types can make CREATE OR REPLACE fail. Different input
types create overloads rather than replacing the wrong function, and overloads
can confuse PostgREST resolution. Functions only in another schema do not satisfy
Android's public baseline. Resolve only the concrete observed conflict with an
explicitly reviewed preservation/replacement plan; do not paste destructive fixes.

## 3. Exact deployment in SQL Editor — Owner authorized step only

Proceed after Owner confirmation of this exact dev/test target, traffic/customer
and worker status, mutation permission, product baseline and backup/recovery.
Baseline: TTL **600 seconds**, max seats **8**, one-active restriction **disabled**,
cutoff at **starts_at/sales_close_at**, existing sales_open_at constraints. A
15-minute cutoff is not enabled by the approved source. This handover is not
permission for database mutations.

1. Export all existing same-name function definitions, owners and ACLs from
   preflight privately. Record exact absent identities as CREATE targets and
   existing identities as REPLACE targets. Keep a restorable snapshot appropriate
   to the actual environment; schema-only export is not a data backup. Review
   recovery for replaced definitions/ACLs before overwriting them.
2. In a **separate new SQL Editor query**, copy the **entire raw file**:
   [20261023_001_t06_seat_hold_and_booking_rpcs.sql](../../backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql).
   Use that existing file unchanged; do not copy a Markdown excerpt or rebuild
   the functions from this guide. It already contains BEGIN at line 18 through
   COMMIT at line 754. Clear selections so Run executes the complete file.
3. Execute that query once after authorization. **Do not paste/run**
   `20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql`, do not enumerate the
   migrations directory and do not use db push for this manual operation.
4. Preserve the SQL Editor execution result/time and submitted source hash.
   Expected editor result is successful completion of the full transaction.
   An error means no deployment success: record SQLSTATE/offending statement,
   ROLLBACK if the transaction remains aborted, and reconcile catalog state.
   If connection/response is lost near COMMIT, inspect catalog before retrying;
   do not assume either commit or rollback from a missing response.
5. Run the five-row check in step 4 below, then save post-deployment definition/
   ACL results. A green editor result alone does not prove correct privileges,
   PostgREST resolution or booking functionality.

Rollback is a separate emergency procedure: the existing script uses
unconditional REVOKEs and requires all five functions installed. DROP IF EXISTS
does not make it safe on a partial/absent installation. It drops current RPCs,
not old bookings or allocations, and does not restore overwritten definitions/
ACLs. Do not execute it as part of forward deployment or fixture cleanup.

## 4. Post-deployment SQL verification

Run the **same complete** [t06_sql_editor_rpc_check.sql](../../backend/verification/t06_sql_editor_rpc_check.sql)
again in SQL Editor. This is the exact post-deploy query, not a placeholder.
Expect **five rows**, every `*_ok=true`, expected argument names/JSONB result,
empty search_path and no unexpected direct grantees. Inspect/approve actual_owner;
this query deliberately does not assume a particular privileged role name.

| Role | Four user RPCs | expire_pending_bookings |
| --- | --- | --- |
| PUBLIC / anon | EXECUTE denied | EXECUTE denied |
| authenticated | EXECUTE allowed | EXECUTE denied |
| service_role | EXECUTE allowed | EXECUTE allowed |

Re-run preflight's definition/ACL/owner queries for a before/after comparison.
If an unexpected grant/owner is retained, do not call deployment accepted or
apply a blanket GRANT; correct only that reviewed ACL/owner issue with approval.
No test booking, actual hold, release, cleanup call or auth-user creation is
needed to run these catalog checks.

## 5. Decide missing vs mismatched vs stale schema cache

| SQL/catalog result | Diagnosis / next action |
| --- | --- |
| Expected identity absent and no same-name functions in any schema | Missing function installation: after preflight/authorization, run the single full forward file. |
| Expected identity absent but same-name function exists with other types/schema | Signature/schema mismatch: inspect all overloads and preserve/review conflicting definitions before deploying the public baseline. |
| Identity exists but argument names differ | Parameter mismatch: compare with p_showtime_id / p_seat_ids / p_client_request_id and p_booking_id; review safe replacement. Keep Android contract unchanged. |
| Exact identity/args match but effective EXECUTE/schema USAGE/exposure differs | Permission or exposure mismatch: inspect intended JWT role, public schema USAGE and Data API exposed schemas; fix only approved configuration/ACL. |
| Correct function/arguments/ACL/exposure, but Android still gets PGRST202 | Stale cache is a candidate: authorize a cache reload, then recheck the same project/endpoint. If it persists, inspect PostgREST logs/configuration; do not repeatedly redeploy or broaden grants. |

Schema USAGE can be inspected without calling RPCs:

```sql
SELECT r.rolname, has_schema_privilege(r.oid,'public','USAGE') AS public_usage
FROM pg_roles r WHERE r.rolname IN ('anon','authenticated','service_role');
```

After migration **commit**, or for an already installed correct function with
confirmed stale cache, the authorized Owner can run this **separate query**:

```sql
NOTIFY pgrst, 'reload schema';
```

This is an operational notification, not one of the read-only inventory queries;
it has not been executed here. It does not install missing functions. Supabase
SQL Editor may report “Success. No rows returned”; that indicates the command
completed, not that any booking succeeded. Recheck resolution after cache reload.
Official instructions: [Supabase schema refresh](https://supabase.com/kb/troubleshooting/refresh-postgrest-schema),
[PostgREST schema cache](https://docs.postgrest.org/en/stable/references/schema_cache.html).

## 6. Owner handoff

**Do now:** select project `otlhrzwjssuciyvetwwl` and run the five-row read-only
RPC check from section 1. If functions are missing, finish preflight and approve
running the linked full forward file; if they are already correct, investigate
exposure/cache rather than deploying blindly. Export only safe metadata for
review; never send passwords, JWTs or private backup contents.

After five-RPC catalog/privilege checks pass and PostgREST resolves the deployed
contract, the Owner can perform the separately authorized Android booking smoke
test using their test account and a currently eligible showtime/seat. Owner checks
real PENDING_PAYMENT ID, server total/countdown and explicit cancellation. This
agent has not run that test, invoked booking RPCs or claimed booking success.

Prepared artifacts only:

- `backend/verification/t06_sql_editor_rpc_check.sql`
- `backend/verification/t06_sql_editor_preflight.sql`
- `agent-review/reports/T06B_SQL_EDITOR_HANDOVER.md`

Approved forward/rollback migrations, T06A and Android source remain unchanged.
**Manual SQL Editor handover prepared. DATABASE/BOOKING RUNTIME_NOT_TESTED.**
