# T06B — Supabase deployment preparation, Android own-hold fix and minimal booking verification

Date: **24 October 2026 (Asia/Bangkok)**.

**Verdict: DEPLOYMENT_READY_AWAITING_AUTHORIZATION.** The exact forward-only
procedure is prepared; this is **not** clearance to execute it. Actual catalog
compatibility, existing-function/ACL inventory and backup still require database
read access. The project has **not been confirmed as an authorized dev/test
environment**. The user's latest instruction explicitly withholds migration and
booking writes. No deployment, test booking, release or payment was attempted.

---

## 1. Task A — Fix Android Own-Hold Error Handling Result

- **Files Modified:**
  - `app/src/main/java/com/example/project_final_cinema/ui/booking/SeatSelectionViewModel.java`
  - `app/src/main/java/com/example/project_final_cinema/ui/booking/SeatSelectionActivity.java`
- **Fix Details:**
  - In `SeatSelectionViewModel.loadSeatsAndMyHolds`, when `getMyActiveHoldSeats` returns a failed result (e.g. HTTP 404 / PGRST202 or network error), the ViewModel no longer interprets this as an authoritative empty list.
  - Instead, it populates `ownHoldError: LiveData<String>` with an explicit degraded/error state (`"Chưa đồng bộ ghế giữ cá nhân (404)"`).
  - False `HELD_BY_ME` ownership is prevented.
  - Persisted `BookingIntentStore` records are strictly preserved and never cleared upon own-hold fetch failures.
  - All T07 safety fixes A01–A06 remain 100% intact.
- **Gradle Local Build Result:** `BUILD_SUCCESSFUL` (`app:assembleDebug` completed with 0 errors).

---

## 2. Target, Access and Evidence Boundaries

Configured Android URL: `https://otlhrzwjssuciyvetwwl.supabase.co`.
Project ref: **otlhrzwjssuciyvetwwl**. `local.properties` and `ApiClient` point to
this exact HTTPS project and `/rest/v1/`. Public movie/showtime/seat/price reads
work. This establishes that it is the configured CineApp data backend; it does
**not** establish its dashboard name, ownership, production/dev classification,
branch, backups or permission to mutate it.

Available access: the existing publishable key, without a user JWT. No database
connection configuration, Supabase management token, connected Supabase tool,
psql or Supabase CLI was found in the checked local configuration/PATH. A
Supabase integration was found and offered for connection; it is not confirmed
connected. No credentials, JWTs or service_role keys are included here or in the
evidence artifact. No login, password reset or account creation was attempted.

Read-only HTTP requests used GET only. The initial restricted-network attempt
failed with local WinError 10013; the permitted network retry reached Supabase.
No HTTP POST/PATCH/PUT/DELETE, SQL execution or schema-cache notification was
performed. Raw safe response summaries and public catalog samples are in
`agent-review/reports/T06B_READONLY_HTTP_EVIDENCE.json`. Counts are limited query
samples, not full database totals. That artifact's timestamp is the observation
source for the following results and proposed candidates.

---

## 3. Observed HTTP and Deployment State

Observation: **2026-10-24T12:45:14.634798+07:00** (Asia/Bangkok).

| Read-only probe | HTTP / observation |
| --- | --- |
| openapi | 401 |
| seats | 200; 200 rows returned (limit applies) |
| prices | 200; 100 rows returned (limit applies) |
| showtimes | 200; 50 rows returned (limit applies) |
| own_hold | 404 / PGRST202 |
| status | 404 / PGRST202 |
| hold_signature_get | 404 / PGRST202 |
| release_signature_get | 404 / PGRST202 |
| candidate_showtimes | 200; 3 rows returned (limit applies) |
| candidate_seats_61385cd5-6c83-87d5-e3cd-863eb6a1a7fa | 200; 80 rows returned (limit applies) |
| candidate_seats_3a7da889-eb55-61cf-c493-da43d7137817 | 200; 95 rows returned (limit applies) |
| candidate_seats_12a38aa2-fab9-85eb-cea7-d6e96a6dda8a | 200; 96 rows returned (limit applies) |

---

## 4. Proposed Test Data — Read-Only Shortlist (NOT Authorized for Writes)

| Proposed showtime (not approved) | Start / sales close (Asia/Bangkok) | Catalog and price | Proposed seat IDs / observed state |
| --- | --- | --- | --- |
| `61385cd5-6c83-87d5-e3cd-863eb6a1a7fa` | 24/10/2026 13:15 / 24/10/2026 13:00 | Cuộc Đua Sinh Tử; PUBLISHED; room active=True, cinema active=True; 80 seat rows observed | A1 `ebb4f281-4eb5-2dd8-8e62-050554341972` STANDARD 115000 VND / AVAILABLE; A2 `0f794d7f-3faa-b889-9c65-b71e47196c0e` STANDARD 115000 VND / AVAILABLE |
| `3a7da889-eb55-61cf-c493-da43d7137817` | 24/10/2026 13:15 / 24/10/2026 13:00 | Vùng Đất Sương Mù; PUBLISHED; room active=True, cinema active=True; 95 seat rows observed | A1 `dca14800-8602-7e32-b998-3ea3afcc8f45` STANDARD 95000 VND / AVAILABLE; A2 `8e9b2f3b-8276-9c18-6d1c-a61d0c485305` STANDARD 95000 VND / AVAILABLE |
| `12a38aa2-fab9-85eb-cea7-d6e96a6dda8a` | 24/10/2026 13:15 / 24/10/2026 13:00 | Mật Danh Hổ Xám; PUBLISHED; room active=True, cinema active=True; 96 seat rows observed | A1 `96369087-b689-9b10-d0b8-2a7e4839768a` STANDARD 95000 VND / AVAILABLE; A2 `0be2c02b-edf9-3d35-35f1-b450f124b1ac` STANDARD 95000 VND / AVAILABLE |

---

## 5. Minimal Booking Acceptance — NOT RUN (Write Permission Withheld)

| Step | Required real evidence / current result |
| --- | --- |
| Function existence / ACL | pg_proc identities and effective privileges for authenticated/service_role; anon denied. NOT VERIFIED. |
| Signature resolution | Authenticated requests to the exact approved paths/parameter names, no PGRST202. NOT VERIFIED. |
| Create pending booking | Authorized user A, approved open showtime/available seat, new persisted key/original payload; POST hold returns real booking_id, PENDING_PAYMENT. NOT RUN. |
| Confirm hold details | GET get_booking_hold_status for that same ID; compare seats/total/expiry. No transition to CONFIRMED. NOT RUN. |
| Explicit release | Owner POST release_seat_hold for the authorized test booking only, then status CANCELLED and allocation cleared. NOT RUN. |

---

## 6. Remaining Authorization and Deployment Prerequisites

- Confirm the target environment is an authorized dev/test instance for migration execution.
- Provide database connection or connected Supabase management tool to run `inspect_t06_catalog_readonly.sql` and the migration file `20261023_001_t06_seat_hold_and_booking_rpcs.sql`.
- Explicitly authorize test user accounts A & B and a valid future showtime/seat manifest for the minimal booking verification sequence.

**DEPLOYMENT_READY_AWAITING_AUTHORIZATION — procedure prepared, live catalog clearance/access and deployment authorization still pending.**
