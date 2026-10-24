-- =============================================================================
-- CineApp Backend Migration: Task T06B — Seat Hold & Booking RPCs
-- File: backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql
-- Description: Triển khai các Database Functions (RPCs) cho Giữ ghế tạm thời (Hold)
--              và Khởi tạo đơn đặt vé (Pending Booking) theo Hợp đồng Backend v1.0.0.
-- Baseline Contract: agent-review/reports/T06_BACKEND_CONTRACT.md (Revision 4)
-- Date: 2026-10-23 (Asia/Bangkok)
-- Status: PREPARED LOCAL MIGRATION (NOT RUN / NOT DEPLOYED TO LIVE SUPABASE)
--
-- OPEN PRODUCT DECISIONS FLAGGED (Awaiting Product Owner Formal Approval):
--   1. Hold Duration TTL: Baseline đề xuất là 10 phút (600 giây).
--   2. Max Seats per Hold: Baseline đề xuất là tối đa 8 ghế / đơn.
--   3. One-Active-Booking/User: Đang ở trạng thái ĐỀ XUẤT (Chưa kích hoạt cứng).
--   4. Showtime Sales Cutoff: Baseline đề xuất đóng giữ ghế khi starts_at <= now().
--   5. Cleanup Strategy: Kết hợp 2 lớp (Lazy Reclaim + pg_cron).
-- =============================================================================

BEGIN;

-- -----------------------------------------------------------------------------
-- 01. RPC: hold_seats_and_create_booking
-- Thao tác nguyên tử gộp: Giữ ghế (HELD) và Tạo đơn hàng (PENDING_PAYMENT)
-- Global Lock Order: Tier 1 (showtime_seats ASC) -> Tier 2 (bookings ASC)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.hold_seats_and_create_booking(
  p_showtime_id UUID,
  p_seat_ids UUID[],
  p_client_request_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_showtime RECORD;
  v_seat_count INT;
  v_existing_booking RECORD;
  v_existing_seats UUID[];
  v_new_booking_id UUID;
  v_booking_code TEXT;
  v_expires_at TIMESTAMPTZ;
  v_decision_time TIMESTAMPTZ;
  v_total_vnd BIGINT := 0;
  v_seat RECORD;
  v_seat_array JSONB := '[]'::JSONB;
  v_conflict_seats UUID[];
  v_sorted_seat_ids UUID[];
  v_candidate_booking_ids UUID[];
  v_related_seat_ids UUID[];
  v_all_lock_seat_ids UUID[];
  v_all_sorted_seat_ids UUID[];
  v_recheck_booking_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_expired_booking_ids UUID[];
  v_locked_inventory_count INT;
  v_physical_seat_count INT;
  v_updated_count INT;
BEGIN
  -- 1. Xác thực người dùng từ JWT claims
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  -- 2. Null-Safety Guards cho tham số đầu vào (RC02)
  IF p_showtime_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_SHOWTIME'
      USING ERRCODE = 'PT400', HINT = 'Mã suất chiếu (showtime_id) không được để trống.';
  END IF;

  IF p_client_request_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_IDEMPOTENCY_KEY'
      USING ERRCODE = 'PT400', HINT = 'Khóa yêu cầu (client_request_id) không được để trống.';
  END IF;

  v_seat_count := coalesce(array_length(p_seat_ids, 1), 0);
  -- [OPEN DECISION: MAX SEATS BASELINE = 8]
  IF v_seat_count < 1 OR v_seat_count > 8 THEN
    RAISE EXCEPTION 'INVALID_SEAT_COUNT'
      USING ERRCODE = 'PT400', HINT = 'Số lượng ghế giữ phải từ 1 đến 8 ghế.',
            DETAIL = jsonb_build_object('provided_count', v_seat_count)::text;
  END IF;

  -- Sắp xếp và loại trừ trùng lặp ghế yêu cầu
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_sorted_seat_ids FROM unnest(p_seat_ids) AS s;
  IF array_length(v_sorted_seat_ids, 1) <> v_seat_count THEN
    RAISE EXCEPTION 'DUPLICATE_SEATS_REQUESTED'
      USING ERRCODE = 'PT400', HINT = 'Danh sách ghế gửi lên chứa ghế bị trùng lặp.';
  END IF;

  -- 3. Serialize Idempotency bằng Advisory Lock
  PERFORM pg_advisory_xact_lock(hashtext(v_user_id::text || ':' || p_client_request_id::text));

  -- 4. Kiểm tra Idempotency Replay & Null-Safe Comparison (RC02)
  SELECT b.id, b.booking_code, b.showtime_id, b.status, b.total_vnd, b.expires_at
  INTO v_existing_booking
  FROM public.bookings AS b
  WHERE b.user_id = v_user_id AND b.client_request_id = p_client_request_id;

  IF FOUND THEN
    -- So sánh showtime_id null-safe
    IF (v_existing_booking.showtime_id IS DISTINCT FROM p_showtime_id) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một suất chiếu khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- So sánh tập ghế đã sắp xếp null-safe
    SELECT array_agg(bi.seat_id ORDER BY bi.seat_id ASC)
    INTO v_existing_seats
    FROM public.booking_items bi
    WHERE bi.booking_id = v_existing_booking.id;

    IF (v_existing_seats IS DISTINCT FROM v_sorted_seat_ids) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một tập ghế khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- Kiểm tra trạng thái đơn cũ
    IF v_existing_booking.status = 'PENDING_PAYMENT' AND v_existing_booking.expires_at > clock_timestamp() THEN
      SELECT jsonb_agg(jsonb_build_object(
        'seat_id', bi.seat_id,
        'seat_code', bi.seat_code_snapshot,
        'seat_category', bi.seat_category_snapshot,
        'unit_price_vnd', bi.unit_price_vnd
      ))
      INTO v_seat_array
      FROM public.booking_items bi
      WHERE bi.booking_id = v_existing_booking.id;

      RETURN jsonb_build_object(
        'booking_id', v_existing_booking.id,
        'booking_code', v_existing_booking.booking_code,
        'showtime_id', v_existing_booking.showtime_id,
        'status', v_existing_booking.status,
        'currency', 'VND',
        'subtotal_vnd', v_existing_booking.total_vnd,
        'discount_vnd', 0,
        'total_vnd', v_existing_booking.total_vnd,
        'expires_at', v_existing_booking.expires_at,
        'server_time', clock_timestamp(),
        'hold_duration_seconds', GREATEST(0, EXTRACT(EPOCH FROM (v_existing_booking.expires_at - clock_timestamp()))::int),
        'seats', coalesce(v_seat_array, '[]'::JSONB),
        'idempotent_replayed', true
      );
    ELSIF v_existing_booking.status = 'CONFIRMED' THEN
      RAISE EXCEPTION 'BOOKING_ALREADY_CONFIRMED'
        USING ERRCODE = 'PT409', HINT = 'Đơn đặt vé này đã được thanh toán hoàn tất thành công.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    ELSE
      RAISE EXCEPTION 'REQUEST_EXPIRED'
        USING ERRCODE = 'PT410', HINT = 'Yêu cầu giữ chỗ này đã hết hạn hoặc bị hủy. Vui lòng tạo yêu cầu mới.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    END IF;
  END IF;

  -- 5. Pre-lock Discovery: Xác định toàn bộ Resource Set trước khi khóa Tầng 1 (R2-03)
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_candidate_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND ss.state = 'HELD'
    AND ss.allocation_booking_id IS NOT NULL;

  IF v_candidate_booking_ids IS NOT NULL AND array_length(v_candidate_booking_ids, 1) > 0 THEN
    SELECT array_agg(ss.seat_id)
    INTO v_related_seat_ids
    FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.allocation_booking_id = ANY(v_candidate_booking_ids)
      AND ss.state = 'HELD'
      AND ss.seat_id <> ALL(v_sorted_seat_ids);
  END IF;

  v_all_lock_seat_ids := v_sorted_seat_ids || coalesce(v_related_seat_ids, ARRAY[]::UUID[]);
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_all_sorted_seat_ids FROM unnest(v_all_lock_seat_ids) AS s;

  -- 6. Khóa toàn bộ Tier 1; conflict sẽ được tính tại decision time sau Tier 2.
  SELECT count(*) FILTER (WHERE ss.seat_id = ANY(v_sorted_seat_ids))
  INTO v_locked_inventory_count
  FROM (
    SELECT ss.seat_id, ss.state, ss.hold_expires_at, ss.allocation_booking_id
    FROM public.showtime_seats AS ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.seat_id = ANY(v_all_sorted_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE
  ) AS ss;

  -- Kiểm tra đủ số lượng dòng inventory tồn tại cho ghế yêu cầu (RC04)
  IF v_locked_inventory_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không tồn tại trong kho ghế của suất chiếu này.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'found_inventory_count', v_locked_inventory_count)::text;
  END IF;

  -- 7. Closure recheck TRƯỚC booking locks; candidate không phụ thuộc TTL.
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_recheck_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids) AND ss.state = 'HELD';

  SELECT array_agg(DISTINCT q.seat_id ORDER BY q.seat_id) INTO v_recheck_seat_ids
  FROM (
    SELECT unnest(v_sorted_seat_ids) AS seat_id
    UNION
    SELECT ss.seat_id FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id AND ss.state = 'HELD'
      AND ss.allocation_booking_id = ANY(v_recheck_booking_ids)
  ) q;

  IF v_recheck_booking_ids IS DISTINCT FROM v_candidate_booking_ids
     OR v_recheck_seat_ids IS DISTINCT FROM v_all_sorted_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- Khóa Tier 2 (bookings)
  IF v_candidate_booking_ids IS NOT NULL AND array_length(v_candidate_booking_ids, 1) > 0 THEN
    PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
    ORDER BY b.id ASC FOR UPDATE;
  END IF;

  -- 8. Decision time sau đủ khóa; conflict/expiry được recheck ở đây.
  v_decision_time := clock_timestamp();

  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_conflict_seats
  FROM public.showtime_seats ss
  LEFT JOIN public.bookings b ON b.id = ss.allocation_booking_id
  WHERE ss.showtime_id = p_showtime_id AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND NOT (ss.state = 'AVAILABLE' OR
      (ss.state = 'HELD' AND ss.hold_expires_at <= v_decision_time
       AND b.status IN ('PENDING_PAYMENT', 'EXPIRED')
       AND b.expires_at <= v_decision_time));

  IF coalesce(array_length(v_conflict_seats, 1), 0) > 0 THEN
    RAISE EXCEPTION 'SEATS_UNAVAILABLE'
      USING ERRCODE = 'PT409', HINT = 'Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán.',
            DETAIL = jsonb_build_object('conflict_seat_ids', v_conflict_seats)::text;
  END IF;

  SELECT array_agg(b.id ORDER BY b.id) INTO v_expired_booking_ids
  FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
    AND b.status IN ('PENDING_PAYMENT', 'EXPIRED') AND b.expires_at <= v_decision_time;

  -- 9. Xác minh toàn diện Catalog & Suất chiếu dưới quyền Server
  SELECT s.id, s.room_id, s.status, s.starts_at, s.sales_open_at, s.sales_close_at
  INTO v_showtime
  FROM public.showtimes AS s
  JOIN public.movies AS m ON m.id = s.movie_id
  JOIN public.screening_rooms AS sr ON sr.id = s.room_id
  JOIN public.cinemas AS c ON c.id = sr.cinema_id
  WHERE s.id = p_showtime_id
    AND s.status = 'SCHEDULED'
    AND m.publication_status = 'PUBLISHED'
    AND sr.is_active = true
    AND c.is_active = true;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'SHOWTIME_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Suất chiếu không tồn tại hoặc đã bị hủy/ngừng hoạt động.',
            DETAIL = jsonb_build_object('showtime_id', p_showtime_id)::text;
  END IF;

  -- Kiểm tra cửa sổ bán vé & thời gian bắt đầu
  IF v_showtime.starts_at <= v_decision_time
     OR (v_showtime.sales_open_at IS NOT NULL AND v_showtime.sales_open_at > v_decision_time)
     OR (v_showtime.sales_close_at IS NOT NULL AND v_showtime.sales_close_at <= v_decision_time) THEN
    RAISE EXCEPTION 'SHOWTIME_SALES_CLOSED'
      USING ERRCODE = 'PT422', HINT = 'Suất chiếu không trong thời gian mở bán vé.',
            DETAIL = jsonb_build_object('starts_at', v_showtime.starts_at)::text;
  END IF;

  -- 10. Kiểm tra ghế vật lý hợp lệ (RC04)
  SELECT count(*) INTO v_physical_seat_count
  FROM public.room_seats rs
  WHERE rs.room_id = v_showtime.room_id
    AND rs.id = ANY(v_sorted_seat_ids)
    AND rs.is_active = true;

  IF v_physical_seat_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không thuộc phòng chiếu này hoặc đã bị ngừng hoạt động.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'valid_physical_count', v_physical_seat_count)::text;
  END IF;

  -- 11. Tính giá vé & Kiểm tra cấu hình giá PRICING_NOT_CONFIGURED (RC04)
  FOR v_seat IN
    SELECT rs.id AS seat_id, rs.seat_code, rs.seat_category, sp.unit_price_vnd
    FROM public.room_seats AS rs
    LEFT JOIN public.showtime_prices AS sp 
      ON sp.showtime_id = p_showtime_id AND sp.seat_category = rs.seat_category
    WHERE rs.room_id = v_showtime.room_id
      AND rs.id = ANY(v_sorted_seat_ids)
      AND rs.is_active = true
    ORDER BY rs.id ASC
  LOOP
    IF v_seat.unit_price_vnd IS NULL THEN
      RAISE EXCEPTION 'PRICING_NOT_CONFIGURED'
        USING ERRCODE = 'PT422',
              HINT = 'Hệ thống chưa cấu hình giá vé cho hạng ghế này.',
              DETAIL = jsonb_build_object('seat_id', v_seat.seat_id, 'seat_category', v_seat.seat_category)::text;
    END IF;

    v_total_vnd := v_total_vnd + v_seat.unit_price_vnd;
    v_seat_array := v_seat_array || jsonb_build_object(
      'seat_id', v_seat.seat_id,
      'seat_code', v_seat.seat_code,
      'seat_category', v_seat.seat_category,
      'unit_price_vnd', v_seat.unit_price_vnd
    );
  END LOOP;

  -- 12. Reclaim Lifecycle: Terminalize đơn cũ & Giải phóng các ghế sót lại (R2-03)
  IF v_expired_booking_ids IS NOT NULL AND array_length(v_expired_booking_ids, 1) > 0 THEN
    -- Đổi trạng thái đơn cũ sang EXPIRED
    UPDATE public.bookings
    SET status = 'EXPIRED', updated_at = v_decision_time
    WHERE id = ANY(v_expired_booking_ids) AND status = 'PENDING_PAYMENT';

    -- Giải phóng toàn bộ các ghế khác của các đơn cũ đó về AVAILABLE (Đã được khóa từ Tầng 1)
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_decision_time
    WHERE showtime_id = p_showtime_id
      AND seat_id = ANY(v_all_sorted_seat_ids)
      AND allocation_booking_id = ANY(v_expired_booking_ids)
      AND seat_id <> ALL(v_sorted_seat_ids)
      AND state = 'HELD';
  END IF;

  -- 13. Tạo đơn đặt vé PENDING_PAYMENT (TTL đề xuất: 10 phút)
  v_expires_at := v_decision_time + interval '10 minutes';
  v_new_booking_id := gen_random_uuid();
  v_booking_code := 'CIN-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 16));

  INSERT INTO public.bookings (
    id, booking_code, user_id, showtime_id, status, currency,
    subtotal_vnd, discount_vnd, total_vnd, client_request_id,
    expires_at, created_at, updated_at
  ) VALUES (
    v_new_booking_id, v_booking_code, v_user_id, p_showtime_id, 'PENDING_PAYMENT', 'VND',
    v_total_vnd, 0, v_total_vnd, p_client_request_id,
    v_expires_at, v_decision_time, v_decision_time
  );

  -- 14. Tạo chi tiết đơn đặt vé booking_items
  INSERT INTO public.booking_items (
    id, booking_id, showtime_id, seat_id, seat_code_snapshot,
    seat_category_snapshot, unit_price_vnd, created_at
  )
  SELECT 
    gen_random_uuid(),
    v_new_booking_id,
    p_showtime_id,
    (s->>'seat_id')::UUID,
    s->>'seat_code',
    s->>'seat_category',
    (s->>'unit_price_vnd')::BIGINT,
    v_decision_time
  FROM jsonb_array_elements(v_seat_array) AS s;

  -- 15. Cập nhật trạng thái kho ghế sang HELD & Kiểm tra affected rows (RC04)
  UPDATE public.showtime_seats
  SET state = 'HELD',
      allocation_booking_id = v_new_booking_id,
      hold_expires_at = v_expires_at,
      updated_at = v_decision_time
  WHERE showtime_id = p_showtime_id
    AND seat_id = ANY(v_sorted_seat_ids);

  GET DIAGNOSTICS v_updated_count = ROW_COUNT;
  IF v_updated_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVENTORY_UPDATE_MISMATCH'
      USING ERRCODE = 'PT500',
            HINT = 'Lỗi hệ thống: Số lượng ghế được cập nhật không khớp với yêu cầu.',
            DETAIL = jsonb_build_object('expected', v_seat_count, 'actual', v_updated_count)::text;
  END IF;

  -- 16. Trả về kết quả thành công
  RETURN jsonb_build_object(
    'booking_id', v_new_booking_id,
    'booking_code', v_booking_code,
    'showtime_id', p_showtime_id,
    'status', 'PENDING_PAYMENT',
    'currency', 'VND',
    'subtotal_vnd', v_total_vnd,
    'discount_vnd', 0,
    'total_vnd', v_total_vnd,
    'expires_at', v_expires_at,
    'server_time', v_decision_time,
    'hold_duration_seconds', 600,
    'seats', v_seat_array,
    'idempotent_replayed', false
  );
END;
$$;


-- -----------------------------------------------------------------------------
-- 02. RPC: get_my_active_hold_seats
-- Trả về danh sách UUID ghế do tài khoản hiện tại đang giữ (auth.uid())
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.get_my_active_hold_seats(p_showtime_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_seat_ids UUID[];
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_showtime_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_SHOWTIME'
      USING ERRCODE = 'PT400', HINT = 'Mã suất chiếu (showtime_id) không được để trống.';
  END IF;

  SELECT coalesce(array_agg(ss.seat_id), ARRAY[]::UUID[])
  INTO v_seat_ids
  FROM public.showtime_seats ss
  JOIN public.bookings b ON b.id = ss.allocation_booking_id
  WHERE ss.showtime_id = p_showtime_id
    AND ss.state = 'HELD'
    AND ss.hold_expires_at > clock_timestamp()
    AND b.user_id = v_user_id
    AND b.status = 'PENDING_PAYMENT';

  RETURN to_jsonb(v_seat_ids);
END;
$$;


-- -----------------------------------------------------------------------------
-- 03. RPC: get_booking_hold_status
-- Read-only Projection kiểm tra trạng thái đơn và thời gian đếm ngược
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.get_booking_hold_status(p_booking_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_booking RECORD;
  v_seats JSONB;
  v_now TIMESTAMPTZ := clock_timestamp();
  v_is_expired BOOLEAN;
  v_effective_status TEXT;
  v_remaining_seconds INT;
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_booking_id IS NULL THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Mã đơn hàng không được để trống.';
  END IF;

  SELECT b.id, b.showtime_id, b.user_id, b.status, b.total_vnd, b.currency, b.expires_at
  INTO v_booking
  FROM public.bookings b
  WHERE b.id = p_booking_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Không tìm thấy thông tin đơn đặt vé.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.user_id <> v_user_id THEN
    RAISE EXCEPTION 'NOT_BOOKING_OWNER'
      USING ERRCODE = 'PT403', HINT = 'Bạn không có quyền truy cập vào đơn hàng này.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  v_is_expired := (v_booking.status = 'PENDING_PAYMENT' AND v_booking.expires_at <= v_now);
  v_effective_status := CASE WHEN v_is_expired THEN 'EXPIRED' ELSE v_booking.status END;
  v_remaining_seconds := GREATEST(0, EXTRACT(EPOCH FROM (v_booking.expires_at - v_now))::INT);

  SELECT jsonb_agg(jsonb_build_object(
    'seat_id', bi.seat_id,
    'seat_code', bi.seat_code_snapshot,
    'seat_category', bi.seat_category_snapshot,
    'unit_price_vnd', bi.unit_price_vnd
  ))
  INTO v_seats
  FROM public.booking_items bi
  WHERE bi.booking_id = v_booking.id;

  RETURN jsonb_build_object(
    'booking_id', v_booking.id,
    'showtime_id', v_booking.showtime_id,
    'status', v_effective_status,
    'is_expired', v_is_expired,
    'server_time', v_now,
    'expires_at', v_booking.expires_at,
    'remaining_seconds', v_remaining_seconds,
    'currency', v_booking.currency,
    'total_vnd', v_booking.total_vnd,
    'seats', coalesce(v_seats, '[]'::JSONB)
  );
END;
$$;


-- -----------------------------------------------------------------------------
-- 04. RPC: release_seat_hold
-- Giải phóng ghế chủ động khi người dùng hủy đơn hoặc quay lại
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.release_seat_hold(p_booking_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_booking RECORD;
  v_released_count INT;
  v_booking_seat_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_showtime_id UUID;
  v_now TIMESTAMPTZ := clock_timestamp();
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_booking_id IS NULL THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Mã đơn hàng không được để trống.';
  END IF;

  -- 1. Discovery không booking lock
  SELECT b.showtime_id INTO v_showtime_id
  FROM public.bookings b WHERE b.id = p_booking_id;
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_booking_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';

  -- 2. Khóa Tầng 1: showtime_seats theo thứ tự seat_id ASC (R2-03)
  IF v_booking_seat_ids IS NOT NULL AND array_length(v_booking_seat_ids, 1) > 0 THEN
    PERFORM 1 FROM public.showtime_seats ss
    WHERE ss.showtime_id = v_showtime_id
      AND ss.seat_id = ANY(v_booking_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE;
  END IF;

  -- Closure trước Tier 2; thay đổi tập thì rollback/restart toàn transaction
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_recheck_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';
  IF v_recheck_seat_ids IS DISTINCT FROM v_booking_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- 3. Khóa Tầng 2: bookings row theo id ASC (R2-03)
  SELECT b.id, b.user_id, b.status, b.showtime_id
  INTO v_booking
  FROM public.bookings b
  WHERE b.id = p_booking_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Không tìm thấy thông tin đơn đặt vé.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.user_id <> v_user_id THEN
    RAISE EXCEPTION 'NOT_BOOKING_OWNER'
      USING ERRCODE = 'PT403', HINT = 'Bạn không có quyền thao tác trên đơn hàng này.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.status <> 'PENDING_PAYMENT' THEN
    RAISE EXCEPTION 'BOOKING_ALREADY_TERMINAL'
      USING ERRCODE = 'PT409', HINT = 'Đơn hàng không ở trạng thái chờ thanh toán, không thể hủy.',
            DETAIL = jsonb_build_object('status', v_booking.status)::text;
  END IF;

  v_now := clock_timestamp();

  -- 4. UPDATE chỉ resource set đã khóa, đúng allocation_booking_id
  WITH updated AS (
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_now
    WHERE showtime_id = v_booking.showtime_id
      AND seat_id = ANY(v_booking_seat_ids)
      AND allocation_booking_id = p_booking_id
      AND state = 'HELD'
    RETURNING seat_id
  )
  SELECT count(*) INTO v_released_count FROM updated;

  -- 5. Cập nhật trạng thái đơn sang CANCELLED
  UPDATE public.bookings
  SET status = 'CANCELLED',
      cancelled_at = v_now,
      cancellation_reason = 'USER_RELEASED',
      updated_at = v_now
  WHERE id = p_booking_id;

  RETURN jsonb_build_object(
    'success', true,
    'booking_id', p_booking_id,
    'released_seat_count', v_released_count,
    'message', 'Đã giải phóng ghế giữ thành công.'
  );
END;
$$;


-- -----------------------------------------------------------------------------
-- 05. RPC: expire_pending_bookings
-- Tiến trình dọn dẹp hệ thống định kỳ (Chỉ dành cho service_role / cron)
-- -----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.expire_pending_bookings()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_candidate_ids UUID[];
  v_seat_keys JSONB;
  v_recheck_keys JSONB;
  v_locked_booking RECORD;
  v_scan_time TIMESTAMPTZ := clock_timestamp();
  v_decision_time TIMESTAMPTZ;
  v_total_expired_bookings INT := 0;
  v_total_released_seats INT := 0;
  v_released_count INT;
BEGIN
  -- 1. Batch cố định, discovery không giữ booking locks
  SELECT array_agg(b.id ORDER BY b.id) INTO v_candidate_ids FROM public.bookings b
  WHERE (b.status = 'PENDING_PAYMENT' AND b.expires_at <= v_scan_time)
     OR (b.status = 'EXPIRED' AND EXISTS (
       SELECT 1 FROM public.showtime_seats ss
       WHERE ss.allocation_booking_id = b.id AND ss.state = 'HELD'));

  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_seat_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';

  -- 2. TOÀN BỘ Tier 1, global composite order kể cả nhiều showtime
  PERFORM 1 FROM public.showtime_seats ss
  JOIN jsonb_to_recordset(v_seat_keys) AS k(showtime_id UUID, seat_id UUID)
    ON k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id
  ORDER BY ss.showtime_id ASC, ss.seat_id ASC FOR UPDATE OF ss;

  -- 3. Closure recheck TRƯỚC mọi booking lock
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_recheck_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';
  IF v_recheck_keys IS DISTINCT FROM v_seat_keys THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- 4. TOÀN BỘ Tier 2 một lần, không lấy thêm inventory sau đây
  PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_ids)
  ORDER BY b.id ASC FOR UPDATE;
  v_decision_time := clock_timestamp();

  -- 5. Loop chỉ mutation resources đã khóa, không FOR UPDATE lần nữa
  FOR v_locked_booking IN
    SELECT b.id, b.showtime_id, b.status, b.expires_at
    FROM public.bookings b WHERE b.id = ANY(v_candidate_ids) ORDER BY b.id ASC
  LOOP
    IF (v_locked_booking.status = 'PENDING_PAYMENT'
        AND v_locked_booking.expires_at <= v_decision_time)
       OR v_locked_booking.status = 'EXPIRED' THEN
      WITH released AS (
        UPDATE public.showtime_seats ss
        SET state = 'AVAILABLE', allocation_booking_id = NULL,
            hold_expires_at = NULL, updated_at = v_decision_time
        WHERE ss.showtime_id = v_locked_booking.showtime_id
          AND ss.allocation_booking_id = v_locked_booking.id AND ss.state = 'HELD'
          AND EXISTS (
            SELECT 1 FROM jsonb_to_recordset(v_seat_keys)
              AS k(showtime_id UUID, seat_id UUID)
            WHERE k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id)
        RETURNING ss.seat_id
      ) SELECT count(*) INTO v_released_count FROM released;
      v_total_released_seats := v_total_released_seats + v_released_count;
      IF v_locked_booking.status = 'PENDING_PAYMENT' THEN
        UPDATE public.bookings SET status = 'EXPIRED', updated_at = v_decision_time
        WHERE id = v_locked_booking.id AND status = 'PENDING_PAYMENT';
        v_total_expired_bookings := v_total_expired_bookings + 1;
      END IF;
    END IF;
  END LOOP;

  RETURN jsonb_build_object('success', true,
    'expired_bookings_count', v_total_expired_bookings,
    'released_seats_count', v_total_released_seats, 'executed_at', v_decision_time);
END;
$$;


-- -----------------------------------------------------------------------------
-- 06. PERMISSIONS & LEAST-PRIVILEGE GRANTS (C06)
-- -----------------------------------------------------------------------------
-- Thu hồi toàn bộ quyền thực thi mặc định từ PUBLIC và anon
REVOKE ALL ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_my_active_hold_seats(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_booking_hold_status(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.release_seat_hold(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.expire_pending_bookings() FROM PUBLIC, anon, authenticated;

-- Cấp quyền gọi cho authenticated và service_role
GRANT EXECUTE ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_active_hold_seats(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_booking_hold_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.release_seat_hold(UUID) TO authenticated, service_role;

-- Chỉ cấp quyền dọn dẹp hệ thống cho service_role
GRANT EXECUTE ON FUNCTION public.expire_pending_bookings() TO service_role;

COMMIT;
