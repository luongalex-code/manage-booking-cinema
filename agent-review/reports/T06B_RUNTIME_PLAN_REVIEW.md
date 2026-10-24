# T06B — Runtime Test Plan: Final Static Preflight

Review date: **24 October 2026 (Asia/Bangkok)**.

**Decision: CHANGES_REQUESTED.** Three concrete runbook issues remain. The
changes requested below concern `T06B_RUNTIME_TEST_PLAN.md`; no change to the
approved RPC implementation is requested.

**RUNTIME_NOT_TESTED. T07 remains blocked.** No SQL, migration, API, build or
test was executed. No fixtures were created, no remote Supabase connection was
made, and no deployment was performed. Only this review file was created.

## Scope and baseline

Compared the runtime plan (588 lines), backend handover (168 lines), latest
T06B static review, verification procedure (501 lines), forward migration
(754 lines), rollback (44 lines), approved T06A Revision 4 contract and reference
schema at `C:\Class\App Mobile\cineapp_supabase_schema.sql`.

Line numbers below refer to the reviewed working-tree files. A source review
does not verify target database metadata, SQL compilation, concurrency, ACLs or
JWT validation in a deployed environment.

## Changes required

### RP01 — P1 — Part B omits setup required in each live connection

**File:** `agent-review/reports/T06B_RUNTIME_TEST_PLAN.md`, lines **296–303,
325–338, 395–405**.
**Owner:** Antigravity / runtime-plan author.

Part A is launched with `psql ... -f` at lines 267–284. That process exits when
the file finishes. Its `pg_temp.as_user`, `pg_temp.hold`, assertion helpers and
`t06.*` session settings do not exist in the new H/C/O connections subsequently
opened for Part B. The runbook immediately calls these helpers without a
per-connection initialization step. Executing those snippets as documented
therefore fails before testing the RPC concurrency behavior.

The verification script already supplies the missing prerequisite at
`backend/verification/verify_t06_scenarios.sql` **294–309**: load setup in each
interactive connection with all fixture parameters and `run_checks=false`.
In particular, loading via `\i` must occur in the connection retained for the
scenario; a separate `psql -f` process cannot initialize it.

**Required correction:** insert that explicit session bootstrap, require distinct
backend PIDs, and document the authorized login's `SET ROLE` and inspection
permissions. `pg_read_all_stats` alone, mentioned in the plan at line 48, does
not confer those permissions. After snapshot restoration/reconnection, reload
setup against normal fixtures before preparing special variants. Preserve the
script's **403–407** and **443–449** instructions: normal preflight requires
long-lived holds and prices, so it must run before creating near-expiry or
missing-price variants. Do not weaken fixture assertions or extend RPC TTL.

### RP02 — P1 — Batch cleanup probe lacks the barrier that makes its result valid

**File:** `agent-review/reports/T06B_RUNTIME_TEST_PLAN.md`, lines **402–405**.
**Owner:** Antigravity / runtime-plan author.

The plan tells H to call cleanup and a third session to probe bookings with
`FOR UPDATE NOWAIT`. It does not first block cleanup on a later inventory key
and observe that Tier 1 wait. Without that barrier, a correct cleanup can already
have acquired all inventory locks and legitimately hold the booking locks when
the probe runs. The probe then fails, falsely suggesting a lock-order defect;
if cleanup has already committed, a successful probe proves nothing about order.

The verification script **427–439** contains the necessary procedure: a separate
transaction holds a later inventory key, the observer confirms cleanup is
waiting at Tier 1, and a third transaction locks both candidate bookings with
NOWAIT, checks that two rows were returned, then rolls back. Only afterward is
the blocker released and cleanup allowed to finish.

**Required correction:** carry that barrier and row-count check into the runbook,
or explicitly make those script lines the mandatory procedure. Replace the
unbounded conclusion at line 405 with the specific observation this test can
establish. One execution cannot prove that deadlocks never occur; Revision 4
**381–385** and the script **440–441** retain raw 40P01/55P03 whole-transaction
retry. For the adjacent TTL test, explicitly wait for **both** recorded booking
and inventory expiries, as required by script **415–417**, rather than only the
booking expiry stated at plan line 399.

### RP03 — P1 — PowerShell wire-test commands cannot reliably exercise/assert the intended cases

**File:** `agent-review/reports/T06B_RUNTIME_TEST_PLAN.md`, lines **438–489**;
related expectation at **527**.
**Owner:** Antigravity / runtime-plan author.

- The ownership request at **467** uses Bash-style `\"` inside a PowerShell
  double-quoted argument. Backslash does not escape a PowerShell quote. The
  resulting argument is not a reliable JSON body containing `p_booking_id`, so
  this can test malformed JSON rather than return `PT403 / NOT_BOOKING_OWNER`.
  Also, `curl` can resolve to `Invoke-WebRequest` in Windows PowerShell 5.1,
  whose parameters do not match the displayed curl commands.
- The commands do not capture response headers/status (`--include`, header dump
  or an equivalent status capture), although the acceptance criteria assert
  HTTP statuses and require wire/header evidence. The successful RPC baseline
  is HTTP **200**; matrix line **527** additionally permits **201**, which is
  neither specified by Revision 4 nor set by this migration.
- Case 3 at **454–460** supplies one malformed token and an invalid JSON body
  (`'{...}'`), but describes it as a tampered-or-expired-token test with the
  specific expected message `Invalid JWT signature`. That input does not
  exercise an actual expired, otherwise valid Supabase token. A malformed JWT
  can also be rejected for decoding/format reasons rather than signature failure.

**Required correction:** select an explicit PowerShell-compatible HTTP client
(for example `curl.exe`), construct valid JSON with the approved fixture values
and reliable native argument/file handling, and capture status plus body with
secrets redacted. Separate malformed/tampered and genuinely expired JWT cases;
use valid RPC bodies in both so JSON errors cannot substitute for auth evidence.
Assert the appropriate auth rejection without requiring the same message for
different token failures. Remove the unsupported 201 success alternative.

## Checks that remain consistent

| Area | Static assessment |
| --- | --- |
| Part A calls and errors | The executable procedure uses the five actual RPC signatures. Ownership is PT403/NOT_BOOKING_OWNER; terminal release is PT409/BOOKING_ALREADY_TERMINAL; missing price and sales closure are PT422. It asserts real response fields rather than the earlier illustrative API. Execution remains unverified. |
| Release/reclaim/cleanup | Script B3 distinguishes closure restart from retry: reclaim-first release retries to terminal EXPIRED; cleanup retries its batch rather than returning the release domain error. Allocation predicates preserve the new booking. Reverse ordering requires the documented pending expired fixture and differentiates CANCELLED from EXPIRED. Do not collapse these branches when revising the runbook. |
| Idempotency/concurrency | B1/B2 use separate transactions, observed blocking and fresh-transaction retries. Same-key replay preserves booking/expiry; mismatch uses existing_booking_id. Part A alone is explicitly insufficient concurrency evidence. |
| Fixtures/schema | UUID parameters come from an approved manifest, not fabricated constants. STANDARD/VIP, inventory states, positive BIGINT prices and created_at < expires_at match the reference schema. The >15-minute normal hold fixture requires separately authorized preparation; it is not a claim that the 10-minute RPC creates it. |
| Authentication/permissions | SQL role switching and simulated claims are explicitly distinguished from gateway JWT verification. No production target or implicit permission to run tests is granted. The per-operator capability gap is RP01. |
| Forward/rollback | The plan selects the exact forward file and excludes rollback from forward batches. It documents backup of replaced definitions/ACLs, all five signatures as rollback prerequisites, and that rollback removes functions without undoing booking data or restoring old definitions. |
| Projection versus mutation | Read-only status and seat_availability projections are separated from hold-time lazy reclaim and scheduler mutation. An AVAILABLE display for an expired hold is not evidence of physical cleanup. |
| Product/payment scope | The plan distinguishes implemented TTL 600 seconds/max 8 from proposed one-active booking and 15-minute cutoff. Actual sales-window checks remain implemented. Authorization must approve the exact source baseline; choosing a proposed different rule requires a separately reviewed change. No payment verification, CONFIRMED/BOOKED transition or ticket issuance is enabled here. |
| Claims of completion | The handover, latest static review and runtime plan retain pending runtime status. None supplies completed deployment/test evidence. This review does not reopen their closed implementation findings. |

## Decision and next gate

**CHANGES_REQUESTED** for **RP01–RP03**, owned by the runtime-plan author.
Only documentation corrections are requested; the verification script already
contains the setup/barrier details needed for RP01/RP02. No concrete blocking
RPC implementation defect was identified by this preflight comparison.

After those corrections, recheck the affected runbook steps and expectations.
A plan-ready verdict would authorize neither execution nor production changes:
dev/test target, operator rights, fixtures and exact product baseline still need
the separate approvals documented in the plan.

**RUNTIME_NOT_TESTED. T07 must not start** until T06B is deployed and successfully
verified in an explicitly approved dev/test environment with recorded evidence.
