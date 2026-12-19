import json, urllib.request
BASE="http://127.0.0.1:8080"
def req(method,path,body=None,token=None):
    data=json.dumps(body).encode() if body is not None else None
    r=urllib.request.Request(BASE+path,data=data,method=method,headers={"Content-Type":"application/json",**({"Authorization":"Bearer "+token} if token else {})})
    try:
        with urllib.request.urlopen(r) as resp: return resp.status, json.loads(resp.read().decode())
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode()
st,res=req("POST","/api/auth/login",{"username":"devplayer01","password":"secret123"})
print("login",st, list(res.keys()) if isinstance(res,dict) else res)
tok=res.get("token") or res.get("data",{}).get("token")
print("token?", bool(tok))
for p in ["/api/world","/api/me","/api/companies","/api/stocks","/api/groups","/api/governance/proposals"]:
    st,d=req("GET",p,token=tok)
    if isinstance(d,str): print(p,st,d[:200]); continue
    data=d.get("data",d) if isinstance(d,dict) else d
    if p=="/api/world":
        print(p,st,"day=",data.get("gameDay"),"money=",data.get("totalMoney"),"gini=",data.get("gini"))
    elif p=="/api/me":
        print(p,st,"cash=",data.get("cash"),"wealth=",data.get("wealth"),"holdings=",len(data.get("holdings",[])),"mine=",len([c for c in data.get("companies",[])]) if isinstance(data.get("companies"),list) else None)
    elif p=="/api/companies":
        print(p,st,"n=",len(data),"first=",{k:data[0].get(k) for k in ["id","name","ownerAccountId","sharePrice","totalShares","myShares","myShareRatio","controlling","companyType","marketCap"]} if data else None)
    elif p=="/api/stocks":
        print(p,st,"n=",len(data),"first=",{k:data[0].get(k) for k in ["id","name","sharePrice","listed","totalShares","myShareRatio","controlling"]} if data else None)
    elif p=="/api/groups":
        print(p,st,"n=",len(data),data[:2])
    else:
        print(p,st,"n=",len(data))
