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
c=call("POST","/api/companies",{"name":"测试餐饮","industry":"RESTAURANT","price":50,"dailySalary":200,"maxEmployees":3,"initialCapital":1000,"companyType":"JOINT_STOCK","ceoDailySalary":300,"dividendRate":0.3,"totalShares":1000})
print("create", c["id"] if c else None, c.get("companyTypeLabel") if c else None, c.get("myShareRatio") if c else None)
cid=c["id"]
c2=call("POST",f"/api/companies/{cid}/inject",{"amount":4000}); print("inject", c2["balance"] if c2 else None)
r=call("POST",f"/api/stocks/{cid}/issue",{"shares":200}); print("issue", r["totalShares"] if r else None, "myRatio", r["myShareRatio"] if r else None)
r=call("POST",f"/api/stocks/{cid}/list"); print("list", r["listed"] if r else None)
hs=call("GET",f"/api/stocks/{cid}/holders"); print("holders",[(h.get("name"),h.get("shares")) for h in hs] if hs else hs)
r=call("POST",f"/api/stocks/{cid}/buy",{"shares":10}); print("buy ok" if r else "buy fail")
hs=call("GET",f"/api/stocks/{cid}/holders"); print("holders2",[(h.get("name"),h.get("shares")) for h in hs] if hs else hs)
r=call("POST",f"/api/stocks/{cid}/sell",{"shares":5}); print("sell ok" if r else "sell fail")
g=call("POST","/api/groups",{"name":"曾氏集团","companyIds":[11,cid]}); print("group", g["id"] if g else None, g.get("name") if g else None, [m.get("name") for m in g.get("companies",[])] if g else None)
if g:
    gid=g["id"]
    g2=call("POST",f"/api/groups/{gid}/transfer",{"fromCompanyId":cid,"toCompanyId":11,"amount":100}); print("transfer", g2["cashPool"] if g2 and "cashPool" in g2 else "ok" if g2 else "fail")
m=call("POST","/api/groups/merge",{"acquirerId":11,"targetId":cid}); print("merge", m["name"] if m else None, m.get("balance") if m else None)
print("groups after merge", [ (x.get("name"), x.get("companyCount")) for x in (call("GET","/api/groups") or [])])
