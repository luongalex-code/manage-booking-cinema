from pathlib import Path
import urllib.request,urllib.error,urllib.parse,json,datetime,hashlib
p={}
for line in Path('local.properties').read_text(encoding='utf-8').splitlines():
    if '=' in line and not line.lstrip().startswith('#'):
        k,v=line.split('=',1);p[k.strip()]=v.strip().replace('\\:',':')
base=p['SUPABASE_URL'].rstrip('/')
if base!='https://otlhrzwjssuciyvetwwl.supabase.co':raise SystemExit('Unexpected project')
results=[]; data={}
queries=[('openapi','/?','application/openapi+json'),('seats','/seat_availability?select=showtime_id,seat_id,seat_code,seat_category,display_state&limit=200','application/json'),('prices','/showtime_prices?select=showtime_id,seat_category,unit_price_vnd&limit=100','application/json'),('showtimes','/showtimes?select=id,starts_at,status,sales_open_at,sales_close_at&limit=50','application/json'),('own_hold','/rpc/get_my_active_hold_seats?p_showtime_id=00000000-0000-0000-0000-000000000000','application/json'),('status','/rpc/get_booking_hold_status?p_booking_id=00000000-0000-0000-0000-000000000000','application/json'),('hold_signature_get','/rpc/hold_seats_and_create_booking?p_showtime_id=00000000-0000-0000-0000-000000000000&p_seat_ids=%7B%7D&p_client_request_id=00000000-0000-0000-0000-000000000000','application/json'),('release_signature_get','/rpc/release_seat_hold?p_booking_id=00000000-0000-0000-0000-000000000000','application/json')]
future=(datetime.datetime.now(datetime.timezone.utc)+datetime.timedelta(minutes=30)).isoformat()
select='id,movie_id,room_id,starts_at,status,sales_open_at,sales_close_at,movies(id,title,publication_status),screening_rooms(id,name,is_active,cinemas(id,name,is_active)),showtime_prices(seat_category,unit_price_vnd)'
queries.append(('candidate_showtimes','/showtimes?'+urllib.parse.urlencode({'select':select,'starts_at':'gt.'+future,'status':'eq.SCHEDULED','order':'starts_at.asc','limit':'3'}),'application/json'))
for name,path,accept in queries:
    try:
        req=urllib.request.Request(base+'/rest/v1'+path,headers={'apikey':p['SUPABASE_PUBLISHABLE_KEY'],'Accept':accept},method='GET')
        with urllib.request.urlopen(req,timeout=20) as r: status=r.status;raw=r.read()
    except urllib.error.HTTPError as e:status=e.code;raw=e.read()
    except Exception as e:
        results.append({'probe':name,'error_type':type(e).__name__,'network_error':str(e.reason) if isinstance(e,urllib.error.URLError) else 'request failed'});continue
    try:body=json.loads(raw)
    except Exception:body=None
    row={'probe':name,'method':'GET','path':path,'http':status}
    if isinstance(body,dict) and 'code' in body:row.update({k:body.get(k) for k in ['code','message','details','hint']})
    if name=='openapi' and status==200 and isinstance(body,dict):
        paths=body.get('paths',{});row['required_rpc_paths_visible']={n:'/rpc/'+n in paths for n in ['hold_seats_and_create_booking','get_my_active_hold_seats','get_booking_hold_status','release_seat_hold','expire_pending_bookings']}
        row['visible_schema_names']=sorted(body.get('definitions',{}))
    if isinstance(body,list):
        row['row_count']=len(body);data[name]=body
        if name=='candidate_showtimes':
            for st in body:
                queries.append(('candidate_seats_'+st['id'],'/seat_availability?'+urllib.parse.urlencode({'select':'showtime_id,seat_id,seat_code,seat_category,display_state,hold_expires_at','showtime_id':'eq.'+st['id'],'order':'row_label.asc,seat_number.asc','limit':'200'}),'application/json'))
    results.append(row)
output={'observed_at':datetime.datetime.now(datetime.timezone(datetime.timedelta(hours=7))).isoformat(),'project_ref':'otlhrzwjssuciyvetwwl','credential_role':'publishable key only; no user JWT','requests':results,'public_catalog_samples':data}
Path('agent-review/reports/T06B_READONLY_HTTP_EVIDENCE.json').write_text(json.dumps(output,ensure_ascii=False,indent=2),encoding='utf-8')
print(json.dumps({'observed_at':output['observed_at'],'requests':results},ensure_ascii=False,indent=2))
