# Life_Comeback 开发进度与后续开发指南

> 最后更新：2026-12-19
> 当前阶段：**v2.0 经济系统改造第一批 + 第二批已完成并通过真机 / 接口验证；第三批（设施、产业链、新行业）暂缓。**

这份文档面向后续接手开发的人（包括未来的自己 / AI 助手），读完应当能回答三个问题：

1. 这个项目现在做到哪了？
2. 代码在哪里、怎么跑起来、怎么验证没改坏？
3. 接下来最值得做什么、有哪些坑绝对不能踩？

---

## 一、项目一句话简介

《Life_Comeback》是一个多人在线、开放式、纯文字社会经济模拟经营游戏：

- 玩家与自主决策的 NPC 共同构成世界；现实 60 秒 = 游戏 1 天（可配置）。
- 玩家离线后，角色消费、上班、企业经营、房租、税收照常自动结算。
- 服务器统一管理时间、经济结算和世界状态，**货币总量严格守恒，每笔资金流动可追溯**。
- 客户端为安卓原生 App（Kotlin + Jetpack Compose），登录后通过 REST + WebSocket 与服务端交互。

技术栈：

| 层 | 技术 |
|---|---|
| 后端 | Java 17、Spring Boot 3.5、Spring Web / WebSocket / Security / Data JPA / Quartz、H2（dev）/ MySQL 8（prod）、Redis（可选，dev 自动降级内存） |
| 安卓端 | Kotlin、Jetpack Compose、Retrofit、OkHttp WebSocket |
| 部署 | Docker Compose（MySQL + Redis + 后端） |
| 测试 | JUnit 5 + Spring Boot Test（H2 内存库），12 个后端测试；Python REST 冒烟脚本 |

---

## 二、仓库结构

```text
Life_Comeback/
├── README.md                      # 项目简介、快速启动、核心设计、API 一览
├── docs/
│   └── DEVELOPMENT.md             # 本文档：开发进度、架构、后续路线、踩坑记录
├── docker-compose.yml             # MySQL 8 + Redis + 后端 一键部署
├── backend/                       # Spring Boot 模块化单体
│   ├── pom.xml
│   ├── Dockerfile
│   └── src/main/java/com/lifecomeback/
│       ├── common/                # ApiResponse、BusinessException、Money
│       ├── config/                # GameProperties、Security、WebSocket、QuartzJobConfig、DataInitializer、Token
│       ├── controller/            # Auth/Me/Company/Stock/Group/Governance/Employment/Property/Casino/World
│       ├── domain/                # 实体 + 枚举
│       ├── dto/Dtos.java          # 所有对外视图 DTO
│       ├── economy/               # LedgerService（唯一资金入口）、WealthMetrics、Ledger
│       ├── repository/            # Spring Data JPA
│       ├── scheduler/             # GameTickJob（Quartz 定时推进游戏日）
│       ├── service/               # 业务服务（见下文模块职责）
│       └── ws/                    # 原生 WebSocket 推送
│   └── src/test/java/com/lifecomeback/
│       ├── EconomyIntegrationTest.java   # v1 核心经济规则 7 项
│       └── V2EconomyTest.java            # v2 新机制 5 项
├── android/                       # Kotlin + Jetpack Compose 客户端
│   └── app/src/main/java/com/lifecomeback/app/
│       ├── data/                  # Models.kt / ApiService.kt / GameRepository.kt
│       ├── ui/                    # GameViewModel、Auth/Me/Business/Property/Casino/World/Common/Theme
│       └── MainActivity.kt
└── scripts/                       # 端到端与冒烟脚本
    ├── e2e_api_test.py            # v1 全链路脚本（尚未按 v2 更新，见“已知问题”）
    ├── v2_smoke.py                # v2 只读接口冒烟
    ├── v2_flow.py / v2_flow2.py   # v2 股份制/集团/合并全链路验证
    ├── v2_me.py / v2_groups.py    # 调试小脚本
    ├── ws_test.py                 # WebSocket 验证
    └── ui_dump.py                 # 真机 UI 节点文本+坐标 dump 工具
```

被 `.gitignore` 排除的内容：`backend/target`、`backend/data`（H2 文件库）、`android/.gradle`、`android/build`、`android/app/build`、`local.properties`、`*.log`、`device_*.png`、`ui.xml`、`e2e_result.txt`、`ws_test_result.txt`、开发文档 docx 等本地产物。

---

## 三、当前进度总览

### 已完成（v1.0 基础版）

- 从零搭建后端单体 + 安卓客户端，可注册/登录、WebSocket 实时推送。
- 世界初始化：政府、96 个 NPC、七大行业每行业 2 家企业、房产、初始股权。
- 统一账户与账本：所有主体余额都在 `lc_account`，唯一资金入口 `LedgerService.transfer/tryTransfer`，每笔流水有 `LedgerEntry`。
- 每个游戏日结算：员工工资、五维生活需求消费、企业经营费、NPC 决策、破产清算、月末需求重算/医药费/基尼/税率/救助、货币守恒校验。
- 就业系统（应聘/辞职/自动工作/手动打卡/解雇）、房产（买卖/租赁/退租/汽车）、赌场（入场费/筹码/杠杆/押大押小/赔付/赌场强制变卖或破产）。
- 安卓端 5 个底部页签：我的 / 商业 / 房产 / 赌场 / 世界。
- v1 阶段已在真机修复登录、Token、自动 tick、世界刷新、1000 元收购漏洞、企业收购最低价等 10+ 问题。

### v2.0 经济系统改造（本轮已完成，按《集团缔造》借鉴思路）

用户确认按三批改造，本轮完成 **第一批 + 第二批**：

#### 第一批：企业利润、需求、税制

1. **CEO 薪酬与利润挂钩**
   - 取消旧版“老板固定按日薪×2 领经营所得”。
   - `Company.ceoDailySalary` 为可配置日薪；只有**当日利润 > 0 且企业账户余额 ≥ 日薪 × 警戒天数（默认 7 天）**时才发放：`min(CEO 日薪, 当日利润 × ceo-profit-share-ratio(0.30))`。
   - 员工工资只发给员工，企业利润留在企业账户。

2. **企业经营报表与利润回流**
   - 企业新增：`dailyRevenue`、`dailyExpense`、`dailyCustomers`、`monthlyExpense`、`monthlyProfit`、`lastMonthProfit`、`retainedEarnings`。
   - 所有与玩家/业务相关的收支统一走 `CompanyService.recordRevenue/recordExpense`（内部仍走 Ledger 记账）。
   - 月末：企业所得税（按利润，小微企业/无限公司有优惠系数）→ 可分配利润按 `dividendRate` 现金分红给全体股东 → 剩余留存利润超过阈值（默认 30000）征收留存税（5%）。

3. **需求价格弹性**
   - 消费不再固定客单价：实际有效价格随当日客流/供需调整（配置 `game.market.price-elasticity=0.80`、`discount-boost=0.50`、`pref-tolerance=1.25`）。
   - 玩家预设偏好商家仍优先，但价格偏差超出容忍或容量不足会自动寻找替代商家。

4. **税制补齐**
   - 企业所得税：`corporate-base-rate=0.10` ~ `corporate-max-rate=0.30`，随基尼动态；无限公司有系数优惠。
   - 个人所得税：月收入起征点 3000，三档累进 5% / 10% / 20%。
   - 留存利润税：阈值 30000、税率 5%。
   - 房产持有税：年 1%，按月/结算折算。
   - 财富+收入双重排名救助：政府现有财政中发，`wealth-weight=0.60`。
   - 所有税收记入政府账户，新增流水类型：`DIVIDEND` / `PERSONAL_TAX` / `PROPERTY_TAX` / `RETAINED_TAX` / `SHARE_ISSUE` / `SHARE_TRADE` / `LISTING_FEE` / `GROUP_POOL` / `MERGER_BUYOUT`。

#### 第二批：股份制、集团、股东会

5. **股份制与股票市场**
   - `Company` 新增：`totalShares`、`sharePrice`、`listed`、`companyType`、`groupId` 等；新增实体 `ShareHolding`（账户对某公司的持股）。
   - `CompanyType`：`LIMITED` 有限公司 / `UNLIMITED` 无限公司 / `JOINT_STOCK` 股份公司。
   - 创建企业时可指定企业类型、CEO 日薪、分红率、总股本；创始人初始持股 100%，初始股价 = 每股净资产。
   - 老企业启动时自动补齐字段并建立 100% 持股。
   - 股权操作：`buyShares` / `sellShares`（仅挂牌公司公开交易；优先从散户 NPC 股东买入/由富裕 NPC 接盘）、`issueSharesInternal`（控股股东增发，按 `issue-discount=0.90` 折价卖给 NPC 投资者，稀释创始人）、`setListed` / `delist`（仅股份公司且总股本 ≥ 1000、付挂牌费 3000）、`convertType`（挂牌公司不能直接转为非股份公司）。
   - 每日股价 `updateSharePrices`：PB 0.80 / PE 8 估值回归 + 0.25 均值回归 + 3% 日噪声。
   - 控制权：`controlling` = 持股 ≥ 50%；更新企业、招聘、解雇、注资、增发、挂牌等必须控股。第一大股东变化会同步 `ownerAccountId`，但不足 50% 不算控股。

6. **集团母公司**
   - 新增实体 `CompanyGroup`；成立集团要求：至少 2 家**自己控股 ≥50%** 的企业，集团控制人为创建者。
   - 支持成员增减（须保持控股 ≥2 家才可成立/吸纳）、解散、集团资金池内零成本划转（`GROUP_POOL` 流水）。
   - `GroupView` 提供合并余额、合并月营收、合并利润、合并市值等合并报表字段。

7. **股东会与提案**
   - 新增实体 `ShareholderProposal`、`ShareholderVote`；提案类型 `ProposalType`：调整分红率、增发股份、吸收合并、变更企业类型、挂牌等。
   - 任一股东可提案，提案人自动投赞成；NPC 股东按自身利益自动投票。
   - 通过条件：赞成票 ≥ 总股本 50% 且赞成 > 反对；通过后自动执行；月末清理过期未通过提案。
   - 流水/提案/状态枚举详见 `domain/enums/`。

8. **吸收合并**
   - `StockService.mergeCompanies`：合并方须由申请人控股；合并方公司账户现金按“市价与每股净资产孰高”买断目标公司全部外部股东；承接目标公司账户余额、员工、房产、员工上限；目标公司状态置 `MERGED` 并清理持股；合并方资金不足会拒绝（`合并方账户资金不足以买断目标公司少数股东`）。
   - 目前通过集团页「吸收合并」入口或 `POST /api/groups/merge` 触发。

#### 安卓端 v2 UI（已完成）

- `BusinessScreen` 重写为 6 个可横向滑动的子页签：**全部企业 / 我的企业 / 创建企业 / 股市 / 集团 / 股东会**。
  - **股市**：全部公司行情卡（股价、每股净资产、总市值、总股本、上月税后利润/本月利润、我的持股、持股比例、企业类型、是否挂牌），买入/卖出按钮。
  - **集团**：集团母公司说明、成立集团、刷新、成员列表、资金池划转、解散、吸纳/移出成员、吸收合并入口（合并方/被合并方下拉 + 确认）。
  - **股东会**：发起提案（选择持股企业、提案类型、参数）、查看全部提案、投票按钮、状态标签。
- `CreateCompanyTab` 新增企业主体类型（有限公司/无限公司/股份公司）、CEO 日薪、分红率、总股本。
- 经营管理弹窗新增：经营报表（余额/营收/成本/利润/上月利润/留存/今日客流）、股权结构（类型/总股本/股价/每股净资产/总市值/我的持股/全部股东列表）、CEO 日薪、分红率、保存经营策略。
- `MeScreen` 增加总财富（现金 + 房产 + 持股市值）与我的持股。
- `WorldScreen` 增加基尼说明，排行榜按财富展示。
- `Common.kt` 增加新流水类型、提案类型/状态、企业类型中文标签。
- `Models.kt` / `ApiService.kt` / `GameViewModel.kt` 补齐全部 v2 DTO 与动作。

#### 本轮验证结果（2026-12-19）

- 后端单元测试：`Tests run: 12, Failures: 0, Errors: 0`（`EconomyIntegrationTest` 7 + `V2EconomyTest` 5）。
- 安卓构建：`.\gradlew.bat assembleDebug` BUILD SUCCESSFUL（约 16s）。
- 真机（iQOO V2408A，Android 15）：新 APK 安装、登录 `devplayer01/secret123`、五个底部页签正常；商业页 6 个子 tab、经营管理弹窗新字段、创建企业新字段均正常渲染；真机提交「调整分红率」股东会提案自动通过并生效（分红率变 50%）。
- 接口全链路实测通过：创建股份公司 → 注资 → 增发 200 股（创始人稀释至 83.3%）→ 挂牌 → 买入 10 股 → 卖出 5 股 → 成立「曾氏集团」→ 集团内划转 100 → 吸收合并「测试餐饮」到「酒吧·星辉」（余额/员工/房产承接、目标注销）。
- 注意：dev 库因本轮真机/接口测试被修改过（devplayer01 的酒吧·星辉与测试餐饮合并，分红率 50%，存在一个仅 1 个成员的“曾氏集团”），可在集团页解散。

---

### 暂缓 / 未做（第三批及后续）

- 第三批：《集团缔造》式设施、产业链、新行业（供应链上下游、原料/工厂/物流等）——用户明确暂缓。
- 旧版 `scripts/e2e_api_test.py` 仍是 v1 用例（未含股票/集团/股东会），跑之前需更新或只作为 v1 回归参考。
- 部分百分比/税率/估值参数为经验默认值，需要经济数值调平与模拟验证。

---

## 四、本地运行方式

### 1. 后端（dev：H2 文件库，无需 MySQL/Redis）

```powershell
cd backend
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
java "-Dfile.encoding=UTF-8" -jar target\life-comeback-backend.jar --spring.profiles.active=dev
```

构建与测试：

```powershell
cd backend
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
cmd /c "mvn test > test.log 2>&1"
cmd /c "mvn -q -DskipTests package > package.log 2>&1"
```

dev 配置（`src/main/resources/application-dev.yml`）：

- H2 文件：`jdbc:h2:file:./data/life_comeback_dev;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE`
- `quartz.auto-startup: true`，`game.tick-seconds: 60`（现实 60 秒 = 1 游戏日）
- `game.dev-actions-enabled: true`，开放 `POST /api/world/tick` 手动推进
- H2 数据在 `backend/data/`，**不要随意删除**（本地测试账号 `devplayer01 / secret123` 在里面）

> 启动成功日志关键字：`Started LifeComebackApplication`、`Tomcat started on port 8080`、`DataInitializer : 世界已存在，跳过播种`。
> 启动大约需要 15~20 秒。端口 8080 被占用时先查监听进程结束。

生产 / Docker：

```bash
docker compose up -d --build
# 后端 http://localhost:8080；MySQL life/life123456；Redis 6379
```

### 2. 安卓端

```powershell
cd android
.\gradlew.bat assembleDebug --console=plain
# 产物：android\app\build\outputs\apk\debug\app-debug.apk
```

> `android/gradle/wrapper/gradle-wrapper.properties` 当前指向本机缓存 `file:///D:/AndroidTool/AndroidGradle/gradle-8.10-bin.zip`，换机器需改为官方地址或自己的 Gradle 路径。

### 3. 真机调试（本项目常用）

```powershell
$adb = "D:\AndroidTool\AndroidSDK\platform-tools\adb.exe"
& $adb -s 10AF991AQ300AQ3 install -r "android\app\build\outputs\apk\debug\app-debug.apk"
& $adb -s 10AF991AQ300AQ3 reverse tcp:8080 tcp:8080
& $adb -s 10AF991AQ300AQ3 shell am force-stop com.lifecomeback.app
& $adb -s 10AF991AQ300AQ3 shell monkey -p com.lifecomeback.app -c android.intent.category.LAUNCHER 1
# UI 节点文字 + 点击中心坐标
python scripts\ui_dump.py
```

- 真机登录服务器地址填 `http://127.0.0.1:8080/`（配合 `adb reverse`），账号 `devplayer01 / secret123`。
- 底部 tab 坐标（1440x3168）：我的 `(132,3006)`、商业 `(425,3006)`、房产 `(719,3006)`、赌场 `(1013,3006)`、世界 `(1308,3006)`。
- 用户偏好：真机测试**不要截图发给用户**，用文字汇报；截图只放本地自查（当前 `.gitignore` 已排除 `device_*.png`）。

---

## 五、后端架构与模块职责

### 1. 资金守恒（最高原则，改代码前必读）

- 所有主体（玩家、NPC、企业、政府）资金都在 `lc_account` 表，`Company.accountId` 关联 `AccountType.COMPANY` 账户。
- **唯一余额变动入口**：`LedgerService.transfer / tryTransfer`。同事务更新双方余额、禁止负数、按账户 ID 升序加行锁防死锁，并生成不可变 `LedgerEntry`。
- 世界初始化时记录 `WorldState.initialTotalMoney`；每个 tick 结束 `verifyMoneyConserved()`，不一致会抛异常回滚；`GET /api/world` 返回 `moneyConserved`。
- **新增任何资金流时必须使用已有或新增 `TxType`，走 Ledger；禁止直接 setBalance。**
- 破产/强制变卖等坏账场景也不能凭空创建货币（赔不起的部分形成坏账，不记账到不存在的人）。

### 2. 核心 Service

| 类 | 职责 |
|---|---|
| `AuthService` | 注册/登录、Token（Redis 可用则存 Redis，不可用降级内存） |
| `WorldBootstrapService` | 首次播种政府/NPC/企业/房产/初始股权 |
| `SettlementService` | 每个游戏日/月末结算核心（见下） |
| `CompanyService` | 企业创建/更新/雇佣/解雇/注资/收购/收支台账/控股校验 |
| `StockService` | 股权初始化、买卖、增发、挂牌/退市、类型转换、吸收合并、股价更新、财富估值 |
| `GroupService` | 集团成立/成员管理/解散/资金池划转 |
| `GovernanceService` | 股东会提案、投票、计票执行、月末清理 |
| `EmploymentService` | 应聘/辞职/自动工作/手动打卡/解雇 |
| `PropertyService` | 房源买卖/租赁/退租、汽车购买 |
| `CasinoService` | 入场费、下注、结算、强制变卖/破产 |
| `NpcService` | NPC 找工作/跳槽/购车买房/赌场/调价等自主决策 |
| `PreferenceService` | 玩家五维消费场所偏好 |
| `WorldQueryService` | 组装各类 View（CompanyView/MeView/GroupView/ProposalView 等） |

### 3. 每日 tick 顺序（`SettlementService.tick`）

1. 重置企业日接待容量、日营收/日成本/日客流；
2. 企业发工资（自动工作员工；手动员工需打卡）；余额不足 → 破产清算；
3. 五维生活消费（玩家+NPC；弹性有效价格；偏好商家/自动替代；企业家特殊要求：自有房、自有车、精神文明必须赌场）；
4. 企业经营费 → 政府；余额不足破产；
5. CEO 薪酬（当日利润>0 且余额≥日薪×7 才发，min(日薪, 当日利润×30%)）；
6. NPC 自主决策；
7. 更新股价 `updateSharePrices`；
8. 月末（30 天）：股东会未结提案清理/结算、按财富计算基尼、企业所得税、分红、留存税、个税、房产税、救助、月统计清零、需求重算与医药费；
9. 货币守恒校验 → 写入世界摘要 → WebSocket 广播 `TICK`。

### 4. 数据模型与枚举

- 实体：`Account`、`Company`、`ShareHolding`、`CompanyGroup`、`ShareholderProposal`、`ShareholderVote`、`Employment`、`Property`、`LedgerEntry`、`WorldState`、`ConsumptionPreference`、`NeedSatisfaction`、`CasinoBet` 等。
- 枚举：
  - `CompanyType`：LIMITED / UNLIMITED / JOINT_STOCK
  - `CompanyStatus`：ACTIVE / BANKRUPT / MERGED
  - `ProposalType`：调整分红率 / 增发 / 合并 / 变更类型 / 挂牌 等（以代码为准）
  - `ProposalStatus`：OPEN / PASSED / REJECTED / EXPIRED 等
  - `TxType`：包含 v1 全部 + v2 新增（分红、个税、房产税、留存税、增发、股份交易、挂牌费、集团资金池、合并买断等）

### 5. 配置（`backend/src/main/resources/application.yml`）

重点 v2 参数：

| 配置 | 默认 | 含义 |
|---|---|---|
| `game.company.ceo-profit-share-ratio` | 0.30 | CEO 当日最多拿当日利润比例 |
| `game.company.ceo-reserve-days` | 7 | 企业余额需 ≥ 日薪 × 7 天才发 CEO 薪酬 |
| `game.company.default-ceo-daily-salary` | 300 | 默认 CEO 日薪 |
| `game.company.default-dividend-rate` | 0.30 | 默认分红率 |
| `game.company.default-total-shares` | 1000 | 默认总股本 |
| `game.tax.corporate-base-rate / max-rate` | 0.10 / 0.30 | 企业所得税动态区间 |
| `game.tax.personal-threshold` | 3000 | 个税起征点 |
| `game.tax.personal-brackets` | 5% / 10% / 20% | 三档累进 |
| `game.tax.retained-earnings-threshold / retained-tax-rate` | 30000 / 0.05 | 留存利润税 |
| `game.tax.property-tax-annual-rate` | 0.01 | 房产持有税 |
| `game.market.price-elasticity / discount-boost / pref-tolerance` | 0.80 / 0.50 / 1.25 | 需求弹性参数 |
| `game.stock.pb-ratio / pe-ratio / mean-reversion / daily-noise` | 0.80 / 8 / 0.25 / 0.03 | 股价估值参数 |
| `game.stock.issue-discount` | 0.90 | 增发折价 |
| `game.stock.listing-fee` | 3000 | 挂牌费 |
| `game.stock.min-listing-shares` | 1000 | 最低挂牌股本 |
| `game.welfare.wealth-weight` | 0.60 | 救助排名中财富权重 |

所有配置由 `GameProperties` 绑定；新增规则参数请加到 `application.yml` 和 `GameProperties`，不要硬编码。

---

## 六、API 一览（统一响应 `{code, message, data}`，认证头 `Authorization: Bearer <token>`）

### v1 基础接口

| 方法 | 路径 | 说明 |
|---|---|---|
| POST | `/api/auth/register` | 注册玩家 |
| POST | `/api/auth/login` | 登录返回 token |
| GET | `/api/me` | 我的总览（余额、血量、需求、工作、企业、住房、流水、持股、财富） |
| PUT | `/api/me/consumption` | 设置消费偏好 `{needType, companyId}` |
| GET | `/api/companies?industry=` | 企业列表（含 v2 字段） |
| GET | `/api/companies/{id}` | 企业详情 + 员工列表 |
| POST | `/api/companies` | 创建企业（支持 companyType/ceoDailySalary/dividendRate/totalShares） |
| PUT | `/api/companies/{id}` | 调整单价/日薪/员工上限/筹码面额/CEO日薪/分红率（须控股） |
| POST | `/api/companies/{id}/hire` | 招聘 NPC `{count}` |
| POST | `/api/companies/{id}/inject` | 注资 `{amount}`（须控股） |
| POST | `/api/companies/{id}/acquire` | 收购他人企业 `{price}` |
| POST | `/api/employment/apply` | 应聘 `{companyId}` |
| POST | `/api/employment/quit` | 辞职 |
| PUT | `/api/employment/auto-work` | 自动工作开关 `{enabled}` |
| POST | `/api/employment/work` | 手动打卡 |
| POST | `/api/employment/{id}/fire` | 解雇 |
| GET | `/api/properties?status=` | 房源列表 |
| POST | `/api/properties/{id}/buy` / `rent` | 购房 / 租房 |
| POST | `/api/properties/leave-rental` | 退租 |
| POST | `/api/assets/car/buy` | 购车 |
| POST | `/api/casino/{casinoId}/bet` | 下注 `{chips, leverage, prediction}` |
| GET | `/api/world` | 世界状态（日、月、税率、基尼、货币守恒等） |
| GET | `/api/world/leaderboard?limit=` | 财富排行榜 |
| GET | `/api/world/ledger?limit=` | 世界流水 |
| POST | `/api/world/tick` | 仅 dev-actions-enabled 时手动推进一天 |
| WS | `/ws/game?token=` | TICK 实时推送，ping 返回 PONG |

### v2 新增接口

**股票 / 股权 `/api/stocks`**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/stocks` | 股票市场公司列表（含 myShares/myShareRatio/controlling/bookValuePerShare/marketCap 等） |
| GET | `/api/stocks/{companyId}/holders` | 股东列表 |
| POST | `/api/stocks/{companyId}/buy` | 买入 `{shares}`（须挂牌） |
| POST | `/api/stocks/{companyId}/sell` | 卖出 `{shares}`（须挂牌） |
| POST | `/api/stocks/{companyId}/issue` | 增发 `{shares}`（须控股，折价卖给 NPC） |
| POST | `/api/stocks/{companyId}/list` / `delist` | 挂牌 / 退市（须控股） |
| POST | `/api/stocks/{companyId}/convert` | 变更企业类型 `{companyType}`（须控股） |

**集团 `/api/groups`**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/groups` | 我控制的集团列表（含合并报表字段） |
| POST | `/api/groups` | 成立集团 `{name, companyIds}`（≥2 家均 ≥50% 控股） |
| POST | `/api/groups/{id}/add` / `remove` | 吸纳 / 移出成员 `{companyId}` |
| POST | `/api/groups/{id}/transfer` | 资金池划转 `{fromCompanyId, toCompanyId, amount}` |
| POST | `/api/groups/{id}/dissolve` | 解散集团 |
| POST | `/api/groups/merge` | 吸收合并 `{acquirerId, targetId}` |

**股东会 `/api/governance`**

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/governance/proposals?companyId=` | 提案列表 |
| POST | `/api/governance/proposals` | 发起提案 `{companyId, type, paramValue, paramText}` |
| POST | `/api/governance/proposals/{id}/vote` | 投票 `{support}` |

---

## 七、安卓端结构速记

- `data/Models.kt`：与后端 DTO 一一对应的 data class；v2 已加 CompanyView 新字段、HoldingView、GroupView、ProposalView、MeView.wealth/holdings 等。
- `data/ApiService.kt`：Retrofit 接口，包含全部 v2 端点。
- `data/GameRepository.kt`：REST 调用 + OkHttp WebSocket 监听。
- `ui/GameViewModel.kt`：`UiState` 含 `token/loading/message/wsStatus/me/world/companies/stocks/groups/proposals/properties/leaderboard/globalLedger/lastBet/companyRev/bizTabRequest`；统一加载、动作、刷新。
- `ui/BusinessScreen.kt`：最大页面，含 6 个子 tab + `ManageCompanyDialog`（经营报表、股权结构、经营策略、注资、招聘、员工解雇、完成）。
- `ui/MeScreen.kt`：身份卡、总财富、需求、工作、流水、持股、退出登录等。
- `ui/WorldScreen.kt`：世界状态、基尼/税率说明、财富排行榜、全球流水。
- 构建注意：Kotlin 编译报错时先看 `android_build.log`；`ManageCompanyDialog` 曾因 lambda 参数遮蔽导致编译失败，改内部变量名解决。

---

## 八、测试与验证

```powershell
cd backend
$env:JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
cmd /c "mvn test > test.log 2>&1"
# 结果应为 Tests run: 12, Failures: 0, Errors: 0
```

- `EconomyIntegrationTest`（7 项）：播种与货币守恒、账本、每日 tick、月末结算、赌场、企业生命周期、企业破产。
- `V2EconomyTest`（5 项）：需求弹性、股份生命周期（增发/挂牌/买卖/失控制权限制）、CEO 无营收不发薪、股东会+集团+吸收合并、月末所得税/分红/留存税/个税。
- 测试配置：`src/test/resources/application-test.yml`（H2 内存 `create-drop`、npc 60、companies-per-industry 1、properties 10、gamble 0.05、tick 3600、quartz 关闭）。
- dev 实例冒烟：后端启动 dev 后 `python scripts\v2_smoke.py`、`python scripts\v2_flow2.py`（注意脚本含真实写入，dev 库会产生测试公司/集团/合并，跑前心里有数）。

---

## 九、已知问题与不足（用户明确表示“还是有很多不足，先到这儿”）

### 经济 / 市场设定层面（最需要后续优化）

1. **经济循环仍偏简单**：目前消费需求偏刚性、NPC 消费与定价策略较机械，企业盈亏容易两极分化；缺少更真实的市场供需、库存、产能利用率、工资议价等。
2. **股票市场较薄**：买卖对手盘主要是 NPC，价格由公式驱动（PB/PE+噪声），缺少玩家间撮合、订单簿、涨跌停、流动性/成交量约束；增发与分红对股价的影响还比较粗糙。
3. **估值与参数未调平**：PB 0.80 / PE 8 / 回归 0.25 / 噪声 0.03、税率区间、工资、经营费、挂牌费等均为经验值，未做长时间经济模拟与通胀/集中度校验。
4. **缺少金融中介**：没有银行贷款、债券、抵押、做空、破产重组；企业融资主要靠老板注资与增发。
5. **集团功能偏基础**：只有资金池与合并报表，缺少集团内部担保、交叉持股限制、关联交易定价与反避税。
6. **股东会治理较简化**：NPC 股东投票规则简单；没有董事会、表决权差异、提案冷却/门槛；通过后立即执行，无过渡期。
7. **吸收合并后集团只剩 1 家成员不会自动解散**，需要手动解散；是否限制成员数 <2 的集团继续存在待定。
8. **破产/坏账/货币守恒边界**：赌场/企业破产和强制变卖场景较复杂，后续改结算逻辑必须重跑守恒测试。

### 工程层面

1. **旧库枚举列迁移是启动时 ALTER 为 VARCHAR 的兼容方案**：新库仍会被 Hibernate 建为 ENUM，每次启动检查并迁移。长期建议统一 `@Enumerated(EnumType.STRING)` + `@Column(columnDefinition="varchar(...)")` 或加 Flyway/Liquibase 正式迁移脚本。
2. **Quartz 首次触发延迟一个周期**：用于避开启动迁移抢锁，因此启动后第一个游戏日要等一个 tick 周期（60s）；若以后启动耗时大于 tick 周期需再评估。
3. **旧脚本过时**：`scripts/e2e_api_test.py` 仍是 v1 断言，跑新库可能失败（例如老板固定收入、旧收购规则）；需要按 v2 重写或标注 deprecated。
4. **缺少安卓 UI 自动化测试**：目前靠 `scripts/ui_dump.py` + 真机手工验证；可考虑 Compose UI Test 或 Appium。
5. **跨设备构建**：gradle wrapper 指向本机 `file:///D:/...`，clone 后需改 `distributionUrl`；`local.properties`、SDK 路径、adb 路径均需按新机器配置。
6. **前端刷新时机**：部分页面依赖进入页面/登录/tick 时拉取；外部接口改动后需手动点「刷新」才显示（例如集团列表），可考虑下拉刷新或统一轮询。
7. **认证/安全默认值**：`GAME_TOKEN_SECRET`、MySQL 默认密码等为本地开发默认值，真正上线必须通过环境变量覆盖；CORS、HTTPS、限流、防刷接口未做。
8. **并发与性能**：单体 + 同步 tick，在企业/NPC 很多时 `SettlementService.tick` 可能变慢；`@DisallowConcurrentExecution` 避免重入，但缺少性能压测与慢查询优化。
9. **数据持久化**：dev 用 H2 文件库且无版本化迁移；上生产 MySQL 时需验证 DDL 更新、字符集、时区与枚举列行为。
10. **响应式/离线体验**：WebSocket 断线重连、通知、深色模式等基础体验可继续打磨。

---

## 十、后续开发建议路线（按优先级）

**P0：先补测试与回归基线**

1. 把 `scripts/e2e_api_test.py` 按 v2 重写，覆盖：注册登录 → 创建不同类型企业 → 招聘/注资/调价 → 增发/挂牌/买入/卖出 → 提案/投票/通过/否决 → 成立集团/划转/解散 → 吸收合并（含合并方资金不足失败用例）→ 月末税/分红/个税/房产税/留存税 → 货币守恒。
2. 给 `StockService` 关键边界补单元测试：未挂牌买卖、超额买入、卖空拒绝、增发后失去 50% 控制权、挂牌后不能直接转 LIMITED、合并不能自并等。
3. 增加长时间模拟（如连续 6~12 个月）的经济指标回归：货币总量守恒、基尼、平均企业利润、破产率、股价区间、政府赤字/盈余。

**P1：经济循环与市场深化（用户最关心的“不足”）**

4. 需求侧：消费需求分层（必需品/改善型）、价格弹性与收入弹性、更多消费渠道与新行业；供给端：库存/产能/原料成本，为第三批产业链做准备。
5. 股票市场：玩家间撮合/挂单或至少更真实的做市机制、成交量与换手率、涨跌幅限制、公告/财报驱动股价；区分流通股与非流通股。
6. 集团与治理：集团成员少于 2 家自动解散或限制；集团合并报表按业务线拆分；股东会提案门槛与冷却、董事会/经理人（CEO 聘任，而非老板自动拿薪）。
7. 金融：银行贷款/经营贷（利率随动态税率/基尼或企业信用）、抵押物、违约与破产重组，仍须保持货币守恒。

**P2：体验与工程化**

8. 安卓端：统一刷新策略、加载态/错误提示、横滑子 tab 指示器、输入校验、空状态引导、股票K线/持仓页。
9. 工程化：Flyway 迁移、Docker 镜像、GitHub Actions（mvn test + gradle assembleDebug）、环境变量模板 `.env.example`、日志审计与后台管理接口。
10. 第三批（用户暂缓，但方向保留）：设施、产业链、新行业（制造/物流/原料/研发等），设计时优先扩展配置与数据表，避免写死。

---

## 十一、踩坑记录 / 开发注意事项（非常重要）

1. **Windows 下写 UTF-8 文件不要带 BOM**：PowerShell 5 `Set-Content -Encoding utf8` 会写 BOM，导致 Java 报“非法字符 \ufeff”。统一用：
   `[System.IO.File]::WriteAllText(path, text, New-Object System.Text.UTF8Encoding($false))`
   写文件后用 `Read` 或 `javac/mvn` 验证；本轮已剥离过 30 个文件 BOM。
2. **H2 旧库枚举列坑**：新增 `TxType` / `ProposalType` / `CompanyStatus` 等枚举值后，旧库 ENUM 列会报 `Value not permitted for column`。已在 `DataInitializer.migrateEnumColumns()` 里自动将相关枚举列迁移为 `VARCHAR(32)`；如果新增其他枚举列，记得把表名/列名加入 `ENUM_COLUMNS`。旧库备份：`backend/data/life_comeback_dev.mv.db.bak_v2`。
3. **H2 MVStore 行锁冲突**：Quartz 若在启动瞬间 tick，会和 `DataInitializer` 的迁移/补字段并发写同一行，报 `locked by tx ... within 2000 ms` 并导致应用优雅关闭。`QuartzJobConfig` 已把首次触发延迟 `tick-seconds`；不要改回 `.startNow()`。
4. **货币守恒是红线**：任何新功能涉及钱，必须走 `LedgerService` 并加相应 `TxType`；改完必跑 `mvn test` 看守恒校验。
5. **dev 库不能随便删**：里面有 `devplayer01/secret123` 及历史测试数据；如需干净环境，先备份或换新的 H2 文件路径。
6. **安卓构建**：测试前确保 8080 后端在跑，真机先 `adb reverse tcp:8080 tcp:8080`；APK 安装后如果账号状态不对，可 `adb shell pm clear com.lifecomeback.app` 回登录页（用户已明确不要截图发给他，UI 验证用 `ui_dump.py` 文本）。
7. **PowerShell 调 adb**：`$d="-s xxx"` 作为单参数传给 `& $adb $d` 会被拆错，需把 `-s 10AF991AQ300AQ3` 分开直接写。
8. **Git**：`.gitignore` 已排除运行时数据、构建产物、日志、截图证据与 docx；提交前用 `git status` 确认没有 `backend/data`、`target`、`build`、`*.log`、`device_*.png`。
9. **MCP/工具**：仓库创建用 GitHub MCP；日常 commit/push 用本机 git + GitHub Credential Manager。不要将 token/secret 写入源码或文档。

---

## 十二、交接检查清单

下次继续开发前：

- [ ] `cd backend && mvn test` → 12/12 通过
- [ ] 启动 dev 后端 → 看到 `Started LifeComebackApplication` 与 `DataInitializer : 世界已存在，跳过播种`
- [ ] `cd android && .\gradlew.bat assembleDebug` 成功
- [ ] 需要真机时 `adb reverse tcp:8080 tcp:8080`，用 `devplayer01/secret123` 登录
- [ ] 若改了枚举 / 表结构 / tick 流程，先看“踩坑记录”
- [ ] 若发布到生产 MySQL，检查枚举列与 `GAME_TOKEN_SECRET` 等环境变量

开发记录：

| 日期 | 里程碑 |
|---|---|
| 2026-12-18 之前 | v1.0 双端搭建、真机修复 10+ bug、基础经济闭环 |
| 2026-12-19 | v2.0 第一批 + 第二批：CEO 薪酬/利润回流/弹性/税制/股份制/集团/股东会/吸收合并；12 测试全过；安卓 v2 UI 与真机验证；修复旧库枚举迁移与 Quartz 启动锁冲突 |