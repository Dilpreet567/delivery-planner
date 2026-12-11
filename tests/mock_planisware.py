"""Run only against a disposable demo database on 3101 with PLANISWARE_URL unset."""
import json
import urllib.error
import urllib.request
from datetime import date

def call(path, body=None, status=200):
    req = urllib.request.Request('http://localhost:3101/api/' + path,
                                 data=json.dumps(body).encode() if body is not None else None,
                                 headers={'Content-Type': 'application/json'})
    try:
        r = urllib.request.urlopen(req)
    except urllib.error.HTTPError as err:
        r = err
    assert r.status == status, (path, r.status)
    return json.load(r) if status == 200 else None

assert call('session')['mock']
root = 'mock/planisware/projects'
assert call(root)['projects'][0]['id'] == 'ONBOARDING'
call(root + '/unknown/work', status=404)
base = root + '/ONBOARDING/'
assert len(call(base + 'work')['work']) == 24
data = call(base + 'allocations?start=2027-01-04')['allocations']
assert len(data) == 24*60
assert all(date.fromisoformat(item['date']).weekday() < 5 for item in data)
call(base + 'allocations?scenario=invalid', status=400)
call(base + 'allocations?scenario=outage', status=503)
p = next(item for item in call('projects') if item['name']=='Customer onboarding')
baseline=p['baseline']
def sync(mode):
    global p
    p=call('projects/'+p['id']+'/sync',dict(revision=p['revision'],scenario=mode))
    assert p['baseline']==baseline
    print(mode,p['forecast'],p.get('unmapped'),p.get('syncError',''))
    return p['forecast']
standard=sync('standard')
assert p['unmapped']==0 and standard
reduced=sync('reduced')
recovery=sync('recovery')
assert reduced > standard > recovery
valid=p['synced']
for failure in ('outage','duplicate'):
    assert sync(failure)==recovery and p['synced']==valid and p['syncError']
assert not sync('missing') and p['unmapped']==1
assert sync('standard')==standard and 'syncError' not in p
p=call('projects/'+p['id']+'/manual',dict(revision=p['revision']))
assert 'mockScenario' not in p and all('slots' not in t for v in p['services'] for t in v['tasks'])
print('Mock scenarios and manual reset passed.')
