-- RLS, policies, triggers and grants exported from linked Supabase on 2026-11-30.
-- Apply after the base tables and before the RPC baseline. No data or secrets.

begin;
create schema if not exists private;
set local search_path = public, private;

CREATE OR REPLACE FUNCTION private.create_showtime_inventory()
 RETURNS trigger
 LANGUAGE plpgsql
 SECURITY DEFINER
 SET search_path TO ''
AS $function$
BEGIN
  INSERT INTO public.showtime_seats(showtime_id, room_id, seat_id, state)
  SELECT NEW.id, NEW.room_id, rs.id, 'AVAILABLE'
  FROM public.room_seats AS rs
  WHERE rs.room_id = NEW.room_id AND rs.is_active;
  RETURN NEW;
END;
$function$;
revoke all on function "private"."create_showtime_inventory"() from public, anon, authenticated;

CREATE OR REPLACE FUNCTION private.touch_updated_at()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
BEGIN
  NEW.updated_at = now();
  RETURN NEW;
END;
$function$;
revoke all on function "private"."touch_updated_at"() from public, anon, authenticated;

CREATE OR REPLACE FUNCTION public.enforce_showtime_release_date()
 RETURNS trigger
 LANGUAGE plpgsql
 SET search_path TO ''
AS $function$
declare
  v_release_date date;
  v_time_zone text;
begin
  select m.release_date, c.time_zone
    into v_release_date, v_time_zone
  from public.movies m
  join public.screening_rooms r on r.id = new.room_id
  join public.cinemas c on c.id = r.cinema_id
  where m.id = new.movie_id;

  if v_release_date is not null
     and (new.starts_at at time zone coalesce(nullif(v_time_zone, ''), 'Asia/Ho_Chi_Minh'))::date < v_release_date then
    raise exception 'SHOWTIME_BEFORE_RELEASE'
      using errcode = 'PT422', hint = 'Suất chiếu không được bắt đầu trước ngày khởi chiếu của phim.';
  end if;
  return new;
end;
$function$;
revoke all on function "public"."enforce_showtime_release_date"() from public, anon, authenticated;

drop trigger if exists "touch_bookings_updated_at" on "public"."bookings";
CREATE TRIGGER touch_bookings_updated_at BEFORE UPDATE ON "public"."bookings" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_cinemas_updated_at" on "public"."cinemas";
CREATE TRIGGER touch_cinemas_updated_at BEFORE UPDATE ON "public"."cinemas" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_movies_updated_at" on "public"."movies";
CREATE TRIGGER touch_movies_updated_at BEFORE UPDATE ON "public"."movies" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_payments_updated_at" on "public"."payments";
CREATE TRIGGER touch_payments_updated_at BEFORE UPDATE ON "public"."payments" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_profiles_updated_at" on "public"."profiles";
CREATE TRIGGER touch_profiles_updated_at BEFORE UPDATE ON "public"."profiles" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_room_seats_updated_at" on "public"."room_seats";
CREATE TRIGGER touch_room_seats_updated_at BEFORE UPDATE ON "public"."room_seats" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_screening_rooms_updated_at" on "public"."screening_rooms";
CREATE TRIGGER touch_screening_rooms_updated_at BEFORE UPDATE ON "public"."screening_rooms" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "touch_showtime_seats_updated_at" on "public"."showtime_seats";
CREATE TRIGGER touch_showtime_seats_updated_at BEFORE UPDATE ON "public"."showtime_seats" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();
drop trigger if exists "cineapp_on_showtime_created" on "public"."showtimes";
CREATE TRIGGER cineapp_on_showtime_created AFTER INSERT ON "public"."showtimes" FOR EACH ROW EXECUTE FUNCTION private.create_showtime_inventory();
drop trigger if exists "showtimes_release_date_guard" on "public"."showtimes";
CREATE TRIGGER showtimes_release_date_guard BEFORE INSERT OR UPDATE OF movie_id, room_id, starts_at ON "public"."showtimes" FOR EACH ROW EXECUTE FUNCTION enforce_showtime_release_date();
drop trigger if exists "touch_showtimes_updated_at" on "public"."showtimes";
CREATE TRIGGER touch_showtimes_updated_at BEFORE UPDATE ON "public"."showtimes" FOR EACH ROW EXECUTE FUNCTION private.touch_updated_at();

alter table "public"."admin_audit_logs" enable row level security;
alter table "public"."booking_items" enable row level security;
alter table "public"."booking_promotions" enable row level security;
alter table "public"."booking_status_history" enable row level security;
alter table "public"."bookings" enable row level security;
alter table "public"."cinemas" enable row level security;
alter table "public"."genres" enable row level security;
alter table "public"."movie_genres" enable row level security;
alter table "public"."movies" enable row level security;
alter table "public"."payment_refunds" enable row level security;
alter table "public"."payment_webhook_events" enable row level security;
alter table "public"."payments" enable row level security;
alter table "public"."profiles" enable row level security;
alter table "public"."promotions" enable row level security;
alter table "public"."refund_items" enable row level security;
alter table "public"."room_seats" enable row level security;
alter table "public"."screening_rooms" enable row level security;
alter table "public"."showtime_prices" enable row level security;
alter table "public"."showtime_seats" enable row level security;
alter table "public"."showtimes" enable row level security;
alter table "public"."ticket_checkins" enable row level security;
alter table "public"."tickets" enable row level security;
alter table "public"."user_roles" enable row level security;

drop policy if exists "booking_items_read_self" on "public"."booking_items";
create policy "booking_items_read_self" on "public"."booking_items" as permissive for select to "authenticated" using ((EXISTS ( SELECT 1
   FROM bookings b
  WHERE ((b.id = booking_items.booking_id) AND (b.user_id = ( SELECT auth.uid() AS uid))))));
drop policy if exists "booking_read_self" on "public"."bookings";
create policy "booking_read_self" on "public"."bookings" as permissive for select to "authenticated" using ((user_id = ( SELECT auth.uid() AS uid)));
drop policy if exists "active_cinemas_read" on "public"."cinemas";
create policy "active_cinemas_read" on "public"."cinemas" as permissive for select to "anon", "authenticated" using (is_active);
drop policy if exists "genres_public_read" on "public"."genres";
create policy "genres_public_read" on "public"."genres" as permissive for select to "anon", "authenticated" using (true);
drop policy if exists "published_movie_genres_read" on "public"."movie_genres";
create policy "published_movie_genres_read" on "public"."movie_genres" as permissive for select to "anon", "authenticated" using ((EXISTS ( SELECT 1
   FROM movies m
  WHERE ((m.id = movie_genres.movie_id) AND (m.publication_status = 'PUBLISHED'::text)))));
drop policy if exists "published_movies_read" on "public"."movies";
create policy "published_movies_read" on "public"."movies" as permissive for select to "anon", "authenticated" using ((publication_status = 'PUBLISHED'::text));
drop policy if exists "refunds_read_self" on "public"."payment_refunds";
create policy "refunds_read_self" on "public"."payment_refunds" as permissive for select to "authenticated" using ((EXISTS ( SELECT 1
   FROM (payments p
     JOIN bookings b ON ((b.id = p.booking_id)))
  WHERE ((p.id = payment_refunds.payment_id) AND (b.user_id = ( SELECT auth.uid() AS uid))))));
drop policy if exists "payments_read_self" on "public"."payments";
create policy "payments_read_self" on "public"."payments" as permissive for select to "authenticated" using ((EXISTS ( SELECT 1
   FROM bookings b
  WHERE ((b.id = payments.booking_id) AND (b.user_id = ( SELECT auth.uid() AS uid))))));
drop policy if exists "profile_edit_self" on "public"."profiles";
create policy "profile_edit_self" on "public"."profiles" as permissive for update to "authenticated" using ((user_id = ( SELECT auth.uid() AS uid))) with check ((user_id = ( SELECT auth.uid() AS uid)));
drop policy if exists "profile_read_self" on "public"."profiles";
create policy "profile_read_self" on "public"."profiles" as permissive for select to "authenticated" using ((user_id = ( SELECT auth.uid() AS uid)));
drop policy if exists "refund_items_read_self" on "public"."refund_items";
create policy "refund_items_read_self" on "public"."refund_items" as permissive for select to "authenticated" using ((EXISTS ( SELECT 1
   FROM ((payment_refunds r
     JOIN payments p ON ((p.id = r.payment_id)))
     JOIN bookings b ON ((b.id = p.booking_id)))
  WHERE ((r.id = refund_items.refund_id) AND (b.user_id = ( SELECT auth.uid() AS uid))))));
drop policy if exists "active_physical_seats_read" on "public"."room_seats";
create policy "active_physical_seats_read" on "public"."room_seats" as permissive for select to "anon", "authenticated" using ((is_active AND (EXISTS ( SELECT 1
   FROM screening_rooms r
  WHERE ((r.id = room_seats.room_id) AND r.is_active)))));
drop policy if exists "active_rooms_read" on "public"."screening_rooms";
create policy "active_rooms_read" on "public"."screening_rooms" as permissive for select to "anon", "authenticated" using ((is_active AND (EXISTS ( SELECT 1
   FROM cinemas c
  WHERE ((c.id = screening_rooms.cinema_id) AND c.is_active)))));
drop policy if exists "public_showtime_prices_read" on "public"."showtime_prices";
create policy "public_showtime_prices_read" on "public"."showtime_prices" as permissive for select to "anon", "authenticated" using ((EXISTS ( SELECT 1
   FROM showtimes sh
  WHERE ((sh.id = showtime_prices.showtime_id) AND (sh.status = 'SCHEDULED'::text)))));
drop policy if exists "public_seat_inventory_read" on "public"."showtime_seats";
create policy "public_seat_inventory_read" on "public"."showtime_seats" as permissive for select to "anon", "authenticated" using ((EXISTS ( SELECT 1
   FROM showtimes sh
  WHERE ((sh.id = showtime_seats.showtime_id) AND (sh.status = 'SCHEDULED'::text)))));
drop policy if exists "public_showtimes_read" on "public"."showtimes";
create policy "public_showtimes_read" on "public"."showtimes" as permissive for select to "anon", "authenticated" using (((status = 'SCHEDULED'::text) AND (EXISTS ( SELECT 1
   FROM movies m
  WHERE ((m.id = showtimes.movie_id) AND (m.publication_status = 'PUBLISHED'::text))))));
drop policy if exists "tickets_read_self" on "public"."tickets";
create policy "tickets_read_self" on "public"."tickets" as permissive for select to "authenticated" using ((EXISTS ( SELECT 1
   FROM (booking_items bi
     JOIN bookings b ON ((b.id = bi.booking_id)))
  WHERE ((bi.id = tickets.booking_item_id) AND (b.user_id = ( SELECT auth.uid() AS uid))))));
drop policy if exists "roles_read_self" on "public"."user_roles";
create policy "roles_read_self" on "public"."user_roles" as permissive for select to "authenticated" using ((user_id = ( SELECT auth.uid() AS uid)));

revoke all on table "public"."admin_audit_logs" from anon, authenticated;
revoke all on table "public"."booking_items" from anon, authenticated;
revoke all on table "public"."booking_promotions" from anon, authenticated;
revoke all on table "public"."booking_status_history" from anon, authenticated;
revoke all on table "public"."bookings" from anon, authenticated;
revoke all on table "public"."cinemas" from anon, authenticated;
revoke all on table "public"."genres" from anon, authenticated;
revoke all on table "public"."movie_genres" from anon, authenticated;
revoke all on table "public"."movies" from anon, authenticated;
revoke all on table "public"."payment_refunds" from anon, authenticated;
revoke all on table "public"."payment_webhook_events" from anon, authenticated;
revoke all on table "public"."payments" from anon, authenticated;
revoke all on table "public"."profiles" from anon, authenticated;
revoke all on table "public"."promotions" from anon, authenticated;
revoke all on table "public"."refund_items" from anon, authenticated;
revoke all on table "public"."room_seats" from anon, authenticated;
revoke all on table "public"."screening_rooms" from anon, authenticated;
revoke all on table "public"."showtime_prices" from anon, authenticated;
revoke all on table "public"."showtime_seats" from anon, authenticated;
revoke all on table "public"."showtimes" from anon, authenticated;
revoke all on table "public"."ticket_checkins" from anon, authenticated;
revoke all on table "public"."tickets" from anon, authenticated;
revoke all on table "public"."user_roles" from anon, authenticated;
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."admin_audit_logs" to "service_role";
grant SELECT on table "public"."booking_items" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."booking_items" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."booking_promotions" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."booking_status_history" to "service_role";
grant SELECT on table "public"."bookings" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."bookings" to "service_role";
grant SELECT on table "public"."cinemas" to "anon";
grant SELECT on table "public"."cinemas" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."cinemas" to "service_role";
grant SELECT on table "public"."genres" to "anon";
grant SELECT on table "public"."genres" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."genres" to "service_role";
grant SELECT on table "public"."movie_genres" to "anon";
grant SELECT on table "public"."movie_genres" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."movie_genres" to "service_role";
grant SELECT on table "public"."movies" to "anon";
grant SELECT on table "public"."movies" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."movies" to "service_role";
grant SELECT on table "public"."payment_refunds" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."payment_refunds" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."payment_webhook_events" to "service_role";
grant SELECT on table "public"."payments" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."payments" to "service_role";
grant SELECT on table "public"."profiles" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."profiles" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."promotions" to "service_role";
grant SELECT on table "public"."refund_items" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."refund_items" to "service_role";
grant SELECT on table "public"."room_seats" to "anon";
grant SELECT on table "public"."room_seats" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."room_seats" to "service_role";
grant SELECT on table "public"."screening_rooms" to "anon";
grant SELECT on table "public"."screening_rooms" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."screening_rooms" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."seat_availability" to "anon";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."seat_availability" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."seat_availability" to "service_role";
grant SELECT on table "public"."showtime_prices" to "anon";
grant SELECT on table "public"."showtime_prices" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."showtime_prices" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."showtime_seats" to "service_role";
grant SELECT on table "public"."showtimes" to "anon";
grant SELECT on table "public"."showtimes" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."showtimes" to "service_role";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."ticket_checkins" to "service_role";
grant SELECT on table "public"."tickets" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."tickets" to "service_role";
grant SELECT on table "public"."user_roles" to "authenticated";
grant DELETE, INSERT, REFERENCES, SELECT, TRIGGER, TRUNCATE, UPDATE on table "public"."user_roles" to "service_role";

commit;
