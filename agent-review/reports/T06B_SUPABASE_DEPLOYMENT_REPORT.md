# T06B — Supabase PostgreSQL deployment, Tasks 1–3

Date: **24 October 2026 (Asia/Bangkok)**.

**Final verdict: DEPLOYMENT_BLOCKED_BY_DATABASE_ACCESS.**
There is no connected Supabase administration tool or configured PostgreSQL
connection available for actual catalog inspection. Project classification,
operator rights, production/customer-data status, deployment authorization and
backup/recovery gates are also unconfirmed. The latest task request explicitly
requires separate Owner authorization; it does not grant that authorization.

**Forward migration NOT EXECUTED. No COMMIT evidence. RUNTIME_NOT_TESTED.**
No remote SQL, new HTTP probes, schema-cache reload, booking/hold/release,
fixture/user creation, payment/ticket writes, Android build or Emulator run was
performed in this turn. Task 4 remains exclusively reserved for the Project Owner.

## 1. Environment identity and authorization

| Gate | Actual evidence / status |
| --- | --- |
| Configured project ref | `otlhrzwjssuciyvetwwl`; matches the requested target in local application configuration. |
| Configured HTTPS URL | `https://otlhrzwjssuciyvetwwl.supabase.co`; publishable key is configured, value not disclosed. |
| Actual connected PostgreSQL identity | **Not verified**: no database connection is available. Neither current_database nor dashboard metadata was queried. |
| CineApp dev/test classification | **Not confirmed** by Owner or dashboard metadata. The earlier Owner response explicitly withheld this confirmation. |
| Production traffic / customer data | **Unknown**. Public movie/seat data and application usage cannot establish absence of production users or workers. |
| Legitimate administrative operator | **Not verified**: no database role, membership, object ownership or CREATE/REPLACE rights have been inspected. |
| Deployment authorization for exact project | **Not granted in the conversation**. The previous instruction withheld writes; this request again makes execution conditional. |
| Product baseline approval | TTL 600 seconds, max seats 8, one-active disabled, cutoff at starts_at/sales_close_at with sales_open_at constraints are the proposed baseline. Earlier wording proposed keeping these values; explicit approval for deployment remains required. |

Current access discovery found no Supabase tools in the active tool set.
Supabase connection discovery reports the integration not installed/connected;
it was offered earlier and has not subsequently been confirmed connected.
The checked local configuration has only a publishable application key, no
configured SUPABASE_ACCESS_TOKEN, SUPABASE_DB_URL, DATABASE_URL or PG connection
variables. psql, pg_dump and supabase are not on PATH. The configured local MCP
server is `cineapp-filesystem`, not a database connection. These are findings
about checked access paths, not a claim that no credentials exist anywhere.

No passwords, JWTs, database URLs containing credentials or service_role keys
were requested, extracted from Android or included in this report. A successful
HTTPS connection is not accepted as database administration authorization.

## 2. Workspace artifacts inspected

- `agent-review/PLAN.md`
- `agent-review/reports/T06_BACKEND_CONTRACT.md` — approved Revision 4, 1,299 lines
- `agent-review/reports/T06B_REVIEW.md` — STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION
- `agent-review/reports/T06B_BACKEND_REPORT.md`
- `agent-review/reports/T06B_SUPABASE_DEPLOYMENT_AND_BOOKING_REPORT.md`
- `backend/verification/inspect_t06_catalog_readonly.sql` — prepared, not executed
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql` — 754 lines
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql` — 44 lines

Forward migration SHA-256 remains:
`7d2daf8f917a1c5955485ffd7dc6ee9f0e2f9f66902581a697e3fa4f5ec658ef`.
It contains its own BEGIN at line 18 and COMMIT at line 754. Reading that COMMIT
statement is **not** evidence that it ran. No approved contract, migration,
existing report or Android file was edited in this task.

## 3. Actual PostgreSQL inspection and final function state

| Requested inspection | Current result |
| --- | --- |
| PostgreSQL version, database, current schema/search_path | NOT RUN — database access unavailable. |
| Tables/views, columns, CHECKs, FK relationships, indexes | NOT RUN against the actual target. Reference/static compatibility is not live compatibility. |
| bookings/items, seat allocations, prices and inventory | NOT RUN; existing transactional data and stale allocations have not been inspected. |
| Extensions, auth.uid and UUID generation | NOT RUN; do not assume an extension must be installed without checking existing built-ins. |
| RLS, table grants, function EXECUTE ACLs and inherited privileges | NOT RUN; public catalog visibility does not prove these controls. |
| Function owners, SECURITY DEFINER, search_path, overloads | NOT RUN; no pg_proc results or definitions were exported. |
| Triggers, pg_depend and conflicting definitions | NOT RUN; no permission to replace existing functions can be inferred. |
| Existing workers/cron/callers | Unknown; requires target inspection and Owner confirmation. |

All signatures below are **expected from the approved forward source**, not
observed deployed signatures:

| Expected function / argument names | Return type | Expected EXECUTE | Actual pg_proc existence / post-deploy result |
| --- | --- | --- | --- |
| public.hold_seats_and_create_booking(p_showtime_id uuid, p_seat_ids uuid[], p_client_request_id uuid) | jsonb | authenticated, service_role | UNKNOWN / NOT RUN |
| public.get_my_active_hold_seats(p_showtime_id uuid) | jsonb | authenticated, service_role | UNKNOWN / NOT RUN |
| public.get_booking_hold_status(p_booking_id uuid) | jsonb | authenticated, service_role | UNKNOWN / NOT RUN |
| public.release_seat_hold(p_booking_id uuid) | jsonb | authenticated, service_role | UNKNOWN / NOT RUN |
| public.expire_pending_bookings() | jsonb | service_role only | UNKNOWN / NOT RUN |

Source requires SECURITY DEFINER and search_path='' for each. PUBLIC/anon
EXECUTE is revoked on all five; authenticated is also revoked on cleanup.
CREATE OR REPLACE can preserve additional existing grants, so the written
REVOKE/GRANT list alone does not prove effective live privileges. Existing
owner/inheritance/extra ACLs require review, not a blanket privilege grant.

## 4. PGRST202 and PostgREST evidence

No new HTTP requests were made: repeating application-key probes would not
supply missing PostgreSQL metadata. The prior safe evidence file
`agent-review/reports/T06B_READONLY_HTTP_EVIDENCE.json` records observation at
**2026-10-24T12:45:14.634798+07:00**, using publishable key without user JWT:

| Historical probe | Recorded result |
| --- | --- |
| Public seat view / prices / showtimes | HTTP 200, limited samples. |
| OpenAPI | HTTP 401; no successful function inventory. |
| get_my_active_hold_seats GET with p_showtime_id | HTTP 404 / PGRST202. |
| get_booking_hold_status GET with p_booking_id | HTTP 404 / PGRST202. |
| hold/release signature-only GET probes with nil IDs | HTTP 404 / PGRST202; not valid POST booking/release attempts. |
| expire_pending_bookings | No recorded resolution check. |

These are historical observations, **not current post-deployment checks**.
The exact cause remains **UNDETERMINED** until catalog inspection. No claim is
made that a missing function has been proved. Inspect exact identities and all
same-name functions across schemas, argument names/types and overloads, then
exposure, effective privileges and cache state. A signature mismatch, wrong
schema, inaccessible function or stale cache must be distinguished from absence.
Do not reload the cache as a substitute for installing missing functions.

## 5. Compatibility and impact preflight

The approved static implementation is preserved. Source has no ALTER TABLE,
RLS disablement, Android table-write grants, new project creation or immediate
booking/seat data mutation outside function definitions. It creates/replaces
five RPCs and updates their ACLs in one migration transaction. Their later
execution can reclaim expired allocations or cancel pending bookings; existing
data and callers therefore matter even though no bookings are seeded by DDL.

Required live comparison remains blocked: public catalog/room/price tables,
showtime_seats composite keys/state-allocation CHECK/FKs, bookings ownership and
UNIQUE(user_id,client_request_id), booking_items relationships/price snapshots,
status/category values, triggers and function dependencies. Compare actual
column types/defaults and constraint definitions to the source before execution.
Existing same-signature functions, differing argument names/return types, or
unexpected dependent objects require an explicit replacement decision. No
concrete live incompatibility is asserted and no speculative SQL correction is
prepared without metadata.

READ COMMITTED must be confirmed for each mutation RPC's separate transaction.
Booking membership/showtime must remain immutable after creation and other
writers must cooperate with the seats-before-bookings protocol. The source
rechecks closure before booking locks, raises 55P03 on changes and requires a
fresh-transaction retry. Cleanup locks the whole composite seat batch before
all booking locks. Existing workers/finalizers must be checked against those
assumptions; do not weaken RLS/constraints to force a migration through.

## 6. Inventory, backup and recovery — prepared, not completed

The existing read-only inventory script can be run after secure access is
configured. Capture output privately; function bodies may contain sensitive
literals and must be reviewed/redacted before sharing. Supplement it in the
same authorized READ ONLY session for version/schema, same-name functions in
other schemas and dependencies (the current script inventories public functions):

```sql
SELECT version(), current_database(), current_schema(), current_schemas(true),
       current_user, current_setting('transaction_isolation');
SELECT n.nspname, p.oid::regprocedure, p.proargnames
FROM pg_proc p JOIN pg_namespace n ON n.oid=p.pronamespace
WHERE p.proname IN ('hold_seats_and_create_booking','get_my_active_hold_seats',
 'get_booking_hold_status','release_seat_hold','expire_pending_bookings');
SELECT pg_describe_object(d.classid,d.objid,d.objsubid) AS dependent,
       pg_describe_object(d.refclassid,d.refobjid,d.refobjsubid) AS referenced,
       d.deptype
FROM pg_depend d
WHERE (d.classid='pg_proc'::regclass AND d.objid IN (
 SELECT oid FROM pg_proc WHERE proname IN ('hold_seats_and_create_booking',
 'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')))
OR (d.refclassid='pg_proc'::regclass AND d.refobjid IN (
 SELECT oid FROM pg_proc WHERE proname IN ('hold_seats_and_create_booking',
 'get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings')));
```

No SQL above was executed. pg_depend is not a complete inventory of dynamic
SQL or external clients/workers; obtain the Owner/operator inventory as well.

Before deployment, export exact existing definitions, owners, ACLs and role
memberships; explicitly record absent identities as create targets. Store
private exports and a restorable snapshot outside tracked reports with access
restricted to the approved operator. A schema-only dump is **not** a complete
data backup. Record snapshot identifier/time/coverage and verified restoration
procedure appropriate to this actual project. No backup/snapshot was created
or recovery drill performed here; recovery readiness is NOT VERIFIED.

Rollback source has unconditional REVOKEs before DROP IF EXISTS and requires
all five forward signatures to exist. It is not absent/partial-install safe.
It drops RPCs, does not restore overwritten versions/ACLs and does not undo
bookings/items/seat allocations. Preserve replaced definitions/ACLs, stop affected
callers/workers and review restoration before execution. Do not run rollback
forwards or test it against an unapproved environment.

## 7. Exact conditional deployment and post-deploy procedure

**NOT EXECUTED; all identity, compatibility, backup and authorization gates must
pass first.** These example commands assume an already secured libpq service
`cineapp_t06_devtest`, verified to map to this exact project. No such service or
tooling is configured here. An authorized connected administration tool may
perform equivalent reviewed operations. Never put credentials in command logs.

```powershell
psql --dbname=service=cineapp_t06_devtest -X --set=ON_ERROR_STOP=1 --file=backend/verification/inspect_t06_catalog_readonly.sql --output=PRIVATE_INVENTORY_PATH
psql --dbname=service=cineapp_t06_devtest -X --set=ON_ERROR_STOP=1 --file=backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql
```

Do not execute until private output path, backup and recovery have been reviewed.
Execute **only** that forward file, already bracketed by BEGIN/COMMIT. Never
batch migrations/ or use db push that might include the rollback file. Capture
exit status, all SQL output, actual transaction completion and deployed source
hash. On error capture SQLSTATE/offending statement, inspect transaction state,
stop and verify rollback; a network disconnect near COMMIT is an unknown result
until reconciled by read-only catalog checks. No execution error/SQLSTATE or
COMMIT result exists in this turn because execution was never started.

After commit re-inventory all five identities, definitions, owners, definer/
search_path settings and effective privileges including PUBLIC and inheritance.
Verify anon cannot execute protected functions, authenticated has the four user
RPCs and no cleanup, service_role has intended scheduler access. Inspect stale
extra ACLs before accepting deployment. Recheck PostgREST exposure/signatures.
If catalog and privileges are correct but cache stale, an explicitly authorized
`NOTIFY pgrst, 'reload schema'` may be performed; no notification is sent here.

Resolution checks must remain non-mutating: use approved read-only functions,
safe GET/metadata requests and catalog privilege predicates. Do not invoke hold,
release or cleanup via POST, including with a supposed test booking or in a
rollback-only transaction. Do not create users/fixtures or run concurrency tests.
Record actual HTTP role/method/code and distinguish unresolved signatures from
expected auth/domain errors. Only after these checks pass may the report state
RPC_DEPLOYED_PENDING_ANDROID_VERIFICATION; that verdict is not currently valid.

## 8. Owner handover and exact next actions

Current blocking items:

1. Connect Supabase for this project, or configure a secure legitimate database
   connection outside source/Markdown, with catalog read access first. Installation
   or a publishable key alone does not supply PostgreSQL administration access.
2. Confirm project `otlhrzwjssuciyvetwwl` is the intended authorized dev/test
   target, and disclose whether production traffic/customer data or background
   workers may be affected. Provide the legitimate operator/role scope.
3. Explicitly authorize the exact forward file for that project and approve
   TTL 600s, max seats 8, one-active disabled, cutoff at starts_at/sales_close_at
   and existing sales-window constraints. Source approval alone is insufficient.
4. Complete actual metadata comparison, existing-definition/ACL preservation,
   snapshot and recovery validation before running the conditional command.

Suggested authorization wording, **not an approval already received**:
“I confirm otlhrzwjssuciyvetwwl is the authorized CineApp dev/test target with
[traffic/customer-data/worker status]. I authorize only the reviewed forward
migration 20261023_001_t06_seat_hold_and_booking_rpcs.sql and safe catalog/
permission/RPC-resolution checks, with TTL 600s, max seats 8, one-active disabled
and cutoff at starts_at/sales_close_at including sales-window constraints.
No booking/hold/release/fixture/payment writes or Emulator testing are delegated.”

**Owner must not begin the Emulator booking smoke test on this report's status.**
After a later report records RPC_DEPLOYED_PENDING_ANDROID_VERIFICATION and the
Owner separately selects permitted test account/showtime/seats, the Owner may:
sign in, choose a currently valid future open-sale showtime and available seats,
press booking, confirm a real PENDING_PAYMENT ID/amount/countdown, then explicitly
cancel and confirm release. Revalidate the showtime at test time; the earlier
13:15 shortlist is historical, not a reserved or currently guaranteed fixture.
If PGRST202 remains, stop rather than clear intent storage or fake booking
success. Do not test payment, ticket issuance or Task 4 on behalf of the Owner.

Only file created/modified in this turn:
`agent-review/reports/T06B_SUPABASE_DEPLOYMENT_REPORT.md`.
All pre-existing source/report/migration changes remain untouched.

**DEPLOYMENT_BLOCKED_BY_DATABASE_ACCESS. RUNTIME_NOT_TESTED.**
