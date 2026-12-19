# Life_Comeback

多人在线、开放式、纯文字社会经济模拟经营游戏。世界由真实玩家与自主决策的 NPC 共同构成，服务器统一管理时间、经济结算与世界状态，**货币总量永久守恒**，所有资金流动可追溯。

- 后端：Java 17 + Spring Boot 3.5（Spring Web / WebSocket / Security / Data JPA / Quartz）+ MySQL 8 + Redis，**模块化单体**，Docker Compose 部署
- 安卓端：Kotlin + Jetpack Compose + Retrofit + OkHttp WebSocket
- 现实 1 分钟 = 游戏 1 天（可配置）；玩家离线后角色、企业照常运转、结算
- 当前版本：**v2.0**（经济系统第一批 + 第二批改造已完成，含股份制、股票市场、集团、股东会、吸收合并）

> 详细开发进度、架构说明、已知不足与后续路线请看：[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)

---

## 一、项目结构

```text
Life_Comeback/
├── docker-compose.yml             # MySQL 8 + Redis + 后端 一键部署
├── docs/DEVELOPMENT.md            # 开发进度 / 架构 / 后续开发指南 / 踩坑记录
├── backend/                       # Spring Boot 模块化单体
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/java/com/lifecomeback/
│       ├── config/                # GameProperties、Security、WebSocket、Quartz、Token、DataInitializer
│       ├── common/                # 统一响应、异常、Money
│       ├── domain/                # 实体 + 枚举（Account/Company/ShareHolding/CompanyGroup/Proposal/...）
│       ├── dto/Dtos.java          # 对外视图 DTO
│       ├── economy/               # LedgerService（唯一资金入口）+ WealthMetrics
│       ├── service/               # Settlement/Company/Stock/Group/Governance/Employment/Property/Casino/NPC/World...
│       ├── controller/            # REST API
│       ├── scheduler/             # Quartz GameTickJob
│       └── ws/                    # 原生 WebSocket 推送
│   └── src/test/java/
│       ├── EconomyIntegrationTest.java   # v1 核心规则 7 项
│       └── V2EconomyTest.java            # v2 新机制 5 项
├── android/                       # Kotlin + Jetpack Compose 客户端
│   └── app/src/main/java/com/lifecomeback/app/
│       ├── data/                  # Models / ApiService(Retrofit) / GameRepository(WebSocket)
│       ├── ui/                    # GameViewModel + Auth/Me/Business/Property/Casino/World/Common/Theme
│       └── MainActivity.kt
└── scripts/                       # E2E / 冒烟 / 真机 UI dump 脚本
```

---

## 二、快速启动

### 方式 A：Docker Compose（生产/联调推荐）

```bash
docker compose up -d --build
# 后端: http://localhost:8080
# MySQL: localhost:3306  life / life123456  (库 life_comeback 自动建库建表)
# Redis: localhost:6379
```

环境变量可覆盖：`GAME_TICK_SECONDS`（默认 60 秒/游戏日）、`GAME_TOKEN_SECRET`、`QUARTZ_ENABLED` 等，见 `backend/src/main/resources/application.yml`。

### 方式 B：本地开发（H2 文件库 + Quartz 自动 tick，无需 MySQL/Redis）

```powershell
cd backend
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
mvn -q -DskipTests package
java "-Dfile.encoding=UTF-8" -jar target\life-comeback-backend.jar --spring.profiles.active=dev
```

dev 配置：H2（MySQL 兼容模式，文件 `backend/data/life_comeback_dev.mv.db`）、每 60 秒自动推进 1 个游戏日、开放 `POST /api/world/tick` 手动推进；Redis 不可用时 Token 自动降级到内存。默认测试账号 `devplayer01 / secret123`。

### 安卓端

```powershell
cd android
.\gradlew.bat assembleDebug --console=plain
# 产物: android/app/build/outputs/apk/debug/app-debug.apk
```

- 默认服务器地址 `http://10.0.2.2:8080/`（模拟器访问宿主机）；真机可在登录页改成电脑局域网 IP，或 `adb reverse tcp:8080 tcp:8080` 后填 `http://127.0.0.1:8080/`
- 登录后底部 5 个页签：我的 / 商业 / 房产 / 赌场 / 世界；商业页内 6 个子页签：全部企业 / 我的企业 / 创建企业 / 股市 / 集团 / 股东会
- WebSocket 实时推送每个游戏日的结算摘要与最新世界快照

> 注意：`android/gradle/wrapper/gradle-wrapper.properties` 当前指向本机缓存 `file:///D:/AndroidTool/AndroidGradle/gradle-8.10-bin.zip`；换机器时把 `distributionUrl` 改为官方地址或本机 Gradle 路径。

---

## 三、核心设计

### 1. 货币守恒（整个游戏最重要的原则）

- 所有经济主体（玩家、NPC、政府、企业）资金全部存放在统一 `Account` 表，企业通过 `Company.accountId` 关联 `AccountType.COMPANY` 账户。
- 全游戏唯一余额变动入口 `LedgerService.transfer / tryTransfer`：同一事务内完成双方余额更新、禁止负数、按账户 ID 升序加行锁防死锁，并生成不可变 `LedgerEntry`。
- 每个游戏日结算结束都会执行 `verifyMoneyConserved()`，不一致会抛异常回滚；`GET /api/world` 返回 `moneyConserved`。

### 2. 时间与结算

`GameTickJob`（`@DisallowConcurrentExecution`，首次触发延迟一个 tick 周期以避开启动迁移）按 `game.tick-seconds` 执行 `SettlementService.tick()`：

1. 重置企业日接待容量、日营收/日成本/日客流
2. 企业发工资（自动工作员工；手动员工需打卡）；不足 → 破产清算
3. 五维生活消费（玩家 + NPC；v2 起按需求弹性计算实际有效价格，支持偏好商家与自动替代；企业家要求自有房/自有车/精神文明在赌场）
4. 企业经营费 → 政府；不足 → 破产
5. **CEO 薪酬（v2）**：仅当日利润 > 0 且企业余额 ≥ 日薪 × 7 时发放 `min(CEO 日薪, 当日利润 × 30%)`
6. NPC 自主决策（招聘/跳槽/买房买车/赌场/调价）
7. 每日更新股价（PB/PE 估值 + 均值回归 + 噪声）
8. 月末（30 天）：股东会清理、股东会分红/所得税/留存税/个税/房产税、基尼与动态税率、财富+收入双重排名救助、月统计清零、需求重算与医药费
9. 货币守恒校验 → 世界摘要 → WebSocket 广播 `TICK`

### 3. v2 经济系统要点

- **企业主体类型**：有限公司 LIMITED / 无限公司 UNLIMITED / 股份公司 JOINT_STOCK；只有股份公司可挂牌，挂牌要求总股本 ≥ 1000 且支付挂牌费 3000。
- **股份制**：`Company` 记录总股本/股价/是否挂牌/分红率/CEO 日薪/未分配利润；`ShareHolding` 记录每个账户持股；初始创始人 100% 持股；买卖仅限挂牌公司，增发由控股股东发起并按 9 折卖给 NPC 投资者。
- **控制权**：持股 ≥ 50% 为 `controlling`，更新企业/招聘/解雇/注资/增发/挂牌/合并均需控股；第一大股东变更会同步 owner，但不足 50% 不算控股。
- **集团**：至少控股 2 家企业可成立集团（`CompanyGroup`），支持成员增减、解散、集团资金池零成本划转、合并报表。
- **股东会**：任一股东可发起提案（调整分红率/增发/吸收合并/变更企业类型/挂牌等），NPC 按自身利益自动投票；赞成 ≥ 总股本 50% 且赞成 > 反对即通过并自动执行。
- **吸收合并**：合并方以公司账户现金按“市价与每股净资产孰高”买断目标公司外部股东，承接余额、员工、房产；目标公司置为 MERGED 并注销。
- **税制**：企业所得税（随基尼 10%~30% 动态，无限公司优惠）、个税（起征点 3000，5%/10%/20% 三档）、留存利润税（>30000 部分 5%）、房产持有税（年 1%）。
- **分红**：月末税后利润按 `dividendRate` 现金分红给全体股东，流水类型 `DIVIDEND` 计入股东月收入。

### 4. 赌场

- 每日首次进入收入场费 → 赌场账户；老板可设筹码面额；筹码 × 数量 × 杠杆（1–5 倍）押大（11–18）/押小（3–10），3 颗骰子，豹子通杀。
- 赌场赔不起时按估值强制变卖给最富有的合格买家，或破产清算；不足部分形成坏账，不创造货币。

### 5. 可配置参数

全部位于 `application.yml` 的 `game.*`（`GameProperties` 绑定），v2 新增 `game.tax.*`、`game.market.*`、`game.stock.*` 以及 `game.company.ceo-*` / `dividend-rate` / `total-shares` 等，详见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)。

---

## 四、API 一览

统一响应 `{code, message, data}`，认证头 `Authorization: Bearer <token>`。

### 基础

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/register` / `login` | 注册 / 登录 |
| GET | `/api/me` | 我的总览（余额、需求、工作、企业、住房、流水、持股、财富） |
| PUT | `/api/me/consumption` | 设置消费偏好 `{needType, companyId}` |
| GET | `/api/companies` / `{id}` | 企业列表 / 详情 |
| POST | `/api/companies` | 创建企业（支持类型/CEO 日薪/分红率/总股本） |
| PUT | `/api/companies/{id}` | 调整策略（须控股） |
| POST | `/api/companies/{id}/hire` / `inject` / `acquire` | 招聘 / 注资 / 收购 |
| POST | `/api/employment/apply` / `quit` / `work`、PUT `auto-work`、POST `{id}/fire` | 就业 |
| GET/POST | `/api/properties/**`、`/api/assets/car/buy` | 房产与汽车 |
| POST | `/api/casino/{casinoId}/bet` | 赌场下注 |
| GET | `/api/world`、`/api/world/leaderboard`、`/api/world/ledger` | 世界状态 / 排行榜 / 流水 |
| POST | `/api/world/tick` | dev 专用手动推进 |
| WS | `/ws/game?token=` | TICK 实时推送 |

### v2 新增

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/stocks` | 股票市场列表 |
| GET | `/api/stocks/{id}/holders` | 股东列表 |
| POST | `/api/stocks/{id}/buy` / `sell` | 买入 / 卖出 `{shares}`（须挂牌） |
| POST | `/api/stocks/{id}/issue` | 增发（须控股） |
| POST | `/api/stocks/{id}/list` / `delist` / `convert` | 挂牌 / 退市 / 变更企业类型 |
| GET / POST | `/api/groups` | 我的集团 / 成立集团 |
| POST | `/api/groups/{id}/add` / `remove` / `transfer` / `dissolve` | 成员管理 / 资金池划转 / 解散 |
| POST | `/api/groups/merge` | 吸收合并 `{acquirerId, targetId}` |
| GET / POST | `/api/governance/proposals` | 提案列表 / 发起提案 |
| POST | `/api/governance/proposals/{id}/vote` | 股东投票 |

完整参数与语义见 [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) 第六节。

---

## 五、测试与脚本

```powershell
cd backend
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
mvn test
```

- `EconomyIntegrationTest`（7）+ `V2EconomyTest`（5）= 12 项全部通过（H2 内存库，Quartz 关闭）。
- dev 后端启动后可运行 `scripts/v2_smoke.py`（只读冒烟）、`scripts/v2_flow2.py`（股份/集团/合并全链路，注意含真实写入）。
- `scripts/e2e_api_test.py` 仍为 v1 用例，尚未按 v2 更新。
- 真机 UI 定位辅助：`python scripts/ui_dump.py`（仅输出文字 + 坐标；测试过程不向用户发截图）。

---

## 六、当前不足与后续方向

本轮已实现经济系统 v2 第一批 + 第二批，但用户也明确表示“还是有很多不足，先到这儿”。当前主要不足：

- 经济循环与市场设定仍偏简化，需要更真实的需求分层、供需、库存/产能与数值调平；
- 股票市场较薄（NPC 对手盘 + 公式定价，无玩家间撮合/成交量约束）；
- 集团成员少于 2 家时不会自动解散；股东会/NPC 投票规则较简单；
- 缺少银行信贷、债券、破产重组等金融中介；
- 旧库枚举列迁移目前为启动时自动 ALTER 为 VARCHAR 的兼容方案；旧 E2E 脚本待更新；
- 第三批（设施、产业链、新行业）暂缓。

详细的问题清单、优先级路线、踩坑记录和交接清单都在 **[docs/DEVELOPMENT.md](docs/DEVELOPMENT.md)**，继续开发前请先读它。