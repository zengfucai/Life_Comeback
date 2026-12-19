"""Life_Comeback 后端接口端到端冒烟测试（真实 HTTP 调用，非 Mock）。
用法：先以 dev profile 启动后端，再执行 python scripts/e2e_api_test.py [base_url]
"""
import json
import random
import sys
import urllib.error
import urllib.request

BASE = sys.argv[1] if len(sys.argv) > 1 else "http://localhost:8080"
PASS, FAIL = [], []


def call(method, path, body=None, token=None):
    data = json.dumps(body if body is not None else {}).encode("utf-8") if method in ("POST", "PUT") else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    req.add_header("Content-Type", "application/json; charset=utf-8")
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return r.status, json.loads(r.read().decode("utf-8"))
    except urllib.error.HTTPError as e:
        raw = e.read().decode("utf-8", "ignore")
        try:
            return e.code, json.loads(raw)
        except Exception:
            return e.code, {"raw": raw}


def check(name, cond, detail=""):
    (PASS if cond else FAIL).append(name)
    print(("PASS " if cond else "FAIL ") + name + (" | " + str(detail) if detail else ""))


def ok(method, path, body=None, token=None):
    status, resp = call(method, path, body, token)
    if status != 200 or resp.get("code") != 0:
        raise AssertionError(f"{method} {path} -> HTTP {status} {resp}")
    return resp.get("data")


def main():
    suffix = str(random.randint(10000, 99999))
    a = ok("POST", "/api/auth/register", {"username": "e2e_a_" + suffix, "password": "secret123", "displayName": "测试玩家A"})
    tokenA, idA = a["token"], a["me"]["id"]
    b = ok("POST", "/api/auth/register", {"username": "e2e_b_" + suffix, "password": "secret123", "displayName": "测试玩家B"})
    tokenB, idB = b["token"], b["me"]["id"]
    check("注册两名玩家并发放初始资金", a["me"]["balance"] == 5000 and b["me"]["balance"] == 5000, f"A={idA} B={idB}")

    st, resp = call("GET", "/api/world")
    check("未登录访问受保护接口返回 401", st == 401, f"HTTP {st}")

    w = ok("GET", "/api/world", token=tokenA)
    check("世界状态与货币守恒", w["moneyConserved"] is True and abs(float(w["totalMoney"]) - float(w["initialTotalMoney"])) < 1e-6,
          f"day={w['gameDay']} total={w['totalMoney']} companies={w['activeCompanyCount']} npc={w['npcCount']}")

    companies = ok("GET", "/api/companies", token=tokenA)
    by_ind = {}
    for c in companies:
        by_ind.setdefault(c["industry"], c)
    restaurant, casino, dealer = by_ind["RESTAURANT"], by_ind["CASINO"], by_ind["CAR_DEALER"]
    check("七行业企业齐全", len(by_ind) == 7 and len(companies) == 14, f"industries={sorted(by_ind)}")

    emp = ok("POST", "/api/employment/apply", {"companyId": restaurant["id"]}, tokenA)
    check("应聘入职", emp["employment"]["companyName"] == restaurant["name"] and emp["employment"]["autoWork"] is True,
          f"{emp['employment']['companyName']} 日薪={emp['employment']['dailySalary']}")

    st, resp = call("POST", "/api/employment/apply", {"companyId": restaurant["id"]}, tokenA)
    check("重复应聘被拒(400)", st == 400 and resp["code"] == 400, resp.get("message"))

    me = ok("PUT", "/api/me/consumption", {"needType": "FOOD", "companyId": restaurant["id"]}, tokenA)
    food = [n for n in me["needs"] if n["type"] == "FOOD"][0]
    check("设置消费偏好", food["preferredCompanyId"] == restaurant["id"], food["preferredCompanyName"])

    t1 = ok("POST", "/api/world/tick", {}, tokenA)
    check("推进游戏日（tick）", t1["gameDay"] == w["gameDay"] + 1 and t1["monthlySettled"] is False, t1["summary"])

    me = ok("GET", "/api/me", token=tokenA)
    sat = {n["type"]: n["satisfiedThisMonth"] for n in me["needs"]}
    check("五维需求全部被满足", len(me["needs"]) == 5 and all(sat.values()), sat)
    types = [l["type"] for l in me["recentLedger"]]
    check("工资入账 + 消费出账均有序", "WAGE" in types and "CONSUME" in types and "INITIAL_ENDOWMENT" in types, types[:6])
    food_ledger = [l for l in me["recentLedger"] if l["type"] == "CONSUME" and l["memo"].startswith("食消费")]
    check("消费偏好生效：食品消费在偏好餐厅", bool(food_ledger) and food_ledger[0]["toName"] == restaurant["name"],
          food_ledger[0]["toName"] if food_ledger else None)

    created = ok("POST", "/api/companies", {"name": "A的星辉餐厅" + suffix, "industry": "RESTAURANT", "price": 50,
                                            "dailySalary": 130, "maxEmployees": 4, "initialCapital": 1500}, tokenA)
    cid = created["id"]
    check("玩家创建企业(扣注册费+注资)", created["ownerType"] == "PLAYER" and float(created["balance"]) == 1500.0,
          f"id={cid} balance={created['balance']}")
    hired = ok("POST", f"/api/companies/{cid}/hire", {"count": 2}, tokenA)
    check("企业招聘 NPC", hired == 2, f"hired={hired}")
    injected = ok("POST", f"/api/companies/{cid}/inject", {"amount": 500}, tokenA)
    check("向企业注资", float(injected["balance"]) == 2000.0, injected["balance"])
    updated = ok("PUT", f"/api/companies/{cid}", {"price": 48, "dailySalary": 140, "maxEmployees": 5}, tokenA)
    check("调整经营策略", float(updated["price"]) == 48.0 and float(updated["dailySalary"]) == 140.0
          and updated["employeeCount"] == 2 and updated["maxEmployees"] == 5, f"emp={updated['employeeCount']}/{updated['maxEmployees']}")

    meA_before = ok("GET", "/api/me", token=tokenA)
    low_st, low = call("POST", f"/api/companies/{cid}/acquire", {"price": 500}, tokenB)
    check("低于最低收购价被拒绝", low.get("code", 0) != 0, low.get("message"))
    acq = ok("POST", f"/api/companies/{cid}/acquire", {"price": 2000}, tokenB)
    meA_after = ok("GET", "/api/me", token=tokenA)
    meB_after = ok("GET", "/api/me", token=tokenB)
    check("玩家B收购企业，款项付给A", acq["ownerAccountId"] == idB and acq["playerOwned"] is True
          and float(meB_after["balance"]) == float(ok("GET", "/api/me", token=tokenB)["balance"])
          and round(float(meA_after["balance"]) - float(meA_before["balance"]), 2) == 2000.0,
          f"A {meA_before['balance']} -> {meA_after['balance']}, B={meB_after['balance']}")
    check("A 出售后失去企业家身份", meA_after["entrepreneur"] is False and meB_after["entrepreneur"] is True)

    props = ok("GET", "/api/properties?status=FOR_RENT", token=tokenA)
    rent_prop = props[0]
    rented = ok("POST", f"/api/properties/{rent_prop['id']}/rent", {}, tokenA)
    check("租房成功", rented["housing"]["status"] == "RENTED" and rented["housing"]["id"] == rent_prop["id"],
          f"{rented['housing']['name']} 日租={rented['housing']['dailyRent']}")

    sale_props = sorted(ok("GET", "/api/properties?status=FOR_SALE", token=tokenA), key=lambda p: float(p["price"]))
    st_buy, resp_buy = call("POST", f"/api/properties/{sale_props[0]['id']}/buy", {}, tokenB)
    check("余额不足购房被拒(400 且提示余额不足)", st_buy == 400 and "余额不足" in resp_buy.get("message", ""),
          f"最低房价={sale_props[0]['price']} B余额={ok('GET', '/api/me', token=tokenB)['balance']} -> {resp_buy.get('message')}")

    st_car, resp_car = call("POST", "/api/assets/car/buy", {}, tokenA)
    check("余额不足购车被拒(400 且提示余额不足)", st_car == 400 and "余额不足" in resp_car.get("message", ""),
          resp_car.get("message"))

    bet = ok("POST", f"/api/casino/{casino['id']}/bet", {"chips": 1, "leverage": 2, "prediction": "BIG"}, tokenA)
    check("赌场下注(3骰押大小+杠杆)", bet["outcome"] in ("WIN", "LOSE", "HOUSE_TRIPLE")
          and bet["diceTotal"] == bet["dice1"] + bet["dice2"] + bet["dice3"],
          f"{bet['outcome']} dice={bet['dice1']}+{bet['dice2']}+{bet['dice3']}={bet['diceTotal']} stake={bet['stake']} payout={bet['payout']}")

    lb = ok("GET", "/api/world/leaderboard?limit=5", token=tokenA)
    check("财富排行榜", len(lb) == 5 and lb[0]["rank"] == 1, " | ".join(f"#{x['rank']}{x['name']}:{x['balance']}" for x in lb[:3]))
    gl = ok("GET", "/api/world/ledger?limit=10", token=tokenA)
    check("全局账本流水", len(gl) == 10, f"latest={gl[0]['type']} {gl[0]['amount']} {gl[0]['fromName']}->{gl[0]['toName']}")

    # 推进到月末（第 30 天）
    day = t1["gameDay"]
    month_end = None
    while day < 30:
        t = ok("POST", "/api/world/tick", {}, tokenA)
        day = t["gameDay"]
        if t["monthlySettled"]:
            month_end = t
            break
    check("月末结算触发（第30天）", month_end is not None and month_end["dayOfMonth"] == 30, month_end["summary"] if month_end else None)
    w2 = ok("GET", "/api/world", token=tokenA)
    check("30 天后货币仍严格守恒", w2["moneyConserved"] is True and abs(float(w2["totalMoney"]) - float(w2["initialTotalMoney"])) < 1e-6,
          f"total={w2['totalMoney']} gini={w2['gini']} taxRate={w2['taxRate']} gov={w2['governmentBalance']}")
    check("动态税率位于 [base, max] 区间", 0.05 <= float(w2["taxRate"]) <= 0.35, w2["taxRate"])
    meA_final = ok("GET", "/api/me", token=tokenA)
    meB_final = ok("GET", "/api/me", token=tokenB)
    check("月末清算：A(打工人)五项需求全满足保持满血", meA_final["health"] == 100, f"A health={meA_final['health']} balance={meA_final['balance']}")
    check("月末清算：B(无自有住房的企业家)住房需求不满足，扣 20 血", meB_final["entrepreneur"] is True and meB_final["health"] == 80,
          f"B entrepreneur={meB_final['entrepreneur']} health={meB_final['health']} housing={meB_final.get('housing')}")
    mb_needs = {n["type"]: n["satisfiedThisMonth"] for n in meB_final["needs"]}
    print("      B needs:", mb_needs)

    print("\n==== SUMMARY: PASS=%d FAIL=%d ====" % (len(PASS), len(FAIL)))
    if FAIL:
        print("FAILED:", FAIL)
        sys.exit(1)


if __name__ == "__main__":
    main()