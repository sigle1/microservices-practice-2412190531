#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
python - <<'PY'
import json, os, pathlib, subprocess, time, urllib.request, urllib.parse, urllib.error, uuid, sys
v={}
for line in pathlib.Path('.env').read_text(encoding='utf8').splitlines():
 if '=' in line and not line.lstrip().startswith('#'):
  k,value=line.strip().split('=',1); v[k]=value.strip('"\'')
v.update({k:os.environ[k] for k in ['DEMO_USER_PASSWORD','NACOS_PASSWORD'] if k in os.environ})
base='http://127.0.0.1:'+v.get('GATEWAY_PORT','8080'); nacos='http://127.0.0.1:'+v.get('NACOS_HTTP_PORT','8848')
def docker(*args):
 p=subprocess.run(['docker',*args],capture_output=True,text=True)
 if p.returncode: raise RuntimeError('docker command failed: '+p.stderr[-500:])
 return p.stdout.strip()
def request(url,method='GET',data=None,headers=None):
 h=dict(headers or {}); body=None
 if data is not None:body=json.dumps(data).encode();h['Content-Type']='application/json'
 with urllib.request.urlopen(urllib.request.Request(url,data=body,headers=h,method=method),timeout=5) as r:return json.load(r)
def eventually(label,fn,timeout=150):
 last=None;start=time.monotonic()
 while time.monotonic()-start<timeout:
  try:
   value=fn()
   if value:return value
  except Exception as e:last=e
  time.sleep(2)
 raise RuntimeError(label+' timed out: '+str(last))
def instances():
 d=urllib.parse.urlencode({'username':v.get('NACOS_USERNAME','nacos'),'password':v['NACOS_PASSWORD']}).encode();nt=json.load(urllib.request.urlopen(urllib.request.Request(nacos+'/nacos/v3/auth/user/login',data=d),timeout=5))['accessToken']
 p=urllib.parse.urlencode({'accessToken':nt,'serviceName':'pet-service','groupName':v.get('NACOS_GROUP','PERSONAL_GROUP'),'namespaceId':v.get('NACOS_NAMESPACE','') or 'public','pageNo':1,'pageSize':20})
 result=request(nacos+'/nacos/v3/admin/ns/instance/list?'+p)['data']; return [x for x in result if x.get('healthy') and x.get('enabled')]
def wait_count(n):
 result=eventually('Nacos instances '+str(n),lambda: (lambda a:a if len(a)==n else None)(instances()));print('PASS: healthy Nacos instances',[(x['ip'],x['port']) for x in result],flush=True)
def get(path):
 if path.startswith('/api/pets/'):
  docker('compose','exec','-T','redis','redis-cli','DEL','petcare:pet:'+path.rsplit('/',1)[-1])
 return request(base+path,headers={'Authorization':'Bearer '+token})
def post(path,data):return request(base+path,'POST',data,{'Authorization':'Bearer '+token})
def check(actual,expected):
 for k in ('id','ownerId','name','species'): assert actual[k]==expected[k],(k,actual,expected)
 return actual
try:
 docker('compose','stop','pet-service-b');docker('compose','up','-d','--no-build','gateway-service');docker('compose','stop','pet-service-b')
 wait_count(1)
 token=eventually('login',lambda:request(base+'/api/auth/login','POST',{'username':'student','password':v['DEMO_USER_PASSWORD']})['access_token'])
 original=docker('compose','ps','-q','pet-service');print('ORIGINAL CONTAINER',original,flush=True)
 tag='scale-'+uuid.uuid4().hex[:8]; first=post('/api/pets',{'ownerId':1,'name':tag+'-before','species':'cat'});print('BASELINE',json.dumps(first,ensure_ascii=False),flush=True)
 docker('compose','up','-d','--no-build','pet-service-b');wait_count(2)
 seen={};deadline=time.monotonic()+150
 while len(seen)<2 and time.monotonic()<deadline:
  try:
   r=check(get('/api/pets/'+str(first['id'])),first);seen[r['instanceId']]=r
  except Exception:pass
  time.sleep(.5)
 if set(seen)!={'pet-a','pet-b'}:raise RuntimeError('both instances not observed: '+str(list(seen)))
 print('PASS: both instances read baseline',json.dumps(list(seen.values()),ensure_ascii=False),flush=True)
 docker('compose','stop','pet-service');wait_count(1)
 a=eventually('read after stop',lambda:check(get('/api/pets/'+str(first['id'])),first));assert a['instanceId']=='pet-b';print('STOP OLD READ',json.dumps(a,ensure_ascii=False),flush=True)
 second=eventually('write after stop',lambda:post('/api/pets',{'ownerId':1,'name':tag+'-after','species':'cat'}));assert second['instanceId']=='pet-b';eventually('read new record after stop',lambda:check(get('/api/pets/'+str(second['id'])),second));print('STOP OLD WRITE AND READ',json.dumps(second,ensure_ascii=False),flush=True)
 docker('compose','start','pet-service');wait_count(2);docker('compose','stop','pet-service-b');wait_count(1)
 for record in [first,second]:
  got=eventually('read after scale in',lambda:check(get('/api/pets/'+str(record['id'])),record));assert got['instanceId']=='pet-a';print('FINAL READ',json.dumps(got,ensure_ascii=False),flush=True)
 print('PASS: scaling experiment completed',flush=True)
except Exception as e:
 print('FAIL:',str(e),file=sys.stderr,flush=True)
 try:docker('compose','start','pet-service')
 except Exception:pass
 sys.exit(1)
PY
