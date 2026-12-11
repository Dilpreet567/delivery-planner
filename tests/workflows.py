"""Run only against a disposable demo database. Uses the standard library."""
import datetime as dt, urllib.request as http, urllib.error, json, threading
from http.server import HTTPServer,BaseHTTPRequestHandler
from http.cookiejar import CookieJar
from uuid import uuid4

start=dt.date.today()
def day(n):return (start+dt.timedelta(days=n)).isoformat()
class Feed(BaseHTTPRequestHandler):
    valid=True
    def do_GET(self):
        self.send_response(200 if Feed.valid else 503)
        self.end_headers()
        self.wfile.write(json.dumps(dict(allocations=[dict(resource='Test',workId='A',date=day(n),dayHours=8,percent=50) for n in range(1,21)])).encode())
client=http.build_opener(http.HTTPCookieProcessor(CookieJar()))
def request(path,data=None,expected=200):
    req=http.Request('http://localhost:3101/api/'+path,None if data is None else json.dumps(data).encode(),{'Content-Type':'application/json'})
    try:
        r=client.open(req)
    except urllib.error.HTTPError as err:
        r=err
    result=r.read()
    assert r.status==expected,(path,r.status,result[:250])
    return json.loads(result) if result else None
assert request('session')['demo']
server=HTTPServer(('127.0.0.1',3102),Feed)
threading.Thread(target=server.serve_forever,daemon=True).start()
p=request('projects',dict(name='Test '+str(uuid4()),pm='Taylor',zone='UTC',email='pm@example.invalid',sponsor='QA',introduction='Exercise',outcome='Pass',target=day(22),start=day(-2),external='Project'))
base='projects/'+p['id']+'/'
def change(op,expected=200,**data):
    global p
    result=request(base+op,dict(revision=p['revision'],**data),expected)
    if expected==200 and op!='scenario':p=result
    return result
task=dict(name='Build',role='Developer',estimate=16,remaining=16,weekly=40,mapping='A')
change('service',name='Example',kind='New',scope='Test',owner='Alice',team='Platform',required=True,tasks=[task])
v=p['services'][0];t=v['tasks'][0]
request(base+'submit',{'revision':0},400)
change('submit');change('approve',reason='Plan')
original=p['baseline']
assert change('scenario',id=t['id'],weekly=0)['forecast']==''
change('sync')
assert p['baseline']==original and p['forecast']!=original and p['synced']
Feed.valid=False
prev=p['synced'];change('sync')
assert p['syncError'] and p['synced']==prev
change('document',title='Runbook',due=day(-1),owner='Alice',reviewer='Alex Morgan',required=True)
doc=p['docs'][0]['id']
change('confirm')
assert len([m for m in request(base+'log')['mail'] if 'Runbook' in m['subject']])==1
change('progress',service=v['id'],id=t['id'],at=day(0),mode='finish',remaining=0)
change('close',400)
change('evidence',id=doc,url='https://example.org/1',version='1')
change('review',id=doc,approve=True)
assert p['ready']
change('evidence',id=doc,url='https://example.org/2',version='2')
assert not p['ready']
change('close',400)
change('review',id=doc,approve=True)
change('close')
assert p['state']=='Complete'
request('login',dict(name='Reader',role='Leadership'))
change('reopen',403)
assert request(base+'history/1')['state']=='Draft'
server.shutdown()
print('PASS: baseline, stale writes, capacity, simulated Planisware import and failure, deduplication, version approvals, closure, role protection, history')
