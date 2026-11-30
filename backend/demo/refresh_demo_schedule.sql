-- Run manually on the DEMO project only when fewer than 30 days of showtimes remain.
-- It moves only scheduled showtimes without bookings and preserves duration/order.
begin;

do $$
declare
  last_free_showtime timestamptz;
  shift_by interval;
begin
  select max(s.starts_at) into last_free_showtime
  from public.showtimes s
  where s.status = 'SCHEDULED'
    and not exists (select 1 from public.bookings b where b.showtime_id = s.id);

  if last_free_showtime is null or last_free_showtime >= now() + interval '30 days' then
    return;
  end if;

  shift_by := date_trunc('day', now() + interval '90 days') - date_trunc('day', last_free_showtime);
  update public.showtimes s
  set starts_at = s.starts_at + shift_by,
      ends_at = s.ends_at + shift_by,
      sales_open_at = case when s.sales_open_at is null then null else s.sales_open_at + shift_by end,
      sales_close_at = case when s.sales_close_at is null then null else s.sales_close_at + shift_by end,
      updated_at = clock_timestamp()
  where s.status = 'SCHEDULED'
    and not exists (select 1 from public.bookings b where b.showtime_id = s.id);
end $$;

commit;

select min(starts_at) future_from, max(starts_at) future_to, count(*) showtime_count
from public.showtimes where status = 'SCHEDULED' and starts_at > now();
