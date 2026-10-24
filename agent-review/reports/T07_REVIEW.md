# T07 — Focused Android Local Review and Corrections

Review date: **24 October 2026 (Asia/Bangkok)**.

**Decision: LOCAL_APPROVED_PENDING_BACKEND_VERIFICATION.** Concrete Android
defects found during review were corrected within T07 scope. The final
`:app:assembleDebug` run completed with **BUILD SUCCESSFUL**.

**SERVER_NOT_VERIFIED. RUNTIME_NOT_TESTED.** This is local source/build approval,
not acceptance of deployed RPCs, concurrency/security behavior or an end-to-end
booking flow. No SQL, migration, Supabase API, payment or ticket issuance was run.
The user's current authorization permits local T07 work; it does not remove the
T06B deployment/verification gate for integrated acceptance.

## Baseline and scope

Read the actual T07 Activities, ViewModels, DTOs, BookingApi/Repository, both XML
layouts and `T07_LOCAL_IMPLEMENTATION_REPORT.md`. Compared the endpoint, error,
replay and timer behavior with approved T06A Revision 4 and its Android recovery
notes. Inspected the direct Showtimes navigation/Manifest changes and the existing
ApiClient/SessionManager interfaces used by T07. Did not re-review all T01–T05.

The implementation report's original build claim does not prove persistence,
navigation or server behavior. This review supersedes its description of Back
automatically releasing and its blanket completion claim for those paths.

Java paths below are relative to
`app/src/main/java/com/example/project_final_cinema/`.

## Findings corrected

| Finding | Original defect | Correction and current evidence |
| --- | --- | --- |
| A01 — P1 — Lost/reused booking intent | SeatSelectionViewModel kept the key only in memory, reused it with changed selections and stored no original payload. A killed process or lost response could lose a committed hold. | Added `repository/BookingIntentStore.java` (41–86). Atomic account-scoped records in private no-backup storage persist user/key/original showtime/sorted seat IDs **before** sending; booking ID is saved before navigation. Read errors block replacement. `SeatSelectionViewModel.java` (85–111, 152–221) replays the original intent or opens the known booking. Selection cannot overwrite an unresolved intent; definitive rejection/terminal results resolve it. |
| A02 — P1 — Unsafe retry/cancellation lifecycle | Repository retried clones outside the returned Call's cancellation handle, slept in Retrofit callbacks and only used two retry delays. Raw database codes could be replaced by their prose message. | Added `repository/BookingRetryCall.java`: one cancellation handle owns delayed retries and all clones, with 50/150/300 ms backoff. Only raw HTTP 500 codes 40P01/55P03 and transport IO failures retry; ordinary 500/domain/parse failures are not indiscriminately retried. Original request bodies are reused; HoldBookingRequestDTO defensively copies its list. Account changes suppress delivery/retry. BookingRepository preserves raw retry codes in HoldBookingError. Release uses the same bounded retry mechanism with the original booking ID. |
| A03 — P1 — Back implicitly cancels | Confirmation toolbar Back and return-to-seats immediately called release without a cancellation decision. | `BookingConfirmationActivity.java` (83–87, 114–145) routes toolbar/system Back through a choice to leave while retaining the booking, explicitly cancel, or stay. The cancellation button asks for confirmation. `BookingConfirmationViewModel.java` (95–133) persists cancelPending before release; ambiguous failures retain recovery metadata and re-read status. On process recovery, a previously explicit cancellation may resume after server validation. No release is sent from onDestroy or because of connectivity loss. |
| A04 — P1 — Unverified/template confirmation | XML samples, a pending-status fallback and an always-available confirmation dialog could present a successful pending booking without validated server state. Metadata relied on the Intent's showtime. | `BookingRepository.java` (141–179, 182–210) and DTO isValid methods reject incomplete hold/status responses. Status has no invented PENDING_PAYMENT fallback. Confirmation hides booking/amount cards until a validated status response matching bookingId arrives, displays the returned status/total, loads the returned showtimeId, and offers status refresh rather than simulated confirmation/payment. Sample values are preview-only or removed; unsupported badges are hidden. |
| A05 — P1 — Countdown restarts from stale seconds | Activity recreation could restart the original remaining_seconds value; local timer completion directly asserted expiry. | Added `data/dto/BookingTime.java` for strict offset timestamps. `BookingConfirmationViewModel.java` (91–93, 135–165) anchors expiry minus server_time to elapsedRealtime and conservatively accounts for request duration. Activity uses that deadline, refreshes on foreground and timer completion, and only reports EXPIRED from server status. A local zero never clears the intent or proves inventory cleanup. |
| A06 — P2 — Misleading seat/price state | Selected seats could remain after availability changed; totals used the first category's price for every seat; own-hold errors became successful empty arrays. | Selection is reconciled with refreshed inventory. T07 subtotal is explicitly provisional and calculated per selected category; confirmation shows server total and each seat's snapshot price. Own-hold failures retain HTTP/network/parse error semantics. HELD_BY_ME requires both HELD state and the own-hold result. Empty/unavailable seat grids offer retry; wide rows can scroll horizontally. |

## Contract and integration assessment

| Check | Result after corrections |
| --- | --- |
| Retrofit contract | BookingApi uses GET seat_availability with eq/showtime and row/seat ordering; POST own-hold returns List<String>; POST unified hold uses p_showtime_id/p_seat_ids/p_client_request_id; GET status uses p_booking_id; POST release uses p_booking_id. Paths are relative to existing /rest/v1/. No second create_booking step or client scheduler endpoint. |
| DTO/error shape | Serialized names match the RPC snapshots. PostgREST code/message/hint/details are parsed with details as nested JSON text for conflict IDs. HoldBookingCallback/HoldBookingError remain separate from global ApiResult. Non-domain gateway errors retain a generic fallback. 401 is distinguished from permission/server errors. |
| Intent recovery | Rotation retains the ViewModel; process restart reloads the account's AtomicFile. Unknown outcomes replay the persisted original key/payload; known booking IDs use server status. Recovery is accessible on re-entering SeatSelection, including from another showtime, before a new intent can replace the old one. Own-hold seat IDs are for display, not recovery identity. |
| Cancel/release recovery | cancelPending survives a lost response/restart. A fresh status resolves server-terminal bookings; a pending booking can be retried for cancellation. Failed status lookup does not pretend cancellation succeeded or erase an uncertain intent. |
| Server authority | No client price/user ID is sent with hold. Booking total/status/expiry come from validated responses. Displaying EXPIRED is distinct from physical cleanup or guaranteed AVAILABLE inventory. Seat availability is refreshed when returning to selection. |
| Unavailable RPC | HTTP errors, parse errors and exhausted transport retries produce errors/recovery actions. No hardcoded booking ID, successful hold, successful payment, CONFIRMED transition or ticket is substituted. |
| IDs/navigation | Activity IDs and referenced controls exist in the two XML files. The direct Showtimes route passes the selected showtime ID; both T07 Activities are non-exported. Confirmation uses its booking ID for server lookup rather than trusting an entire booking object from an Intent. |
| T01–T05 impact | Fixes remain in T07 DTOs/Repository/UI/layouts. No changes were made to ApiClient, SessionManager, Auth/Profile/Ticket repositories, shared Movie/Showtime models, Gradle configuration or Backend SQL. Existing Showtimes/Manifest integration changes were inspected, not rewritten. Full behavioral regression of T01–T05 was not run. |

## Files changed by this review

New:

- `repository/BookingIntentStore.java`
- `repository/BookingRetryCall.java`
- `data/dto/BookingTime.java`
- `agent-review/reports/T07_REVIEW.md`

Modified within T07:

- `repository/BookingRepository.java`
- `data/dto/HoldBookingRequestDTO.java`
- `data/dto/HoldBookingResponseDTO.java`
- `data/dto/BookingHoldStatusDTO.java`
- `data/dto/SeatAvailabilityDTO.java`
- `ui/booking/SeatSelectionActivity.java`
- `ui/booking/SeatSelectionViewModel.java`
- `ui/booking/BookingConfirmationActivity.java`
- `ui/booking/BookingConfirmationViewModel.java`
- `app/src/main/res/layout/activity_seat_selection.xml`
- `app/src/main/res/layout/activity_booking_confirmation.xml`

The workspace already contained staged/unstaged T06/T07 work. That pre-existing
diff is not attributed wholesale to this review; no commits or staging changes
were made.

## Actual verification

Command, using the existing Android Studio JBR without changing project settings:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug --console=plain
```

The first sandbox attempt could not access the Gradle distribution. The build
was rerun with authorized cache/network access. Intermediate XML attribute and
countdown call-site errors introduced while editing were corrected. The **final
run exited 0: BUILD SUCCESSFUL in 6s; 34 actionable tasks, 11 executed,
23 up-to-date**. APK produced at `app/build/outputs/apk/debug/app-debug.apk`.
Compiler deprecation notes remain; they did not fail the build. Scoped
`git diff --check` passed.

No emulator, device, unit/instrumentation tests, API calls, fixtures, SQL or
migrations were run. In particular, process death, disk failure, UI back choices,
real JWT failures, RPC deployment and concurrent server behavior remain
**RUNTIME_NOT_TESTED / SERVER_NOT_VERIFIED**, even where their source paths were
corrected and compiled. Full Supabase concurrency testing was not required for
this local verdict.

## Decision

**LOCAL_APPROVED_PENDING_BACKEND_VERIFICATION.** No blocking Android defect
remains identified in this focused source/build review. Backend implementation,
schema, grants and production deployment are unchanged. Payment and ticket
issuance remain outside scope. Integrated T07 acceptance still requires the
approved dev/test Backend verification and authorized device/API checks; this
local verdict does not claim those checks passed.
