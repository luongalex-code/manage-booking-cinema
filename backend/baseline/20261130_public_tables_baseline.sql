-- Public table baseline exported from linked Supabase on 2026-11-30.
-- Creates structure only: no application data, auth users or secrets.
-- Apply to a new Supabase project before security and RPC baselines.

begin;
create extension if not exists pgcrypto with schema extensions;

create table public."admin_audit_logs" (
  "id" uuid default gen_random_uuid() not null,
  "actor_user_id" uuid,
  "operation" text not null,
  "entity_type" text not null,
  "entity_id" uuid,
  "before_data" jsonb,
  "after_data" jsonb,
  "occurred_at" timestamp with time zone default now() not null
);

create table public."booking_items" (
  "id" uuid default gen_random_uuid() not null,
  "booking_id" uuid not null,
  "showtime_id" uuid not null,
  "seat_id" uuid not null,
  "seat_code_snapshot" character varying(12) not null,
  "seat_category_snapshot" text not null,
  "unit_price_vnd" bigint not null,
  "created_at" timestamp with time zone default now() not null
);

create table public."booking_promotions" (
  "booking_id" uuid not null,
  "promotion_id" uuid not null,
  "discount_vnd" bigint not null,
  "applied_at" timestamp with time zone default now() not null
);

create table public."booking_status_history" (
  "id" uuid default gen_random_uuid() not null,
  "booking_id" uuid not null,
  "previous_status" text,
  "new_status" text not null,
  "source" text not null,
  "actor_user_id" uuid,
  "note" text,
  "changed_at" timestamp with time zone default now() not null
);

create table public."bookings" (
  "id" uuid default gen_random_uuid() not null,
  "booking_code" text default ('CIN-'::text || upper(substr(replace((gen_random_uuid())::text, '-'::text, ''::text), 1, 16))) not null,
  "user_id" uuid not null,
  "showtime_id" uuid not null,
  "status" text default 'PENDING_PAYMENT'::text not null,
  "currency" character(3) default 'VND'::bpchar not null,
  "subtotal_vnd" bigint not null,
  "discount_vnd" bigint default 0 not null,
  "total_vnd" bigint not null,
  "client_request_id" uuid not null,
  "expires_at" timestamp with time zone default (now() + '00:10:00'::interval) not null,
  "confirmed_at" timestamp with time zone,
  "cancelled_at" timestamp with time zone,
  "cancellation_reason" text,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."cinemas" (
  "id" uuid default gen_random_uuid() not null,
  "name" text not null,
  "address_line" text not null,
  "ward" text,
  "city" text not null,
  "country_code" character varying(2) default 'VN'::character varying not null,
  "time_zone" text default 'Asia/Ho_Chi_Minh'::text not null,
  "is_active" boolean default true not null,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."genres" (
  "id" uuid default gen_random_uuid() not null,
  "name" text not null,
  "slug" text not null
);

create table public."movie_genres" (
  "movie_id" uuid not null,
  "genre_id" uuid not null
);

create table public."movies" (
  "id" uuid default gen_random_uuid() not null,
  "title" text not null,
  "original_title" text,
  "synopsis" text,
  "duration_minutes" integer not null,
  "release_date" date,
  "age_rating" text,
  "language_code" character varying(10),
  "country_code" character varying(2),
  "poster_path" text,
  "backdrop_path" text,
  "trailer_url" text,
  "publication_status" text default 'DRAFT'::text not null,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."payment_refunds" (
  "id" uuid default gen_random_uuid() not null,
  "payment_id" uuid not null,
  "provider_refund_id" text,
  "idempotency_key" uuid not null,
  "amount_vnd" bigint not null,
  "reason" text not null,
  "status" text default 'REQUESTED'::text not null,
  "requested_by" uuid,
  "requested_at" timestamp with time zone default now() not null,
  "completed_at" timestamp with time zone
);

create table public."payment_webhook_events" (
  "id" uuid default gen_random_uuid() not null,
  "provider" text not null,
  "provider_event_id" text not null,
  "payment_id" uuid,
  "event_type" text not null,
  "signature_verified" boolean default false not null,
  "processing_status" text default 'RECEIVED'::text not null,
  "sanitized_payload" jsonb default '{}'::jsonb not null,
  "received_at" timestamp with time zone default now() not null,
  "processed_at" timestamp with time zone,
  "error_message" text
);

create table public."payments" (
  "id" uuid default gen_random_uuid() not null,
  "booking_id" uuid not null,
  "provider" text not null,
  "attempt_no" integer not null,
  "provider_order_id" text,
  "provider_transaction_id" text,
  "idempotency_key" uuid not null,
  "currency" character(3) default 'VND'::bpchar not null,
  "amount_vnd" bigint not null,
  "status" text default 'INITIATED'::text not null,
  "failure_code" text,
  "failure_message" text,
  "initiated_at" timestamp with time zone default now() not null,
  "expires_at" timestamp with time zone,
  "paid_at" timestamp with time zone,
  "reconciled_at" timestamp with time zone,
  "updated_at" timestamp with time zone default now() not null
);

create table public."profiles" (
  "user_id" uuid not null,
  "full_name" text default ''::text not null,
  "phone_e164" text,
  "avatar_path" text,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."promotions" (
  "id" uuid default gen_random_uuid() not null,
  "code" text not null,
  "discount_type" text not null,
  "discount_value" bigint not null,
  "max_discount_vnd" bigint,
  "min_order_vnd" bigint default 0 not null,
  "usage_limit" integer,
  "per_user_limit" integer default 1 not null,
  "starts_at" timestamp with time zone not null,
  "ends_at" timestamp with time zone not null,
  "is_active" boolean default true not null,
  "created_at" timestamp with time zone default now() not null
);

create table public."refund_items" (
  "id" uuid default gen_random_uuid() not null,
  "refund_id" uuid not null,
  "booking_item_id" uuid not null,
  "refund_amount_vnd" bigint not null
);

create table public."room_seats" (
  "id" uuid default gen_random_uuid() not null,
  "room_id" uuid not null,
  "seat_code" character varying(12) not null,
  "row_label" character varying(6) not null,
  "seat_number" integer not null,
  "seat_category" text default 'STANDARD'::text not null,
  "is_accessible" boolean default false not null,
  "is_active" boolean default true not null,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."screening_rooms" (
  "id" uuid default gen_random_uuid() not null,
  "cinema_id" uuid not null,
  "name" text not null,
  "screen_type" text default 'STANDARD'::text not null,
  "is_active" boolean default true not null,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."showtime_prices" (
  "showtime_id" uuid not null,
  "seat_category" text not null,
  "unit_price_vnd" bigint not null
);

create table public."showtime_seats" (
  "showtime_id" uuid not null,
  "room_id" uuid not null,
  "seat_id" uuid not null,
  "state" text default 'AVAILABLE'::text not null,
  "allocation_booking_id" uuid,
  "hold_expires_at" timestamp with time zone,
  "updated_at" timestamp with time zone default now() not null
);

create table public."showtimes" (
  "id" uuid default gen_random_uuid() not null,
  "movie_id" uuid not null,
  "room_id" uuid not null,
  "starts_at" timestamp with time zone not null,
  "ends_at" timestamp with time zone not null,
  "status" text default 'SCHEDULED'::text not null,
  "sales_open_at" timestamp with time zone,
  "sales_close_at" timestamp with time zone,
  "created_at" timestamp with time zone default now() not null,
  "updated_at" timestamp with time zone default now() not null
);

create table public."ticket_checkins" (
  "id" uuid default gen_random_uuid() not null,
  "ticket_id" uuid not null,
  "performed_by" uuid,
  "result" text not null,
  "reason" text,
  "occurred_at" timestamp with time zone default now() not null
);

create table public."tickets" (
  "id" uuid default gen_random_uuid() not null,
  "booking_item_id" uuid not null,
  "ticket_code" uuid default gen_random_uuid() not null,
  "status" text default 'ISSUED'::text not null,
  "issued_at" timestamp with time zone default now() not null,
  "checked_in_at" timestamp with time zone,
  "checked_in_by" uuid,
  "voided_at" timestamp with time zone
);

create table public."user_roles" (
  "user_id" uuid not null,
  "role" text not null,
  "granted_at" timestamp with time zone default now() not null
);

alter table public."admin_audit_logs" add constraint "admin_audit_logs_pkey" PRIMARY KEY (id);
alter table public."booking_items" add constraint "booking_items_pkey" PRIMARY KEY (id);
alter table public."booking_promotions" add constraint "booking_promotions_pkey" PRIMARY KEY (booking_id);
alter table public."booking_status_history" add constraint "booking_status_history_pkey" PRIMARY KEY (id);
alter table public."bookings" add constraint "bookings_pkey" PRIMARY KEY (id);
alter table public."cinemas" add constraint "cinemas_pkey" PRIMARY KEY (id);
alter table public."genres" add constraint "genres_pkey" PRIMARY KEY (id);
alter table public."movie_genres" add constraint "movie_genres_pkey" PRIMARY KEY (movie_id, genre_id);
alter table public."movies" add constraint "movies_pkey" PRIMARY KEY (id);
alter table public."payment_refunds" add constraint "payment_refunds_pkey" PRIMARY KEY (id);
alter table public."payment_webhook_events" add constraint "payment_webhook_events_pkey" PRIMARY KEY (id);
alter table public."payments" add constraint "payments_pkey" PRIMARY KEY (id);
alter table public."profiles" add constraint "profiles_pkey" PRIMARY KEY (user_id);
alter table public."promotions" add constraint "promotions_pkey" PRIMARY KEY (id);
alter table public."refund_items" add constraint "refund_items_pkey" PRIMARY KEY (id);
alter table public."room_seats" add constraint "room_seats_pkey" PRIMARY KEY (id);
alter table public."screening_rooms" add constraint "screening_rooms_pkey" PRIMARY KEY (id);
alter table public."showtime_prices" add constraint "showtime_prices_pkey" PRIMARY KEY (showtime_id, seat_category);
alter table public."showtime_seats" add constraint "showtime_seats_pkey" PRIMARY KEY (showtime_id, seat_id);
alter table public."showtimes" add constraint "showtimes_pkey" PRIMARY KEY (id);
alter table public."ticket_checkins" add constraint "ticket_checkins_pkey" PRIMARY KEY (id);
alter table public."tickets" add constraint "tickets_pkey" PRIMARY KEY (id);
alter table public."user_roles" add constraint "user_roles_pkey" PRIMARY KEY (user_id, role);
alter table public."booking_items" add constraint "booking_items_booking_id_seat_id_key" UNIQUE (booking_id, seat_id);
alter table public."booking_items" add constraint "booking_items_id_booking_id_key" UNIQUE (id, booking_id);
alter table public."bookings" add constraint "bookings_booking_code_key" UNIQUE (booking_code);
alter table public."bookings" add constraint "bookings_id_showtime_id_key" UNIQUE (id, showtime_id);
alter table public."bookings" add constraint "bookings_user_id_client_request_id_key" UNIQUE (user_id, client_request_id);
alter table public."genres" add constraint "genres_name_key" UNIQUE (name);
alter table public."genres" add constraint "genres_slug_key" UNIQUE (slug);
alter table public."payment_refunds" add constraint "payment_refunds_idempotency_key_key" UNIQUE (idempotency_key);
alter table public."payment_refunds" add constraint "payment_refunds_payment_id_provider_refund_id_key" UNIQUE (payment_id, provider_refund_id);
alter table public."payment_webhook_events" add constraint "payment_webhook_events_provider_provider_event_id_key" UNIQUE (provider, provider_event_id);
alter table public."payments" add constraint "payments_booking_id_attempt_no_key" UNIQUE (booking_id, attempt_no);
alter table public."payments" add constraint "payments_idempotency_key_key" UNIQUE (idempotency_key);
alter table public."payments" add constraint "payments_provider_provider_order_id_key" UNIQUE (provider, provider_order_id);
alter table public."payments" add constraint "payments_provider_provider_transaction_id_key" UNIQUE (provider, provider_transaction_id);
alter table public."profiles" add constraint "profiles_phone_e164_key" UNIQUE (phone_e164);
alter table public."promotions" add constraint "promotions_code_key" UNIQUE (code);
alter table public."refund_items" add constraint "refund_items_refund_id_booking_item_id_key" UNIQUE (refund_id, booking_item_id);
alter table public."room_seats" add constraint "room_seats_id_room_id_key" UNIQUE (id, room_id);
alter table public."room_seats" add constraint "room_seats_room_id_row_label_seat_number_key" UNIQUE (room_id, row_label, seat_number);
alter table public."room_seats" add constraint "room_seats_room_id_seat_code_key" UNIQUE (room_id, seat_code);
alter table public."screening_rooms" add constraint "screening_rooms_cinema_id_name_key" UNIQUE (cinema_id, name);
alter table public."showtimes" add constraint "showtimes_id_room_id_key" UNIQUE (id, room_id);
alter table public."tickets" add constraint "tickets_booking_item_id_key" UNIQUE (booking_item_id);
alter table public."tickets" add constraint "tickets_ticket_code_key" UNIQUE (ticket_code);
alter table public."booking_items" add constraint "booking_items_seat_category_snapshot_check" CHECK (seat_category_snapshot = ANY (ARRAY['STANDARD'::text, 'VIP'::text]));
alter table public."booking_items" add constraint "booking_items_unit_price_vnd_check" CHECK (unit_price_vnd > 0);
alter table public."booking_promotions" add constraint "booking_promotions_discount_vnd_check" CHECK (discount_vnd > 0);
alter table public."booking_status_history" add constraint "booking_status_history_source_check" CHECK (source = ANY (ARRAY['USER'::text, 'ADMIN'::text, 'SYSTEM'::text, 'PAYMENT_GATEWAY'::text]));
alter table public."bookings" add constraint "bookings_check" CHECK (total_vnd = (subtotal_vnd - discount_vnd));
alter table public."bookings" add constraint "bookings_check1" CHECK (expires_at > created_at);
alter table public."bookings" add constraint "bookings_currency_check" CHECK (currency = 'VND'::bpchar);
alter table public."bookings" add constraint "bookings_discount_vnd_check" CHECK (discount_vnd >= 0);
alter table public."bookings" add constraint "bookings_status_check" CHECK (status = ANY (ARRAY['PENDING_PAYMENT'::text, 'CONFIRMED'::text, 'EXPIRED'::text, 'CANCELLED'::text, 'REFUND_PENDING'::text, 'PARTIALLY_REFUNDED'::text, 'REFUNDED'::text, 'PAYMENT_REVIEW'::text]));
alter table public."bookings" add constraint "bookings_subtotal_vnd_check" CHECK (subtotal_vnd >= 0);
alter table public."bookings" add constraint "bookings_total_vnd_check" CHECK (total_vnd > 0);
alter table public."cinemas" add constraint "cinemas_name_check" CHECK (char_length(btrim(name)) >= 1 AND char_length(btrim(name)) <= 160);
alter table public."genres" add constraint "genres_name_check" CHECK (char_length(name) >= 1 AND char_length(name) <= 80);
alter table public."genres" add constraint "genres_slug_check" CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'::text);
alter table public."movies" add constraint "movies_duration_minutes_check" CHECK (duration_minutes >= 1 AND duration_minutes <= 600);
alter table public."movies" add constraint "movies_publication_status_check" CHECK (publication_status = ANY (ARRAY['DRAFT'::text, 'PUBLISHED'::text, 'ARCHIVED'::text]));
alter table public."movies" add constraint "movies_title_check" CHECK (char_length(btrim(title)) >= 1 AND char_length(btrim(title)) <= 200);
alter table public."payment_refunds" add constraint "payment_refunds_amount_vnd_check" CHECK (amount_vnd > 0);
alter table public."payment_refunds" add constraint "payment_refunds_check" CHECK (status <> 'SUCCEEDED'::text OR completed_at IS NOT NULL);
alter table public."payment_refunds" add constraint "payment_refunds_status_check" CHECK (status = ANY (ARRAY['REQUESTED'::text, 'PENDING'::text, 'SUCCEEDED'::text, 'FAILED'::text]));
alter table public."payment_webhook_events" add constraint "payment_webhook_events_processing_status_check" CHECK (processing_status = ANY (ARRAY['RECEIVED'::text, 'PROCESSED'::text, 'IGNORED'::text, 'FAILED'::text]));
alter table public."payment_webhook_events" add constraint "payment_webhook_events_provider_check" CHECK (provider = ANY (ARRAY['VNPAY'::text, 'MOMO'::text, 'ZALOPAY'::text, 'STRIPE'::text]));
alter table public."payments" add constraint "payments_amount_vnd_check" CHECK (amount_vnd > 0);
alter table public."payments" add constraint "payments_attempt_no_check" CHECK (attempt_no > 0);
alter table public."payments" add constraint "payments_check" CHECK (status <> 'SUCCEEDED'::text OR paid_at IS NOT NULL);
alter table public."payments" add constraint "payments_currency_check" CHECK (currency = 'VND'::bpchar);
alter table public."payments" add constraint "payments_provider_check" CHECK (provider = ANY (ARRAY['VNPAY'::text, 'MOMO'::text, 'ZALOPAY'::text, 'STRIPE'::text]));
alter table public."payments" add constraint "payments_status_check" CHECK (status = ANY (ARRAY['INITIATED'::text, 'PENDING'::text, 'SUCCEEDED'::text, 'FAILED'::text, 'CANCELLED'::text, 'EXPIRED'::text]));
alter table public."profiles" add constraint "profiles_name_length" CHECK (char_length(full_name) <= 120);
alter table public."profiles" add constraint "profiles_phone_format" CHECK (phone_e164 IS NULL OR phone_e164 ~ '^\+[1-9][0-9]{7,14}$'::text);
alter table public."promotions" add constraint "promotions_check" CHECK (ends_at > starts_at);
alter table public."promotions" add constraint "promotions_check1" CHECK (discount_type <> 'PERCENT'::text OR discount_value <= 100);
alter table public."promotions" add constraint "promotions_code_check" CHECK (code ~ '^[A-Z0-9_-]{3,30}$'::text);
alter table public."promotions" add constraint "promotions_discount_type_check" CHECK (discount_type = ANY (ARRAY['FIXED_VND'::text, 'PERCENT'::text]));
alter table public."promotions" add constraint "promotions_discount_value_check" CHECK (discount_value > 0);
alter table public."promotions" add constraint "promotions_max_discount_vnd_check" CHECK (max_discount_vnd IS NULL OR max_discount_vnd > 0);
alter table public."promotions" add constraint "promotions_min_order_vnd_check" CHECK (min_order_vnd >= 0);
alter table public."promotions" add constraint "promotions_per_user_limit_check" CHECK (per_user_limit > 0);
alter table public."promotions" add constraint "promotions_usage_limit_check" CHECK (usage_limit IS NULL OR usage_limit > 0);
alter table public."refund_items" add constraint "refund_items_refund_amount_vnd_check" CHECK (refund_amount_vnd > 0);
alter table public."room_seats" add constraint "room_seats_seat_category_check" CHECK (seat_category = ANY (ARRAY['STANDARD'::text, 'VIP'::text]));
alter table public."room_seats" add constraint "room_seats_seat_number_check" CHECK (seat_number > 0);
alter table public."screening_rooms" add constraint "screening_rooms_name_check" CHECK (char_length(btrim(name)) >= 1 AND char_length(btrim(name)) <= 80);
alter table public."screening_rooms" add constraint "screening_rooms_screen_type_check" CHECK (screen_type = ANY (ARRAY['STANDARD'::text, 'IMAX'::text, 'THREE_D'::text, 'VIP'::text]));
alter table public."showtime_prices" add constraint "showtime_prices_seat_category_check" CHECK (seat_category = ANY (ARRAY['STANDARD'::text, 'VIP'::text]));
alter table public."showtime_prices" add constraint "showtime_prices_unit_price_vnd_check" CHECK (unit_price_vnd > 0);
alter table public."showtime_seats" add constraint "showtime_seats_state_check" CHECK (state = ANY (ARRAY['AVAILABLE'::text, 'HELD'::text, 'BOOKED'::text, 'BLOCKED'::text]));
alter table public."showtime_seats" add constraint "showtime_seats_valid_state" CHECK ((state = ANY (ARRAY['AVAILABLE'::text, 'BLOCKED'::text])) AND allocation_booking_id IS NULL AND hold_expires_at IS NULL OR state = 'HELD'::text AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NOT NULL OR state = 'BOOKED'::text AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NULL);
alter table public."showtimes" add constraint "showtimes_check" CHECK (ends_at > starts_at);
alter table public."showtimes" add constraint "showtimes_check1" CHECK (sales_close_at IS NULL OR sales_close_at <= starts_at);
alter table public."showtimes" add constraint "showtimes_check2" CHECK (sales_open_at IS NULL OR sales_close_at IS NULL OR sales_open_at < sales_close_at);
alter table public."showtimes" add constraint "showtimes_status_check" CHECK (status = ANY (ARRAY['SCHEDULED'::text, 'COMPLETED'::text, 'CANCELLED'::text]));
alter table public."ticket_checkins" add constraint "ticket_checkins_result_check" CHECK (result = ANY (ARRAY['ACCEPTED'::text, 'REJECTED'::text]));
alter table public."tickets" add constraint "tickets_check" CHECK (status <> 'USED'::text OR checked_in_at IS NOT NULL);
alter table public."tickets" add constraint "tickets_check1" CHECK (status <> 'VOID'::text OR voided_at IS NOT NULL);
alter table public."tickets" add constraint "tickets_status_check" CHECK (status = ANY (ARRAY['ISSUED'::text, 'USED'::text, 'VOID'::text]));
alter table public."user_roles" add constraint "user_roles_role_check" CHECK (role = ANY (ARRAY['CUSTOMER'::text, 'ADMIN'::text, 'STAFF'::text]));
alter table public."admin_audit_logs" add constraint "admin_audit_logs_actor_user_id_fkey" FOREIGN KEY (actor_user_id) REFERENCES auth.users(id) ON DELETE SET NULL;
alter table public."booking_items" add constraint "booking_items_booking_id_showtime_id_fkey" FOREIGN KEY (booking_id, showtime_id) REFERENCES bookings(id, showtime_id) ON DELETE RESTRICT;
alter table public."booking_items" add constraint "booking_items_showtime_id_seat_id_fkey" FOREIGN KEY (showtime_id, seat_id) REFERENCES showtime_seats(showtime_id, seat_id) ON DELETE RESTRICT;
alter table public."booking_promotions" add constraint "booking_promotions_booking_id_fkey" FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE RESTRICT;
alter table public."booking_promotions" add constraint "booking_promotions_promotion_id_fkey" FOREIGN KEY (promotion_id) REFERENCES promotions(id) ON DELETE RESTRICT;
alter table public."booking_status_history" add constraint "booking_status_history_actor_user_id_fkey" FOREIGN KEY (actor_user_id) REFERENCES auth.users(id) ON DELETE SET NULL;
alter table public."booking_status_history" add constraint "booking_status_history_booking_id_fkey" FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE RESTRICT;
alter table public."bookings" add constraint "bookings_showtime_id_fkey" FOREIGN KEY (showtime_id) REFERENCES showtimes(id) ON DELETE RESTRICT;
alter table public."bookings" add constraint "bookings_user_id_fkey" FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE RESTRICT;
alter table public."movie_genres" add constraint "movie_genres_genre_id_fkey" FOREIGN KEY (genre_id) REFERENCES genres(id) ON DELETE RESTRICT;
alter table public."movie_genres" add constraint "movie_genres_movie_id_fkey" FOREIGN KEY (movie_id) REFERENCES movies(id) ON DELETE CASCADE;
alter table public."payment_refunds" add constraint "payment_refunds_payment_id_fkey" FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT;
alter table public."payment_refunds" add constraint "payment_refunds_requested_by_fkey" FOREIGN KEY (requested_by) REFERENCES auth.users(id) ON DELETE SET NULL;
alter table public."payment_webhook_events" add constraint "payment_webhook_events_payment_id_fkey" FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE RESTRICT;
alter table public."payments" add constraint "payments_booking_id_fkey" FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE RESTRICT;
alter table public."profiles" add constraint "profiles_user_id_fkey" FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;
alter table public."refund_items" add constraint "refund_items_booking_item_id_fkey" FOREIGN KEY (booking_item_id) REFERENCES booking_items(id) ON DELETE RESTRICT;
alter table public."refund_items" add constraint "refund_items_refund_id_fkey" FOREIGN KEY (refund_id) REFERENCES payment_refunds(id) ON DELETE RESTRICT;
alter table public."room_seats" add constraint "room_seats_room_id_fkey" FOREIGN KEY (room_id) REFERENCES screening_rooms(id) ON DELETE RESTRICT;
alter table public."screening_rooms" add constraint "screening_rooms_cinema_id_fkey" FOREIGN KEY (cinema_id) REFERENCES cinemas(id) ON DELETE RESTRICT;
alter table public."showtime_prices" add constraint "showtime_prices_showtime_id_fkey" FOREIGN KEY (showtime_id) REFERENCES showtimes(id) ON DELETE CASCADE;
alter table public."showtime_seats" add constraint "showtime_seats_allocation_booking_id_showtime_id_fkey" FOREIGN KEY (allocation_booking_id, showtime_id) REFERENCES bookings(id, showtime_id) ON DELETE RESTRICT;
alter table public."showtime_seats" add constraint "showtime_seats_seat_id_room_id_fkey" FOREIGN KEY (seat_id, room_id) REFERENCES room_seats(id, room_id) ON DELETE RESTRICT;
alter table public."showtime_seats" add constraint "showtime_seats_showtime_id_room_id_fkey" FOREIGN KEY (showtime_id, room_id) REFERENCES showtimes(id, room_id) ON DELETE RESTRICT;
alter table public."showtimes" add constraint "showtimes_movie_id_fkey" FOREIGN KEY (movie_id) REFERENCES movies(id) ON DELETE RESTRICT;
alter table public."showtimes" add constraint "showtimes_room_id_fkey" FOREIGN KEY (room_id) REFERENCES screening_rooms(id) ON DELETE RESTRICT;
alter table public."ticket_checkins" add constraint "ticket_checkins_performed_by_fkey" FOREIGN KEY (performed_by) REFERENCES auth.users(id) ON DELETE SET NULL;
alter table public."ticket_checkins" add constraint "ticket_checkins_ticket_id_fkey" FOREIGN KEY (ticket_id) REFERENCES tickets(id) ON DELETE RESTRICT;
alter table public."tickets" add constraint "tickets_booking_item_id_fkey" FOREIGN KEY (booking_item_id) REFERENCES booking_items(id) ON DELETE RESTRICT;
alter table public."tickets" add constraint "tickets_checked_in_by_fkey" FOREIGN KEY (checked_in_by) REFERENCES auth.users(id) ON DELETE SET NULL;
alter table public."user_roles" add constraint "user_roles_user_id_fkey" FOREIGN KEY (user_id) REFERENCES auth.users(id) ON DELETE CASCADE;
alter table public."showtimes" add constraint "showtimes_room_time_no_overlap" EXCLUDE USING gist (room_id WITH =, tstzrange(starts_at, ends_at, '[)'::text) WITH &&) WHERE (status <> 'CANCELLED'::text);

CREATE INDEX idx_audit_entity ON public.admin_audit_logs USING btree (entity_type, entity_id, occurred_at);
CREATE INDEX idx_booking_items_showtime_seat ON public.booking_items USING btree (showtime_id, seat_id);
CREATE INDEX idx_booking_promotions_promotion ON public.booking_promotions USING btree (promotion_id);
CREATE INDEX idx_booking_history_booking ON public.booking_status_history USING btree (booking_id, changed_at);
CREATE INDEX idx_bookings_pending_expiry ON public.bookings USING btree (expires_at) WHERE (status = 'PENDING_PAYMENT'::text);
CREATE INDEX idx_bookings_showtime_status ON public.bookings USING btree (showtime_id, status);
CREATE INDEX idx_bookings_user_created ON public.bookings USING btree (user_id, created_at DESC);
CREATE INDEX idx_movie_genres_genre ON public.movie_genres USING btree (genre_id);
CREATE INDEX idx_movies_publication ON public.movies USING btree (publication_status, release_date);
CREATE INDEX idx_refunds_payment ON public.payment_refunds USING btree (payment_id);
CREATE INDEX idx_webhooks_payment ON public.payment_webhook_events USING btree (payment_id);
CREATE INDEX idx_payments_booking_status ON public.payments USING btree (booking_id, status);
CREATE INDEX idx_refund_items_booking_item ON public.refund_items USING btree (booking_item_id);
CREATE INDEX idx_room_seats_room_active ON public.room_seats USING btree (room_id, is_active);
CREATE INDEX idx_screening_rooms_cinema ON public.screening_rooms USING btree (cinema_id);
CREATE INDEX idx_showtime_seats_booking ON public.showtime_seats USING btree (allocation_booking_id) WHERE (allocation_booking_id IS NOT NULL);
CREATE INDEX idx_showtime_seats_hold_expiry ON public.showtime_seats USING btree (hold_expires_at) WHERE (state = 'HELD'::text);
CREATE INDEX idx_showtimes_movie_start ON public.showtimes USING btree (movie_id, starts_at) WHERE (status = 'SCHEDULED'::text);
CREATE INDEX idx_showtimes_room_start ON public.showtimes USING btree (room_id, starts_at);
CREATE INDEX idx_checkins_ticket_time ON public.ticket_checkins USING btree (ticket_id, occurred_at);

create or replace view public."seat_availability" with (security_invoker = true) as
SELECT ss.showtime_id,
    ss.seat_id,
    rs.seat_code,
    rs.row_label,
    rs.seat_number,
    rs.seat_category,
        CASE
            WHEN ss.state = 'HELD'::text AND ss.hold_expires_at <= now() THEN 'AVAILABLE'::text
            ELSE ss.state
        END AS display_state,
    ss.hold_expires_at
   FROM showtime_seats ss
     JOIN room_seats rs ON rs.id = ss.seat_id
     JOIN showtimes sh ON sh.id = ss.showtime_id
  WHERE sh.status = 'SCHEDULED'::text;;

commit;
