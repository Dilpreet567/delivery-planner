"""Isolated authenticated mail smoke test. Requires a disposable Postgres DB in DB_URL."""
import datetime, json, os, socketserver, subprocess, threading, time, urllib.request as http, urllib.error
from http.cookiejar import CookieJar
from pathlib import Path
assert os.environ['DB_URL'].startswith('jdbc:postgresql://localhost:')
messages=[]
class Sink(socketserver.StreamRequestHandler):
    def handle(self):
        self.wfile.write(b'220 localhost ready\r\n')
        body=False
        for line in self.rfile:
            if body:
                if line==b'.\r\n':
                    messages.append(buf)
                    body=False
                else:
                    buf+=line
                    continue
            if line.startswith(b'QUIT'):
                self.wfile.write(b'221 bye\r\n')
                break
            if line.startswith(b'DATA'):
                body=True
                buf=b''
                self.wfile.write(b'354 send message\r\n')
                continue
            self.wfile.write(b'250 ok\r\n')
server=socketserver.ThreadingTCPServer(('127.0.0.1',0),Sink)
threading.Thread(target=server.serve_forever,daemon=True).start()
env=dict(os.environ,PORT='3103',SMTP_HOST='127.0.0.1',SMTP_PORT=str(server.server_address[1]),SMTP_AUTH='false',SMTP_TLS='false',SMTP_FROM='dev@example.invalid',DEMO='false',PLANISWARE_URL='',PLANNER_ACCOUNTS=json.dumps({'QA':{'role':'PMO','password':'test-only'}}))
proc=subprocess.Popen(['java','-jar',str(next(Path('target').glob('*.jar')))],env=env,stdout=subprocess.DEVNULL)
client=http.build_opener(http.HTTPCookieProcessor(CookieJar()))
def request(path,data=None):
    req=http.Request('http://localhost:3103/api/'+path,None if data is None else json.dumps(data).encode(),{'Content-Type':'application/json'})
    return json.loads(client.open(req).read() or 'null')
try:
    for attempt in range(50):
        try:
            request('projects')
            raise AssertionError('Anonymous access')
        except urllib.error.HTTPError as err:
            assert err.code==401
            break
        except urllib.error.URLError:
            time.sleep(.25)
    request('login',{'name':'QA','password':'test-only'})
    day=datetime.date.today().isoformat()
    p=request('projects',dict(pm='QA',name='Email test',start=day,target=day,email='pm@example.invalid',zone='UTC'))
    key='projects/'+p['id']
    request(key+'/document',dict(revision=1,title='Late report',owner='QA',reviewer='QA',required=True,due='2020-01-01'))
    for attempt in range(30):
        if request(key+'/log')['mail'][0]['state']=='Sent':break
        time.sleep(1)
    assert messages and any(b'Late report' in m for m in messages)
    print('PASS: anonymous access denied, sign-in, SMTP acceptance by local receiver')
finally:
    proc.terminate()
    proc.wait()
    server.shutdown()
