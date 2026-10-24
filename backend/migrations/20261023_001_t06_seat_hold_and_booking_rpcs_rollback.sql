-- =============================================================================
-- CineApp Backend Rollback Migration: Task T06B — Seat Hold & Booking RPCs
-- File: backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql
-- Description: Kịch bản hoàn tác (Rollback) cho migration 20261023_001.
--              Xóa bỏ 5 Database Functions (RPCs) liên quan đến Giữ ghế tạm thời
--              và Khởi tạo đơn đặt vé.
-- Baseline Contract: agent-review/reports/T06_BACKEND_CONTRACT.md (Revision 4)
-- Date: 2026-10-23 (Asia/Bangkok)
-- Status: PREPARED LOCAL ROLLBACK (NOT RUN / NOT DEPLOYED TO LIVE SUPABASE)
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 01. REVOKE & DROP public.expire_pending_bookings()
-- -----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION public.expire_pending_bookings() FROM PUBLIC, anon, authenticated, service_role;
DROP FUNCTION IF EXISTS public.expire_pending_bookings();

-- -----------------------------------------------------------------------------
-- 02. REVOKE & DROP public.release_seat_hold(UUID)
-- -----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION public.release_seat_hold(UUID) FROM PUBLIC, anon, authenticated, service_role;
DROP FUNCTION IF EXISTS public.release_seat_hold(UUID);

-- -----------------------------------------------------------------------------
-- 03. REVOKE & DROP public.get_booking_hold_status(UUID)
-- -----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION public.get_booking_hold_status(UUID) FROM PUBLIC, anon, authenticated, service_role;
DROP FUNCTION IF EXISTS public.get_booking_hold_status(UUID);

-- -----------------------------------------------------------------------------
-- 04. REVOKE & DROP public.get_my_active_hold_seats(UUID)
-- -----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION public.get_my_active_hold_seats(UUID) FROM PUBLIC, anon, authenticated, service_role;
DROP FUNCTION IF EXISTS public.get_my_active_hold_seats(UUID);

-- -----------------------------------------------------------------------------
-- 05. REVOKE & DROP public.hold_seats_and_create_booking(UUID, UUID[], UUID)
-- -----------------------------------------------------------------------------
REVOKE ALL ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) FROM PUBLIC, anon, authenticated, service_role;
DROP FUNCTION IF EXISTS public.hold_seats_and_create_booking(UUID, UUID[], UUID);

COMMIT;
