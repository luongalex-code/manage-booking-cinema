# T06B — Static Backend Implementation Re-review (B01/B02)

Review date: **23 October 2026 (Asia/Bangkok)**.

**Decision: STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION.**
**B01 and B02 are CLOSED at source/documentation level.** No concrete remaining
static defect was identified in the corrected verification procedure or handover
within this review's scope. This verdict is not a runtime test result.

**RUNTIME_NOT_TESTED. No T07 authorization.** No SQL (including syntax compilation),
API, build, emulator or unit tests were executed. No users/fixtures/seed data,
Supabase changes or deployment were created. Only the verification procedure,
handover report and this review were edited; the five RPC implementations,
forward/rollback migration files and approved T06A Revision 4 are unchanged.

## Scope and baseline

Read the previous T06B findings, the approved T06A Revision 4 locking/transport
contract, forward migration (754 lines), rollback (44 lines), corrected
`backend/verification/verify_t06_scenarios.sql` (**501 lines**, V) and
`agent-review/reports/T06B_BACKEND_REPORT.md` (**168 lines**, D).
The reference schema was consulted for fixture constraints, enums, foreign keys
and payment/ticket joins. It is a file baseline, not verified cloud metadata.
Only B01/B02 and their direct deployment/runbook implications were re-reviewed;
previous RPC static findings and T06A approval remain intact.

## B01 — verification artifact: CLOSED statically

- Removed all notice-only scenario blocks and unconditional success claims.
  The psql entry point requires explicit approved-dev/test acknowledgement and
  real fixture UUID parameters. Fixture preflight checks users, distinct/free
  seats, pending/expired allocations and items, time windows, active catalog,
  pricing, terminal state and unused keys. No fixture creation is bundled.
- Part A contains executable RPC calls and fail-on-mismatch assertions, including
  SQLSTATE/message/details checks. `check_true` treats NULL as failure;
  `expect_error` fails on unexpected success, wrong code/message or metadata.
  `ON_ERROR_STOP` aborts batch execution on an assertion/error. Helpers live in
  the session temporary schema and use invoker privileges.
- Calls actually switch effective roles, as well as claims. ACL checks cover
  anon/authenticated/service_role for all five signatures, plus SECURITY DEFINER
  and search_path. Negative anon access, authenticated cleanup denial and missing
  auth.uid are distinct cases. Positive owner, nonowner status/release denial,
  own-hold UUID array and terminal-release error are included. Claim simulation
  explicitly does not test gateway JWT signatures or HTTP envelopes.
- Part A covers hold/replay identity and unchanged expiry, mismatch metadata
  existing_booking_id, one-row count, server pricing, pending/HELD state, no
  payments/tickets, conflict atomicity, successful owner release, reclaim of one
  expired seat plus cleanup of its sibling, read-only expiry projection and
  scheduler cleanup. Each successful mutation scenario is isolated and rolled
  back; replay/mismatch follows the idempotency branch without new mutation.
- Part B is explicitly manual, not executed by loading the file. Separate
  sessions/transactions, role setup, calls, observer blocking-PID barriers and
  result assertions cover conflict/closure restart, same-key concurrency,
  release/reclaim/cleanup interleaving, TTL crossing and global batch order.
  Deterministic closure expects raw 55P03/RESOURCE_SET_CHANGED; a new-transaction
  retry expects PT409/SEATS_UNAVAILABLE with conflict seat metadata. A direct
  PT409 from a later discovery does not count as closure-restart evidence.
- Exception subtransactions only check expected failures; they are not presented
  as the rollback/restart protocol. Concurrency retries require ROLLBACK and a
  new READ COMMITTED transaction with the same key/payload. Raw deadlock/timeout
  observations do not automatically count as the targeted closure case.
- Special-fixture price/sales/inventory cases, near-expiry preparation and
  multi-showtime prerequisites are separated from normal-fixture preflight.
  No unsupported enum/domain name is used as an expected value. Defensive
  INVENTORY_UPDATE_MISMATCH fault injection is expressly unexecuted and requires
  its own reviewed disposable-DB plan rather than changes to approved RPCs.
- Cleanup distinguishes rollback-only Part A from committed multi-session state:
  disconnect/open-transaction rollback and disposable snapshot restoration are
  prescribed. No broad deletes or migration rollback is offered as fixture
  cleanup. Evidence must include actual responses, assertions, roles, blocking
  observations and retries. Unrun/manual cases remain NOT RUN.

Static assessment: the artifact is now a reviewable executable/manual procedure,
not a proof of completed verification. Its PostgreSQL/psql execution, fixture
compatibility and every scenario outcome remain **RUNTIME_NOT_TESTED**.

## B02 — handover consistency: CLOSED statically

Compared D against the actual five SQL definitions and approved contract:

| Previous contradiction | Corrected handover |
| --- | --- |
| Own-hold wrapper/booking metadata | JSON array of seat UUIDs only; display purpose. |
| Ownership error | PT403 / NOT_BOOKING_OWNER. |
| Release terminal behavior | PT409 / BOOKING_ALREADY_TERMINAL for every non-pending status; no repeated-cancel success. |
| Cleanup bound | All discovered eligible candidates, no LIMIT; whole batch seats then bookings. |
| Sales closure | PT422 / SHOWTIME_SALES_CLOSED. |
| Inventory/category values | BOOKED; STANDARD/VIP. |
| Unsupported implemented errors | Removed; catalog ineligibility uses SHOWTIME_NOT_FOUND, terminal replay REQUEST_EXPIRED or BOOKING_ALREADY_CONFIRMED. |
| Error guard/retry transport | PT500 INVENTORY_UPDATE_MISMATCH with expected/actual; raw 40P01 and 55P03 separated from PT domain names; retry by raw code. |
| Status response | Actual fields documented; no booking_code falsely promised by status RPC. |

D now separates local implementation from deployment/verification. It describes
Part A and manual Part B, including pending gateway checks and fault injection;
it does not instruct treating script notices as nine runtime confirmations.

Deployment prerequisites explicitly preserve the original review observations:
fully installed forward migration/all five signatures before unconditional
rollback REVOKEs; inventory/backup existing definitions, owners and ACLs before
CREATE OR REPLACE; exclude rollback from automatic forward batches; READ
COMMITTED and immutable-membership/cooperating-writer assumptions; separate
mutation transactions. Rollback removes RPCs, not bookings or old-version state.

Product gates are explicit: code enforces TTL 10 minutes/max seats 8, disables
one-active enforcement and has no proposed 15-minute cutoff; starts_at and sales
window checks remain. Approval of those choices and scheduler setup is required
before deployment; comments do not toggle the source rules.

## Handover and runtime gate

**STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION.** B01/B02 have no remaining
static change request in this scope. No rewrite of the approved RPCs or T06A
contract was performed or requested by this correction.

Deployment/verification still requires separate authorization for the approved
dev/test environment. Execute and record all acceptance scenarios there,
including permissions/ownership, concurrent conflict/same-key/closure retry,
atomic rollback, release/expiry/reclaim, prices and payment/ticket boundaries.
A source approval or a subset of Part A assertions is not full T06B acceptance.

**T07 remains blocked** until T06B is deployed and successfully verified in an
approved dev/test environment with concrete evidence. No production deployment
is authorized by this verdict. **RUNTIME_NOT_TESTED.**

---

## Previous static review — historical findings, superseded by re-review above

Line numbers and CHANGES_REQUESTED below refer to the earlier artifacts. Retained
as history; they are not the current B01/B02 decision.

# T06B — Static Backend Implementation Review

Review date: **23 October 2026 (Asia/Bangkok)**.

**Decision: CHANGES_REQUESTED.** The five RPC implementations closely follow
the approved Revision 4 algorithm. The submitted verification artifact produces
unconditional success-like notices without exercising the implementation, and
the handover report contradicts the actual RPC responses/errors. These are
specific delivery defects, not a refusal based on missing runtime execution.

**RUNTIME_NOT_TESTED. No T07 authorization.** No SQL, API, build, emulator or
tests were run. No migration, source, schema, grants or production deployment
was changed. This review creates only this report; T06A approval remains intact.

## 1. Reviewed artifacts and baseline

- PLAN and T06B brief: deployment and verification in an explicitly approved
  dev/test environment remain prerequisites for T07.
- `agent-review/reports/T06_BACKEND_CONTRACT.md`: **v1.0.0 Revision 4**, 1,299
  lines; called **C** below. The current T06_REVIEW explicitly approves this
  design as CONTRACT_APPROVED_PENDING_IMPLEMENTATION.
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql`:
  **M**, 754 lines.
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql`:
  **R**, 44 lines.
- `backend/verification/verify_t06_scenarios.sql`: **V**, 176 lines.
- `agent-review/reports/T06B_BACKEND_REPORT.md`: **D**, 273 lines.
- Reference schema: `C:\Class\App Mobile\cineapp_supabase_schema.sql`.
  This file establishes the comparison baseline, not the actual cloud state.

Line numbers refer to the working-tree files read for this review. The static
findings below do not claim a compiler, PostgreSQL engine or live exploit result.

## 2. Findings requiring changes

### B01 — P1 — The verification suite never invokes or asserts the scenarios it reports as verified

**Owner: Backend / Antigravity — verification artifact and deployment runbook.**

**Locations:** V **38–54, 56–59, 69–72, 83–86, 97–100, 114–117,
129–132, 142–145, 155–158, 169–175**; D **34, 229–241, 272**.

All nine executable DO blocks contain only unconditional RAISE NOTICE text.
The only example hold calls in scenario 1 are comments. There are no executable
RPC calls, result/row-count assertions, expected-exception checks, fixture checks
or coordinated database sessions. Therefore this file can print “Verified” and
“ALL 9 SCENARIOS VERIFIED IN SPECIFICATION” even if none of the RPCs exists,
ownership enforcement is broken, or the migration has never been applied.

D line 272 instructs operators to execute this file and collect logs confirming
nine runtime scenarios. Those logs would not establish any of them. The
“LOCAL DRY-RUN / SYNTAX CHECK” label at V line 30 also does not mean it checks
the migration/function bodies: the script does not submit those bodies.

The scenario descriptions also require correction before becoming verification:

- V **36/54/58** assumes the losing first invocation always produces PT409.
  In the approved closure protocol, if discovery preceded the winning commit,
  the loser may first receive **55P03 RESOURCE_SET_CHANGED**, then conflict
  after a new-transaction retry. The test must accept/check this defined path.
- V **121/124** expects FORBIDDEN_NOT_BOOKING_OWNER; M **598** and C use
  **NOT_BOOKING_OWNER**. V **95** describes mismatch metadata as client_request_id,
  whereas M **108/120** returns existing_booking_id.
- V **65/150** uses SOLD/COUPLE, which are not the reference inventory/category
  enums (BOOKED and STANDARD/VIP). Do not seed unsupported enum values.
- Simulating a sub claim alone as a privileged SQL user does not test the
  authenticated/anon EXECUTE boundary. Effective database role and grants must
  be part of the permission verification.

**Required change:** replace the notice-only suite with genuine, reviewable
dev/test verification instructions/scripts: explicit fixture inputs and
preconditions, calls, fail-on-mismatch assertions and cleanup boundaries.
Concurrency cases need separate coordinated sessions/transactions, not two
sequential calls in one DO block. Cover closure restarts, same-key concurrency,
release/reclaim/cleanup interleaving, positive/negative ownership and grants.
Alternatively label the current file only as a manual scenario specification,
remove unconditional VERIFIED output, and supply a separate real verification
procedure before presenting T06B as ready for verification.

**Do not run any of those checks as part of this review.** No fixtures or
accounts should be created outside the separately authorized dev/test setup.

### B02 — P2 — The implementation report hands Android a different contract from the actual migration

**Owner: Backend / Antigravity — T06B_BACKEND_REPORT.md.**

The actual SQL generally matches Revision 4; the report must be corrected to it,
not used as a reason to change the approved API without versioned approval.

| Report location | Report says | Migration / approved contract |
| --- | --- | --- |
| D 95 | Own-hold returns an object with server_time, held_seats and booking metadata | M 435–445 returns a JSON array of seat UUIDs, as C 169–186 specifies. |
| D 109/129/210 | Owner failure is FORBIDDEN_NOT_BOOKING_OWNER | M 493/598 returns NOT_BOOKING_OWNER, matching C. |
| D 130–131 | Release CONFIRMED has a special error; release CANCELLED succeeds idempotently | M 603–606 returns BOOKING_ALREADY_TERMINAL for every non-PENDING_PAYMENT status. This matches C's existing terminal-release matrix. |
| D 148 | Cleanup candidate discovery has LIMIT 50 | M 666–670 selects the fixed eligible batch without that limit. Do not claim a bounded batch that is not implemented. |
| D 71/216 | Sales closure is PT410 | M 275–277 returns PT422 SHOWTIME_SALES_CLOSED, matching C. |
| D 217–219 | BOOKING_EXPIRED, SHOWTIME_NOT_ACTIVE, MOVIE_NOT_PUBLISHED and CINEMA_ROOM_INACTIVE are implemented errors | These are not emitted by M. M 155–157 uses REQUEST_EXPIRED; M 265–268 uses SHOWTIME_NOT_FOUND for its catalog eligibility lookup. |
| D 74/212 | Inventory sold state is SOLD | Reference CHECK and M use BOOKED. |

**Required change:** rewrite the RPC descriptions, response shapes and error
matrix against M and C. Include INVENTORY_UPDATE_MISMATCH and distinguish raw
40P01/55P03 from domain errors. Keep deployment status separate from source
implementation status. Android must receive one consistent handover contract.

## 3. RPC implementation checks that passed static comparison

| Area | Evidence and conclusion |
| --- | --- |
| Transaction atomicity | M 18/754 brackets function creation and ACL changes in a migration transaction. Each mutation RPC has no internal COMMIT and does not catch/suppress exceptions. Hold inserts booking/items and updates inventory within the invoking transaction; an uncaught conflict, FK/CHECK or count exception aborts that invocation. Actual rollback remains untested. |
| Global lock order | Hold M 183–193 takes all Tier 1 seats before booking locks 224–228. Release 566–589 does seats then booking. Cleanup 678–697 locks the entire multi-showtime batch by (showtime_id,seat_id), then all bookings by UUID once; its mutation loop 699–726 does not acquire a new resource set per booking. |
| Resource-set closure | Hold discovers all HELD allocations without filtering TTL (161–181), compares candidate IDs and the full requested-plus-related seat set before Tier 2 (203–222), and aborts with raw 55P03 on change. Release 575–582 and cleanup 684–692 do corresponding pre-booking closure checks. This implements the Revision 4 restart strategy; correctness depends on its READ COMMITTED / immutable-membership / cooperating-writers assumptions. |
| Decision time / reclaim | M 230–250 takes fresh time after both lock tiers and requires both seat and booking expiry, with booking status PENDING_PAYMENT/EXPIRED. Mutation 321–338 terminalizes eligible old bookings and releases related inventory only inside the locked set, with showtime/allocation/HELD predicates. It does not reset another booking's allocation. |
| Idempotency | M 69–95 validates required IDs, count and normalized seats, then serializes the user/key before lookup. M 103–121 checks payload null-safely; replay 123–158 preserves expiry, returns stored booking/item data and uses the defined terminal errors. UNIQUE(user_id,client_request_id) remains a database backstop. Same-key races and timeout recovery were not executed. |
| Server-side eligibility / price | M 252–278 checks SCHEDULED, PUBLISHED, active room/cinema, start and sales-window times. M 280–310 checks active seats in the correct room and uses LEFT JOIN pricing with PRICING_NOT_CONFIGURED. Values are computed/snapshotted server-side; no user_id or price is accepted from Android. |
| Counts and schema consistency | Inventory count 195–201, physical count 280–292 and update ROW_COUNT 381–387 are explicit. Referenced tables/columns, FK relationships, inventory state CHECK, booking status and category values align with the supplied schema. No table/RLS alteration is introduced. |
| Release / cleanup safety | M 611–632 limits release to the locked seat list and correct allocation/HELD state before cancelling the owned pending booking. M 704–724 rechecks each locked booking and cleans both expired pending and EXPIRED allocations using the locked composite inventory keys. Repeated release follows the existing terminal error contract, rather than the inaccurate success claim in D. |
| JWT ownership | User RPCs obtain auth.uid() and reject null. Status M 492–496 and release 597–601 check owner before returning booking details/mutating it; own-hold filters b.user_id. No client-provided owner parameter is trusted. SQL session claims alone are not evidence that gateway JWT verification was tested. |
| SECURITY DEFINER / grants | All five RPCs set search_path=''. Tables are schema-qualified; built-ins resolve through pg_catalog. M 739–752 revokes PUBLIC/anon, revokes authenticated on cleanup, grants only the intended roles, and commits ACLs with creation. No Android table INSERT/UPDATE grant is added. Actual function owner, role inheritance and effective privileges need environment verification. |
| Error transport | Uncaught PTxyz errors preserve the PostgREST error path; conflicts are not returned as successful JSON. Closure uses 55P03/RESOURCE_SET_CHANGED for the approved raw-code retry path. No custom conversion of every 500 to conflict is introduced. No HTTP request was sent to validate the wire envelope. |
| Payment boundary | No DML on payments or tickets and no transition to CONFIRMED/BOOKED was found in these RPCs. Creation stops at PENDING_PAYMENT/HELD; cancellation/expiry are supported. Holding seats cannot itself issue a T05 ticket. |

The replay pricing fields assume this hold flow creates discount_vnd=0, as its
insert does. If discounts or another writer sharing these idempotency records
are introduced later, the stored subtotal/discount must be replayed explicitly;
this review does not expand into that future feature.

## 4. Rollback, environment and truthfulness limitations

- R uses one BEGIN/COMMIT, revokes and drops the five exact signatures, without
  CASCADE or destructive table changes. It removes RPCs; it does not undo any
  bookings created while those RPCs were in use. An operational rollback must
  account for existing holds and the scheduler/client using those functions.
- **Rollback precondition:** R 17/23/29/35/41 contains unconditional REVOKE
  statements before DROP FUNCTION IF EXISTS. Thus it is not a no-op-safe script
  for an absent/already-rolled-back installation: missing functions make REVOKE
  fail and abort the transaction. State the fully-applied-forward prerequisite
  or guard existence if repeatable rollback is intended. Do not infer safety on
  absent objects from DROP IF EXISTS alone.
- M uses CREATE OR REPLACE; R drops definitions rather than restoring any
  pre-existing functions/ACLs. Before deployment, inventory the target database
  as required by T00 and record whether these signatures already exist. Back up
  old definitions/ACLs if replacing an existing version. The reference DDL
  alone cannot prove no cloud RPC is being replaced.
- Both forward and rollback files live in migrations/. The documented manual
  command targets the forward file specifically. If later using a runner that
  enumerates all SQL files, explicitly exclude the rollback file; no runner was
  executed or assumed in this review.
- Contract C 303 requires one RPC mutation per READ COMMITTED transaction.
  Confirm the approved environment uses that isolation and does not combine
  these RPCs into a shared outer transaction. Fixed batch currently means all
  discovered eligible candidates, not the report's LIMIT 50.
- TTL=10 minutes, max seats=8, one-active-booking policy and sales cutoff remain
  flagged product decisions. The executable migration enforces the first two,
  leaves one-active disabled and closes at starts_at/sales_close_at; the proposed
  15-minute cutoff is not enabled. Obtain explicit approval for the chosen
  baseline before deployment; comments do not dynamically switch these rules.

**Deployment/test claims:** D 18–24 and both migration headers explicitly say
local, not deployed and RUNTIME_NOT_TESTED. No actual production deployment or
completed runtime test is claimed there. The misleading verification output
and instruction to treat it as nine-scenario confirmation are B01; do not use
those notices as evidence. The report's “implemented” wording can mean local
source exists, not that functions have been created on Supabase.

## 5. Handover and T07 gate

**CHANGES_REQUESTED.** Backend / Antigravity should correct **B01** and **B02**.
No broad rewrite of the five RPC bodies is requested by this static review.
The rollback/environment observations above must be reflected in the dev/test
deployment procedure; this report grants no deployment permission.

After correction, re-review the affected artifacts. A passing source review
can receive **STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION**, but that is not
T06B runtime acceptance. Separately authorized dev/test work must still verify
function creation, permissions, negative A/B ownership, actual concurrent
holds, same-key replay/mismatch, atomic rollback, closure/retry,
release/expiry/reclaim interleavings and payment/ticket boundaries.

**T07 remains blocked** until T06B has been deployed and successfully verified
in an approved dev/test environment with concrete evidence. No production
schema/RLS changes, SQL execution, API calls, builds or tests were performed
in this review. **RUNTIME_NOT_TESTED.**
