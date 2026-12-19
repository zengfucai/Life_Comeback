import json,urllib.request,urllib.error
BASE="http://127.0.0.1:8080"
def req(m,p,b=None,t=None):
    r=urllib.request.Request(BASE+p,data=json.dumps(b).encode() if b is not None else None,method=m,headers={"Content-Type":"application/json",**({"Authorization":"Bearer "+t} if t else {})})
    try:
        with urllib.request.urlopen(r) as x: return json.loads(x.read().decode())
    except urllib.error.HTTPError as e:
        print("HTTP",e.code,e.read().decode()[:300]); return None
tok=req("POST","/api/auth/login",{"username":"devplayer01","password":"secret123"})["data"]["token"]
def call(m,p,b=None):
    res=req(m,p,b,tok); return res["data"] if res and res.get("code")==0 else None
cid=33
r=call("POST",f"/api/stocks/{cid}/issue",{"shares":200}); print("issue", r["totalShares"] if r else None, "myRatio", r["myShareRatio"] if r else None)
r=call("POST",f"/api/stocks/{cid}/list"); print("list", r["listed"] if r else None)
hs=call("GET",f"/api/stocks/{cid}/holders"); print("holders",[(h.get("name"),h.get("shares")) for h in hs] if hs else hs)
r=call("POST",f"/api/stocks/{cid}/buy",{"shares":10}); print("buy ok" if r else "buy fail")
hs=call("GET",f"/api/stocks/{cid}/holders"); print("holders2",[(h.get("name"),h.get("shares")) for h in hs] if hs else hs)
r=call("POST",f"/api/stocks/{cid}/sell",{"shares":5}); print("sell ok" if r else "sell fail")
gs=call("GET","/api/groups"); print("groups",[(g["id"],g["name"],[m["name"] for m in g.get("companies",[])]) for g in gs])
gid=gs[0]["id"]
g2=call("POST",f"/api/groups/{gid}/transfer",{"fromCompanyId":cid,"toCompanyId":11,"amount":100}); print("transfer ok" if g2 else "transfer fail")
m=call("POST","/api/groups/merge",{"acquirerId":11,"targetId":cid}); print("merge", m["name"] if m else None, m.get("balance") if m else None, m.get("employeeCount") if m else None)
print("groups after merge", [ (x.get("name"), len(x.get("companies",[]))) for x in (call("GET","/api/groups") or [])])
