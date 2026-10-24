# T06B — Backend implementation handover (B01/B02 corrected)

Updated: **23 October 2026 (Asia/Bangkok)**.
Baseline: approved **T06A v1.0.0 Revision 4** in
`T06_BACKEND_CONTRACT.md`, `T06_ANDROID_INTEGRATION.md` and `T06_REVIEW.md`.

**RUNTIME_NOT_TESTED.** Implementation means local SQL source exists. No migration
or verification SQL was executed in this correction; no Supabase deployment,
API calls, fixtures/users/seed data, build, emulator or unit tests were performed.
Five RPC bodies, forward/rollback migration files and T06A contract are unchanged.
This handover does not certify function creation, cloud ACLs or runtime behavior.

## Delivery artifacts

| File | Purpose / current status |
| --- | --- |
| `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql` | Forward migration source: five functions and ACL changes in BEGIN/COMMIT; not deployed by this task. |
| `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql` | Removes five exact RPC signatures; not a data rollback or restoration of replaced definitions. Not executed. |
| `backend/verification/verify_t06_scenarios.sql` | Parameterized psql procedure: executable rollback-only assertions in Part A, separate manual multi-session procedures in Part B. Prepared, NOT RUN. |
| `agent-review/reports/T06B_REVIEW.md` | Static review verdict and remaining runtime gate; source approval is distinct from runtime acceptance. |

## Actual RPC interface and behavior

All five functions return JSONB, use SECURITY DEFINER and SET search_path=''.
Objects are schema-qualified. User identity comes from auth.uid(), never a client
user_id or client price. Method/path/DTO baseline remains the approved contract.

| RPC / baseline method | Actual response and rules |
| --- | --- |
| `hold_seats_and_create_booking(UUID,UUID[],UUID)` / POST | JSON object with booking_id, booking_code, showtime_id, status, currency, subtotal_vnd, discount_vnd, total_vnd, expires_at, server_time, hold_duration_seconds, seats and idempotent_replayed. seats contains seat_id/seat_code/seat_category/unit_price_vnd. Creation stops at PENDING_PAYMENT and HELD; no second create_booking step. |
| `get_my_active_hold_seats(UUID)` / POST | **JSON array of seat UUIDs**, e.g. `["<seat-uuid>"]` or `[]`. Filters current user's pending bookings and HELD inventory with unexpired seat TTL. No object wrapper, server_time or booking metadata. Only for seat display with GET seat_availability, never intent recovery. |
| `get_booking_hold_status(UUID)` / GET | Read-only JSON object: booking_id, showtime_id, status, is_expired, server_time, expires_at, remaining_seconds, currency, total_vnd, seats. **No booking_code field** in this response. Projects expired pending booking as EXPIRED; does not physically clean inventory. Owner check precedes details. |
| `release_seat_hold(UUID)` / POST | Owner pending booking only; returns success, booking_id, released_seat_count, message. Every non-PENDING_PAYMENT status, including CANCELLED, CONFIRMED and EXPIRED, raises **PT409 BOOKING_ALREADY_TERMINAL**. Repeated release does not return success. Status/recovery must resolve uncertain cancellation. |
| `expire_pending_bookings()` / POST, scheduler only | Fixed batch includes all discovered eligible bookings; **no LIMIT**. Pending expired and EXPIRED still holding inventory are covered. Returns success, expired_bookings_count, released_seats_count, executed_at. Only newly transitioned pending bookings increment expired_bookings_count. |

Hold validates IDs/count/duplicates, takes advisory transaction lock on user/key,
checks stored payload null-safely, then replays without extending expiry. Replay
of CONFIRMED raises PT409 BOOKING_ALREADY_CONFIRMED; expired/cancelled/other
terminal replay raises PT410 REQUEST_EXPIRED. Both carry booking_id. Payload
mismatch carries **existing_booking_id** (not client_request_id).

Hold discovers **all HELD allocations on requested seats, without a TTL filter**,
then all their related HELD seats. It locks the complete seat set before booking
locks; closure compares candidate IDs and seat set before Tier 2. Release has
its own allocation-set recheck. Cleanup discovers the entire fixed batch, locks
all `(showtime_id, seat_id)` in increasing order, rechecks closure, then locks all
candidate bookings by UUID before its mutation loop. New candidates outside the
fixed batch wait for the next invocation. No seats are added after booking locks.

A closure change raises **raw 55P03 / RESOURCE_SET_CHANGED**, which must escape
the RPC and roll back the invocation. Retry requires a **new transaction** and
fresh discovery. Do not catch and retry inside a transaction retaining locks.
Decision time is captured after both lock tiers. Reclaim requires seat expiry
and booking expiry to have passed and booking status PENDING_PAYMENT/EXPIRED.
Release/reclaim/cleanup UPDATE only locked inventory, matching showtime,
allocation_booking_id and state HELD. Another booking's allocation is preserved.

Server eligibility checks SCHEDULED, movie PUBLISHED, active room/cinema and
sales/start times; catalog ineligibility maps to SHOWTIME_NOT_FOUND. Seats must
be active in the correct room; server prices are snapshotted from showtime_prices.
Inventory, physical-seat and affected-row counts have explicit guards. The
reference inventory state is **BOOKED**, categories **STANDARD/VIP**.

## Error transport matching the migration

Domain failures raise PTxyz: PostgREST code is SQLSTATE, message is the domain
name, hint is display text, details is a JSON **string** when present. They are
not HTTP 200 business failures. Gateway/UUID-cast errors can have other shapes;
clients keep the approved fallback. SQL-only checks do not prove HTTP envelopes.

| SQLSTATE / expected HTTP | Actual message | Relevant details / behavior |
| --- | --- | --- |
| PT400 / 400 | INVALID_SHOWTIME, INVALID_IDEMPOTENCY_KEY | Null required identifiers. |
| PT400 / 400 | INVALID_SEAT_COUNT | provided_count; migration enforces 1–8. |
| PT400 / 400 | DUPLICATE_SEATS_REQUESTED | Repeated seat IDs. |
| PT401 / 401 | AUTH_REQUIRED | auth.uid() null inside a user RPC. Missing gateway JWT may be rejected earlier. |
| PT403 / 403 | **NOT_BOOKING_OWNER** | booking_id; status/release for another user. |
| PT404 / 404 | SHOWTIME_NOT_FOUND | showtime_id; absent/ineligible catalog lookup. |
| PT404 / 404 | BOOKING_NOT_FOUND | Missing/null booking ID, metadata when provided by branch. |
| PT409 / 409 | SEATS_UNAVAILABLE | conflict_seat_ids; HELD not eligible for reclaim, BOOKED or BLOCKED. |
| PT409 / 409 | IDEMPOTENCY_PAYLOAD_MISMATCH | **existing_booking_id**. |
| PT409 / 409 | BOOKING_ALREADY_CONFIRMED | booking_id; **hold replay**, not a special release branch. |
| PT409 / 409 | BOOKING_ALREADY_TERMINAL | status; release of any non-pending booking. |
| PT410 / 410 | **REQUEST_EXPIRED** | booking_id; hold replay expired/cancelled/other terminal. |
| **PT422 / 422** | **SHOWTIME_SALES_CLOSED** | starts_at; outside sales window or past start. |
| PT422 / 422 | INVALID_SEATS | Requested/found inventory or valid physical counts. |
| PT422 / 422 | PRICING_NOT_CONFIGURED | seat_id, seat_category. |
| **PT500 / 500** | **INVENTORY_UPDATE_MISMATCH** | expected, actual; defensive affected-row count guard, not automatically retryable. |
| **40P01 / 500, raw** | PostgreSQL deadlock message | Retry by raw code; no domain DEADLOCK_DETECTED translation. |
| **55P03 / 500, raw** | Lock-not-available/timeout text **or RESOURCE_SET_CHANGED** | Retry by raw code, not message. Resource-set restart is not a PT domain error. |

No separate implemented errors for individual movie/room/cinema eligibility are
claimed. One-active-booking is not enforced; no implemented ACTIVE_BOOKING_EXISTS
branch is claimed. The approved callback/error DTO is unchanged. Do not retry
every HTTP 500. Hold retry preserves original client_request_id/showtime_id/seat_ids
for at most three retries after 50/150/300ms; release retains booking_id, scheduler
retries entire invocation at most three times then defers to a later tick.

## Verification procedure and evidence still required

`verify_t06_scenarios.sql` has no unconditional pass notices. **All scenarios
remain RUNTIME_NOT_TESTED in this delivery.**

- **Part A, executable psql:** explicit fixture parameters, role/claim setup,
  fixture preflight, SQLSTATE/message/details assertions, ACL/search_path checks,
  owner/nonowner checks, own-hold array, terminal release, hold/replay/mismatch,
  conflict atomicity, positive release, expired reclaim, read-only status,
  scheduler cleanup, server price and payment/ticket absence. Transactions roll
  back and unexpected results raise exceptions; ON_ERROR_STOP stops the script.
- **Part B, manual separate sessions:** exact role/call recipes and observer
  barriers for conflict/closure restart, same-key wait/replay/mismatch,
  release/reclaim/cleanup interleavings, TTL crossing and multi-showtime batch
  order. A sequential run is not concurrency evidence. Required special fixtures,
  queries and expected assertions are recorded in the script. Capture actual
  blocking PIDs, responses, SQLSTATE/details and fresh-transaction retries.
- Missing pricing/sales/inventory cases require separately approved fixture
  variants. The defensive affected-row mismatch is not claimed exercised;
  fault injection needs its own reviewed disposable-DB procedure. SQL claims
  simulate function identity, **not JWT signature validation**; actual gateway
  JWT/HTTP wire checks remain part of the later approved runtime phase.
- Part A successful calls are rolled back. Part B commits require snapshot
  restoration or separately approved manifest-scoped recovery. Disconnect/open
  transaction rollback, role reset and snapshot steps are documented. No test
  users or fixtures were created here. A script reaching its end does not prove
  unexecuted manual cases or all T06B acceptance criteria.

## Deployment prerequisites (future approved dev/test only)

1. Obtain explicit approval for the target dev/test environment, operator rights,
   fixture manifest and product baseline. **No deployment permission is granted
   by this report.** Record actual target schema and existing RPC signatures.
2. Before CREATE OR REPLACE, inspect/save each existing function definition,
   owner, ACLs and role inheritance/effective privileges. Revoke/grant may retain
   unrelated pre-existing grants; validate the resulting ACL, PUBLIC access and
   least-privilege owner. SET search_path='' alone does not prove owner safety.
   Back up replaced definitions/ACLs and a restorable target snapshot.
3. Forward-run only the exact forward migration path above. **Never include the
   rollback SQL file in an automatic forward-migration batch** that scans
   migrations/. Exclude it explicitly in any future runner configuration.
4. Confirm every mutation RPC has its own **READ COMMITTED** transaction and
   all writers preserve immutable booking membership/showtime. No combined outer
   transaction across several mutation RPCs; retries start fresh transactions.
5. Rollback script has unconditional REVOKEs: **forward migration must be fully
   installed**, all five signatures present and operator authorized. Otherwise
   REVOKE can abort before DROP IF EXISTS; it is not repeatable/no-op-safe.
   This task leaves rollback unchanged. It drops current RPCs, does not restore
   old versions/ACLs or undo bookings/items/allocations. Pause callers/scheduler
   and plan existing hold recovery and replacement-definition restoration.
6. Product approval is still required: source enforces **TTL 10 minutes** and
   **max seats 8**, leaves one-active-booking disabled, closes at starts_at and
   sales_open_at/sales_close_at. Proposed **15-minute cutoff is not enabled**.
   Decide/approve these exact choices before applying source; comments do not
   switch runtime rules. Cleanup strategy/cadence/rights also need approval;
   no cron job was configured here.
7. Apply only in the approved dev/test phase, verify creation/ACLs, then execute
   approved Part A and each Part B scenario with reviewed fixtures and cleanup.
   Retain migration logs, actual assertions and evidence; record NOT RUN for
   anything omitted. Resolve failures before runtime acceptance.

## Payment boundary and T07 gate

No payments/tickets DML or transition to CONFIRMED/BOOKED is implemented by the
five RPCs. Pending holds do not issue T05 tickets. Payment/provider/webhook/
finalization belongs to a separate payment task; T08 remains regression scope.

**No T07 authorization.** A static source verdict is not T06B runtime acceptance.
T07 stays blocked until deployed and successfully verified in an explicitly
approved dev/test environment with concrete evidence. **RUNTIME_NOT_TESTED.**
