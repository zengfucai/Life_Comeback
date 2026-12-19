import json,urllib.request
BASE="http://127.0.0.1:8080"
def req(m,p,b=None,t=None):
    r=urllib.request.Request(BASE+p,data=json.dumps(b).encode() if b is not None else None,method=m,headers={"Content-Type":"application/json",**({"Authorization":"Bearer "+t} if t else {})})
    with urllib.request.urlopen(r) as x: return json.loads(x.read().decode())["data"]
tok=req("POST","/api/auth/login",{"username":"devplayer01","password":"secret123"})["token"]
gs=req("GET","/api/groups",t=tok); print(json.dumps(gs,ensure_ascii=False)[:800])
