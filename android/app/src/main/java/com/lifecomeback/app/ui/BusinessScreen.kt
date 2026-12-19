package com.lifecomeback.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifecomeback.app.data.*
import java.util.Locale

private val INDUSTRIES = listOf(
    "CLOTHING" to "服装店", "RESTAURANT" to "餐厅", "REAL_ESTATE" to "房地产",
    "CAR_DEALER" to "汽车4S店", "BUS" to "公交公司", "BAR" to "酒吧", "CASINO" to "赌场"
)

private val COMPANY_TYPES = listOf(
    "LIMITED" to "有限公司", "UNLIMITED" to "无限公司", "JOINT_STOCK" to "股份公司"
)

private val PROPOSAL_TYPES = listOf(
    "DIVIDEND_RATE" to "调整分红率", "SHARE_ISSUE" to "增发股份",
    "MERGER" to "吸收合并", "CHANGE_TYPE" to "变更企业类型", "LISTING" to "挂牌/退市"
)

private fun fmt(v: Double?): String = String.format(Locale.US, "%.2f", v ?: 0.0)

@Composable
fun BusinessScreen(vm: GameViewModel, ui: UiState) {
    var tab by remember { mutableStateOf(0) }
    val me = ui.me
    LaunchedEffect(ui.bizTabRequest) { ui.bizTabRequest?.let { tab = it; vm.consumeBizTabRequest() } }

    Column(Modifier.fillMaxSize().background(Cream)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("全部企业", "我的企业", "创建企业", "股市", "集团", "股东会").forEachIndexed { i, title ->
                FilterChip(
                    selected = tab == i,
                    onClick = { tab = i },
                    label = { Text(title) }
                )
            }
        }
        when (tab) {
            0 -> AllCompaniesTab(vm, ui)
            1 -> MyCompaniesTab(vm, ui)
            2 -> CreateCompanyTab(vm, me)
            3 -> StocksTab(vm, ui)
            4 -> GroupsTab(vm, ui)
            else -> GovernanceTab(vm, ui)
        }
    }
}

// ===================== 全部企业 =====================

@Composable
private fun AllCompaniesTab(vm: GameViewModel, ui: UiState) {
    val me = ui.me
    var acquireTarget by remember { mutableStateOf<CompanyView?>(null) }
    var acquirePrice by remember { mutableStateOf("") }
    var manageTarget by remember { mutableStateOf<CompanyView?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(ui.companies, key = { it.id }) { c ->
            val isMine = me != null && c.controlling
            val canApply = me != null && me.employment == null && !isMine && c.employeeCount < c.maxEmployees
            SectionCard(modifier = Modifier.padding(bottom = 0.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(industryIcon(c.industry), fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("${c.industryLabel} · 老板 ${c.ownerName ?: "-"}${if (c.playerOwned) "（玩家）" else ""}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (isMine) Pill("控股", GoldSoft, Ink)
                    if (c.listed) { Spacer(Modifier.width(4.dp)); Pill("已上市", Color(0xFFDFF0E0), Positive) }
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(if (c.industry == "CASINO") "入场费" else "单价", style = MaterialTheme.typography.bodySmall)
                        Text(money(c.price), fontWeight = FontWeight.Bold, color = Gold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("股价", style = MaterialTheme.typography.bodySmall)
                        Text(money(c.sharePrice), fontWeight = FontWeight.Bold, color = InkText)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("员工", style = MaterialTheme.typography.bodySmall)
                        Text("${c.employeeCount}/${c.maxEmployees}", fontWeight = FontWeight.Bold, color = InkText)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("今日余量", style = MaterialTheme.typography.bodySmall)
                        Text("${c.dailyCapacityLeft?.toInt() ?: 0}", fontWeight = FontWeight.Bold, color = InkText)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isMine) {
                        Button(onClick = { manageTarget = c }, modifier = Modifier.weight(1f)) { Text("经营管理") }
                    } else {
                        OutlinedButton(
                            onClick = { vm.applyJob(c.id) },
                            enabled = canApply,
                            modifier = Modifier.weight(1f)
                        ) { Text(if (me?.employment != null) "已有工作" else if (c.employeeCount >= c.maxEmployees) "岗位已满" else "应聘") }
                        OutlinedButton(
                            onClick = { acquireTarget = c; acquirePrice = fmt(c.minAcquirePrice ?: 2000.0) },
                            enabled = me != null,
                            modifier = Modifier.weight(1f)
                        ) { Text("收购") }
                    }
                }
            }
        }
    }

    acquireTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { acquireTarget = null },
            title = { Text("收购 ${target.name}") },
            text = {
                Column {
                    Text("收购款将从你的账户转给原老板 ${target.ownerName}，企业账户余额 ${money(target.balance)} 一并归你。", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text("最低收购价 ${money(target.minAcquirePrice)}（不低于企业账户余额、近 3 个月营收、注册手续费与总市值中的最大值）", style = MaterialTheme.typography.bodySmall, color = Gold)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = acquirePrice, onValueChange = { acquirePrice = it }, label = { Text("收购价格") }, singleLine = true)
                }
            },
            confirmButton = {
                val p = acquirePrice.toDoubleOrNull()
                val minP = target.minAcquirePrice ?: 0.0
                TextButton(
                    enabled = p != null && p >= minP,
                    onClick = {
                        if (p != null && p >= minP) vm.acquire(target.id, p)
                        acquireTarget = null
                    }
                ) { Text("确认收购") }
            },
            dismissButton = { TextButton(onClick = { acquireTarget = null }) { Text("取消") } }
        )
    }

    manageTarget?.let { target ->
        ManageCompanyDialog(vm, target, ui.companyRev) { manageTarget = null }
    }
}

@Composable
private fun ManageCompanyDialog(vm: GameViewModel, target: CompanyView, rev: Int, onDismiss: () -> Unit) {
    var detail by remember { mutableStateOf<CompanyDetail?>(null) }
    var price by remember { mutableStateOf(target.price.toString()) }
    var salary by remember { mutableStateOf(target.dailySalary.toString()) }
    var maxEmp by remember { mutableStateOf(target.maxEmployees.toString()) }
    var chip by remember { mutableStateOf((target.chipDenomination ?: 100.0).toString()) }
    var ceoSalary by remember { mutableStateOf((target.ceoDailySalary ?: 300.0).toString()) }
    var dividendRate by remember { mutableStateOf((target.dividendRate ?: 0.3).toString()) }
    var injectAmount by remember { mutableStateOf("1000") }
    LaunchedEffect(target.id, rev) {
        vm.loadCompanyDetail(target.id) { d ->
            detail = d
            d?.company?.let { c ->
                price = c.price.toString(); salary = c.dailySalary.toString()
                maxEmp = c.maxEmployees.toString(); chip = (c.chipDenomination ?: 100.0).toString()
                ceoSalary = (c.ceoDailySalary ?: 300.0).toString(); dividendRate = (c.dividendRate ?: 0.3).toString()
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(target.name) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                val c = detail?.company ?: target
                Text("经营报表（本月）", style = MaterialTheme.typography.titleSmall, color = Ink)
                InfoRow("企业账户余额", money(c.balance), Gold)
                InfoRow("本月营业收入", money(c.monthlyRevenue))
                InfoRow("本月营业成本", money(c.monthlyExpense))
                InfoRow("本月利润（实时）", money(c.monthlyProfit), if ((c.monthlyProfit ?: 0.0) >= 0) Positive else Negative)
                InfoRow("上月税后利润", money(c.lastMonthProfit))
                InfoRow("未分配利润（留存）", money(c.retainedEarnings))
                InfoRow("今日客流 / 收入", "${c.dailyCustomers ?: 0} 人 / ${money(c.dailyRevenue)}")
                Spacer(Modifier.height(6.dp))
                Text("股权结构", style = MaterialTheme.typography.titleSmall, color = Ink)
                InfoRow("企业类型", c.companyTypeLabel ?: "-")
                InfoRow("总股本 / 股价", "${fmt(c.totalShares)} 股 / ${money(c.sharePrice)}")
                InfoRow("每股净资产", money(c.bookValuePerShare))
                InfoRow("总市值", money(c.marketCap))
                InfoRow("我的持股", "${fmt(c.myShares)} 股（${pct(c.myShareRatio ?: 0.0)}）")
                detail?.holders?.take(5)?.forEach { h ->
                    InfoRow("  ${h.name}${if (h.type == "PLAYER") "（玩家）" else ""}", "${fmt(h.shares)} 股 · ${pct(h.ratio)}")
                }
                Spacer(Modifier.height(8.dp))
                Text("经营策略", style = MaterialTheme.typography.titleSmall, color = Ink)
                OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text(if (c.industry == "CASINO") "入场费" else "单价") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = salary, onValueChange = { salary = it }, label = { Text("员工日薪") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = maxEmp, onValueChange = { maxEmp = it }, label = { Text("员工上限") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = ceoSalary, onValueChange = { ceoSalary = it }, label = { Text("CEO 日薪（仅当日盈利且资金高于警戒线时按利润比例发放）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(value = dividendRate, onValueChange = { dividendRate = it }, label = { Text("分红率（0~1，如 0.3 = 税后利润 30% 月末分红）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (c.industry == "CASINO") {
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(value = chip, onValueChange = { chip = it }, label = { Text("筹码面额") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        vm.updateCompany(c.id, UpdateCompanyReq(
                            price = price.toDoubleOrNull(), dailySalary = salary.toDoubleOrNull(),
                            maxEmployees = maxEmp.toIntOrNull(),
                            chipDenomination = if (c.industry == "CASINO") chip.toDoubleOrNull() else null,
                            ceoDailySalary = ceoSalary.toDoubleOrNull(),
                            dividendRate = dividendRate.toDoubleOrNull()
                        ))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("保存经营策略", color = Color.White) }
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = Divider)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = injectAmount, onValueChange = { injectAmount = it }, label = { Text("注资金额") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { injectAmount.toDoubleOrNull()?.let { vm.inject(c.id, it) } }, modifier = Modifier.weight(1f)) { Text("注资") }
                    OutlinedButton(onClick = { vm.hire(c.id, 1) }, modifier = Modifier.weight(1f)) { Text("招聘 1 人") }
                }
                Spacer(Modifier.height(10.dp))
                Text("在职员工（解雇后岗位空出）", style = MaterialTheme.typography.bodySmall, color = Ink)
                Spacer(Modifier.height(4.dp))
                detail?.employees?.forEach { e ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(e.name, style = MaterialTheme.typography.bodyMedium)
                            Text("日薪 ${money(e.dailySalary)} · ${if (e.autoWork) "自动工作" else "手动打卡"}", style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { vm.fire(e.employmentId) }) { Text("解雇", color = Negative) }
                    }
                }
                if (detail?.employees.isNullOrEmpty()) EmptyHint("暂无员工：没有员工的消费型企业无法接待顾客，请先招聘。")
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.refreshMe(); vm.refreshCompanies(); onDismiss() }) { Text("完成") }
        }
    )
}

// ===================== 我的企业 =====================

@Composable
private fun MyCompaniesTab(vm: GameViewModel, ui: UiState) {
    val mine = ui.stocks.filter { it.controlling }.ifEmpty { ui.me?.companies.orEmpty() }
    var manageTarget by remember { mutableStateOf<CompanyView?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (mine.isEmpty()) {
            item {
                SectionCard { EmptyHint("你还没有控股企业（持股 ≥50%）。点击上方「创建企业」开启创业人生，或到「股市」买入股份。") }
            }
        }
        items(mine, key = { it.id }) { c ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(industryIcon(c.industry), fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("${c.industryLabel} · ${c.companyTypeLabel ?: "-"} · ${if (c.listed) "已上市" else "未上市"}", style = MaterialTheme.typography.bodySmall)
                    }
                    Pill("${pct(c.myShareRatio ?: 0.0)}", GoldSoft, Ink)
                }
                Spacer(Modifier.height(8.dp))
                InfoRow("企业账户余额", money(c.balance), Gold)
                InfoRow("本月收入 / 成本", "${money(c.monthlyRevenue)} / ${money(c.monthlyExpense)}")
                InfoRow("本月利润（实时）", money(c.monthlyProfit), if ((c.monthlyProfit ?: 0.0) >= 0) Positive else Negative)
                InfoRow("上月税后利润", money(c.lastMonthProfit))
                InfoRow("员工", "${c.employeeCount}/${c.maxEmployees} · 今日余量 ${c.dailyCapacityLeft?.toInt() ?: 0}")
                InfoRow("股价 / 总市值", "${money(c.sharePrice)} / ${money(c.marketCap)}")
                InfoRow("分红率 / CEO 日薪", "${pct(c.dividendRate ?: 0.0)} / ${money(c.ceoDailySalary)}")
                Spacer(Modifier.height(8.dp))
                Button(onClick = { manageTarget = c }, modifier = Modifier.fillMaxWidth()) { Text("经营管理") }
            }
        }
    }
    manageTarget?.let { ManageCompanyDialog(vm, it, ui.companyRev) { manageTarget = null } }
}

// ===================== 创建企业 =====================

@Composable
private fun CreateCompanyTab(vm: GameViewModel, me: MeView?) {
    var name by remember { mutableStateOf("") }
    var industry by remember { mutableStateOf("RESTAURANT") }
    var price by remember { mutableStateOf("60") }
    var salary by remember { mutableStateOf("300") }
    var maxEmp by remember { mutableStateOf("5") }
    var chip by remember { mutableStateOf("100") }
    var capital by remember { mutableStateOf("1000") }
    var companyType by remember { mutableStateOf("LIMITED") }
    var ceoSalary by remember { mutableStateOf("300") }
    var dividendRate by remember { mutableStateOf("0.30") }
    var totalShares by remember { mutableStateOf("1000") }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
        SectionCard(title = "创建企业") {
            Text("注册手续费进入政府财政。v2 起老板不再按固定倍数领日薪：CEO 薪酬只在当日盈利且公司资金高于警戒线时按利润比例发放；税后利润按分红率于月末分给全体股东。公司类型决定税负与能否挂牌：无限公司企业税减 10%，股份公司可挂牌、增发并召开股东会。", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("企业名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(10.dp))
            Text("选择行业", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                INDUSTRIES.forEach { (code, label) ->
                    FilterChip(selected = industry == code, onClick = { industry = code }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(10.dp))
            Text("企业主体类型", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                COMPANY_TYPES.forEach { (code, label) ->
                    FilterChip(selected = companyType == code, onClick = { companyType = code }, label = { Text(label) })
                }
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(value = price, onValueChange = { price = it }, label = { Text(if (industry == "CASINO") "入场费" else "客单价") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = salary, onValueChange = { salary = it }, label = { Text("员工日薪") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = maxEmp, onValueChange = { maxEmp = it }, label = { Text("员工上限（每员工每天可接待约 15 位顾客）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            if (industry == "CASINO") {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = chip, onValueChange = { chip = it }, label = { Text("筹码面额") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = capital, onValueChange = { capital = it }, label = { Text("初始注资（从你的余额转入企业账户，当前余额 ${money(me?.balance)}）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = ceoSalary, onValueChange = { ceoSalary = it }, label = { Text("CEO 日薪（上限：当日利润的 30%）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = dividendRate, onValueChange = { dividendRate = it }, label = { Text("分红率（0~1）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = totalShares, onValueChange = { totalShares = it }, label = { Text("总股本（股，创始人初始持股 100%）") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    vm.createCompany(CreateCompanyReq(
                        name = name.trim(), industry = industry,
                        price = price.toDoubleOrNull() ?: 60.0,
                        dailySalary = salary.toDoubleOrNull() ?: 300.0,
                        maxEmployees = maxEmp.toIntOrNull() ?: 5,
                        chipDenomination = if (industry == "CASINO") chip.toDoubleOrNull() else null,
                        initialCapital = capital.toDoubleOrNull() ?: 0.0,
                        companyType = companyType,
                        ceoDailySalary = ceoSalary.toDoubleOrNull() ?: 300.0,
                        dividendRate = dividendRate.toDoubleOrNull() ?: 0.3,
                        totalShares = totalShares.toDoubleOrNull() ?: 1000.0
                    ))
                },
                enabled = name.trim().length >= 2,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) { Text("支付手续费并创建") }
        }
    }
}

// ===================== 股市 =====================

@Composable
private fun StocksTab(vm: GameViewModel, ui: UiState) {
    var tradeTarget by remember { mutableStateOf<Pair<CompanyView, Boolean>?>(null) } // second = isBuy
    var sharesInput by remember { mutableStateOf("100") }
    var issueTarget by remember { mutableStateOf<CompanyView?>(null) }
    var issueInput by remember { mutableStateOf("500") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("股票市场", style = MaterialTheme.typography.titleMedium)
                        Text("股价由净资产 + 盈利决定并每日波动；挂牌公司可公开买卖。控股线为持股 ≥50%。", style = MaterialTheme.typography.bodySmall)
                    }
                    OutlinedButton(onClick = { vm.refreshStocks() }) { Text("刷新") }
                }
            }
        }
        items(ui.stocks, key = { it.id }) { c ->
            val myShares = c.myShares ?: 0.0
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(industryIcon(c.industry), fontSize = 24.sp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${c.industryLabel} · ${c.companyTypeLabel ?: "-"}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (c.listed) Pill("已上市", Color(0xFFDFF0E0), Positive) else Pill("未上市", Color(0xFFEFE9DB), Ink)
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("股价", style = MaterialTheme.typography.bodySmall)
                        Text(money(c.sharePrice), fontWeight = FontWeight.Bold, color = Gold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("每股净资产", style = MaterialTheme.typography.bodySmall)
                        Text(money(c.bookValuePerShare), fontWeight = FontWeight.Bold, color = InkText)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("总市值", style = MaterialTheme.typography.bodySmall)
                        Text(money(c.marketCap), fontWeight = FontWeight.Bold, color = InkText)
                    }
                }
                Spacer(Modifier.height(4.dp))
                InfoRow("总股本", "${fmt(c.totalShares)} 股")
                InfoRow("上月税后利润 / 本月利润", "${money(c.lastMonthProfit)} / ${money(c.monthlyProfit)}")
                InfoRow("我的持股", if (myShares > 0) "${fmt(myShares)} 股（${pct(c.myShareRatio ?: 0.0)}）${if (c.controlling) " · 控股" else ""}" else "未持有")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { tradeTarget = c to true; sharesInput = "100" },
                        enabled = c.listed,
                        modifier = Modifier.weight(1f)
                    ) { Text("买入") }
                    OutlinedButton(
                        onClick = { tradeTarget = c to false; sharesInput = myShares.toString() },
                        enabled = c.listed && myShares > 0,
                        modifier = Modifier.weight(1f)
                    ) { Text("卖出") }
                }
                if (c.controlling) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { issueTarget = c; issueInput = "500" }, modifier = Modifier.weight(1f)) { Text("增发") }
                        if (c.listed) {
                            OutlinedButton(onClick = { vm.delistCompany(c.id) }, modifier = Modifier.weight(1f)) { Text("退市") }
                        } else {
                            OutlinedButton(onClick = { vm.listCompany(c.id) }, modifier = Modifier.weight(1f)) { Text("挂牌") }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        COMPANY_TYPES.forEach { (code, label) ->
                            if (code != c.companyType) {
                                OutlinedButton(
                                    onClick = { vm.convertCompany(c.id, code) },
                                    enabled = !(c.listed && code != "JOINT_STOCK"),
                                    modifier = Modifier.weight(1f)
                                ) { Text("转${label.take(2)}") }
                            }
                        }
                    }
                }
            }
        }
    }

    tradeTarget?.let { (c, isBuy) ->
        AlertDialog(
            onDismissRequest = { tradeTarget = null },
            title = { Text((if (isBuy) "买入 " else "卖出 ") + c.name) },
            text = {
                Column {
                    Text("当前股价 ${money(c.sharePrice)} · 总股本 ${fmt(c.totalShares)} 股", style = MaterialTheme.typography.bodySmall)
                    Text("我的持股 ${fmt(c.myShares)} 股（${pct(c.myShareRatio ?: 0.0)}）· 可用资金 ${money(ui.me?.balance)}", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = sharesInput, onValueChange = { sharesInput = it }, label = { Text("股数") }, singleLine = true)
                    val n = sharesInput.toDoubleOrNull()
                    if (n != null && n > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("预计成交金额 ${money(n * (c.sharePrice ?: 0.0))}", style = MaterialTheme.typography.bodySmall, color = Gold)
                    }
                }
            },
            confirmButton = {
                val n = sharesInput.toDoubleOrNull()
                TextButton(enabled = n != null && n > 0, onClick = {
                    if (n != null && n > 0) {
                        if (isBuy) vm.buyShares(c.id, n) else vm.sellShares(c.id, n)
                    }
                    tradeTarget = null
                }) { Text("确认") }
            },
            dismissButton = { TextButton(onClick = { tradeTarget = null }) { Text("取消") } }
        )
    }

    issueTarget?.let { c ->
        AlertDialog(
            onDismissRequest = { issueTarget = null },
            title = { Text("增发股份 · ${c.name}") },
            text = {
                Column {
                    Text("按市价 9 折（${money((c.sharePrice ?: 0.0) * 0.9)}/股）向投资人发行新股，认购款全部进入企业账户，总股本扩大、你的持股比例被稀释。单次最多增发现有总股本的 200%。", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = issueInput, onValueChange = { issueInput = it }, label = { Text("增发股数") }, singleLine = true)
                    val n = issueInput.toDoubleOrNull()
                    if (n != null && n > 0) {
                        Spacer(Modifier.height(4.dp))
                        Text("预计募资 ${money(n * (c.sharePrice ?: 0.0) * 0.9)}，增发后总股本 ${fmt((c.totalShares ?: 0.0) + n)} 股", style = MaterialTheme.typography.bodySmall, color = Gold)
                    }
                }
            },
            confirmButton = {
                val n = issueInput.toDoubleOrNull()
                TextButton(enabled = n != null && n > 0, onClick = {
                    if (n != null && n > 0) vm.issueShares(c.id, n)
                    issueTarget = null
                }) { Text("确认增发") }
            },
            dismissButton = { TextButton(onClick = { issueTarget = null }) { Text("取消") } }
        )
    }
}

// ===================== 集团 =====================

@Composable
private fun GroupsTab(vm: GameViewModel, ui: UiState) {
    val myControlled = ui.stocks.filter { it.controlling }
    var showForm by remember { mutableStateOf(false) }
    var groupName by remember { mutableStateOf("") }
    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var transferGroup by remember { mutableStateOf<GroupView?>(null) }
    var fromId by remember { mutableStateOf<Long?>(null) }
    var toId by remember { mutableStateOf<Long?>(null) }
    var transferAmount by remember { mutableStateOf("500") }
    var mergeAcquirer by remember { mutableStateOf<Long?>(null) }
    var mergeTarget by remember { mutableStateOf<Long?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionCard(title = "集团母公司") {
                Text("把由你控股（持股 ≥50%）的 2 家以上企业纳入同一集团，可查看合并报表、在成员企业间使用集团资金池零成本划转，并可对同一控制下的企业进行吸收合并。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showForm = true; selectedIds = emptySet() }, enabled = myControlled.size >= 2, modifier = Modifier.weight(1f)) { Text("成立集团") }
                    OutlinedButton(onClick = { vm.refreshGroups() }, modifier = Modifier.weight(1f)) { Text("刷新") }
                }
                if (myControlled.size < 2) {
                    Spacer(Modifier.height(6.dp))
                    Text("你当前控股 ${myControlled.size} 家企业，至少需要控股 2 家才能成立集团。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }

        // 吸收合并
        item {
            SectionCard(title = "吸收合并（同一控制人）") {
                Text("合并方以现金按「市价与每股净资产孰高」买断目标公司除你以外的全部股东，承接其账户余额、员工与房产，目标公司注销。合并方账户需有足够资金。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                Text("合并方（存续）", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    myControlled.forEach { c ->
                        FilterChip(selected = mergeAcquirer == c.id, onClick = { mergeAcquirer = c.id }, label = { Text(c.name) })
                    }
                }
                Text("被合并方（注销）", style = MaterialTheme.typography.bodySmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    myControlled.forEach { c ->
                        FilterChip(selected = mergeTarget == c.id, onClick = { mergeTarget = c.id }, label = { Text(c.name) })
                    }
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        val a = mergeAcquirer; val t = mergeTarget
                        if (a != null && t != null && a != t) vm.mergeCompanies(a, t)
                    },
                    enabled = mergeAcquirer != null && mergeTarget != null && mergeAcquirer != mergeTarget,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("确认吸收合并") }
            }
        }

        if (ui.groups.isEmpty()) {
            item { SectionCard { EmptyHint("还没有任何集团。") } }
        }
        items(ui.groups, key = { it.id }) { g ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium)
                        Text("控制人 ${g.controllerName} · 成员 ${g.companyCount} 家 · 成立第 ${g.createdGameDay ?: "-"} 日", style = MaterialTheme.typography.bodySmall)
                    }
                    if (g.controlledByMe) Pill("我的集团", GoldSoft, Ink)
                }
                Spacer(Modifier.height(6.dp))
                InfoRow("集团资金池合计余额", money(g.totalBalance), Gold)
                InfoRow("本月合计营收", money(g.totalRevenue))
                InfoRow("本月合计利润", money(g.totalMonthlyProfit), if (g.totalMonthlyProfit >= 0) Positive else Negative)
                InfoRow("上月合计税后利润", money(g.totalLastMonthProfit))
                InfoRow("成员总市值", money(g.totalMarketValue))
                Spacer(Modifier.height(6.dp))
                g.companies.forEach { c ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${industryIcon(c.industry)} ${c.name}", fontWeight = FontWeight.SemiBold, color = InkText)
                            Text("余额 ${money(c.balance)} · 本月利润 ${money(c.monthlyProfit)} · 月营收 ${money(c.monthlyRevenue)}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (g.controlledByMe) {
                            TextButton(onClick = { vm.removeFromGroup(g.id, c.id) }) { Text("移出", color = Negative) }
                        }
                    }
                }
                if (g.controlledByMe) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                transferGroup = g
                                fromId = g.companies.firstOrNull()?.id
                                toId = g.companies.getOrNull(1)?.id
                                transferAmount = "500"
                            },
                            enabled = g.companies.size >= 2,
                            modifier = Modifier.weight(1f)
                        ) { Text("资金池划转") }
                        OutlinedButton(onClick = { vm.dissolveGroup(g.id) }, modifier = Modifier.weight(1f)) { Text("解散集团", color = Negative) }
                    }
                    val nonMembers = myControlled.filter { c -> g.companies.none { it.id == c.id } }
                    if (nonMembers.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("纳入其他控股企业", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            nonMembers.forEach { c ->
                                OutlinedButton(onClick = { vm.addToGroup(g.id, c.id) }) { Text("+ ${c.name}") }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showForm) {
        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text("成立集团") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("集团名称（2-30 字）") }, singleLine = true)
                    Spacer(Modifier.height(8.dp))
                    Text("勾选纳入集团的企业（至少 2 家，须均持股 ≥50%）", style = MaterialTheme.typography.bodySmall)
                    myControlled.forEach { c ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = selectedIds.contains(c.id), onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + c.id else selectedIds - c.id
                            })
                            Text("${c.name}（${money(c.balance)}）", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = groupName.trim().length >= 2 && selectedIds.size >= 2,
                    onClick = { vm.formGroup(groupName.trim(), selectedIds.toList()); showForm = false }
                ) { Text("确认成立") }
            },
            dismissButton = { TextButton(onClick = { showForm = false }) { Text("取消") } }
        )
    }

    transferGroup?.let { g ->
        AlertDialog(
            onDismissRequest = { transferGroup = null },
            title = { Text("集团资金池划转 · ${g.name}") },
            text = {
                Column {
                    Text("转出企业", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        g.companies.forEach { c ->
                            FilterChip(selected = fromId == c.id, onClick = { fromId = c.id }, label = { Text(c.name) })
                        }
                    }
                    Text("转入企业", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        g.companies.forEach { c ->
                            FilterChip(selected = toId == c.id, onClick = { toId = c.id }, label = { Text(c.name) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value = transferAmount, onValueChange = { transferAmount = it }, label = { Text("划转金额") }, singleLine = true)
                }
            },
            confirmButton = {
                val amt = transferAmount.toDoubleOrNull()
                val f = fromId; val t = toId
                TextButton(enabled = amt != null && amt > 0 && f != null && t != null && f != t, onClick = {
                    if (amt != null && amt > 0 && f != null && t != null && f != t) vm.groupTransfer(g.id, f, t, amt)
                    transferGroup = null
                }) { Text("确认划转") }
            },
            dismissButton = { TextButton(onClick = { transferGroup = null }) { Text("取消") } }
        )
    }
}

// ===================== 股东会 =====================

@Composable
private fun GovernanceTab(vm: GameViewModel, ui: UiState) {
    val shareholdersCompanies = ui.stocks.filter { (it.myShares ?: 0.0) > 0 }
    var showCreate by remember { mutableStateOf(false) }
    var selCompanyId by remember { mutableStateOf<Long?>(null) }
    var selType by remember { mutableStateOf("DIVIDEND_RATE") }
    var paramValue by remember { mutableStateOf("0.30") }
    var paramText by remember { mutableStateOf("") }
    var showAll by remember { mutableStateOf(false) }

    val visible = ui.proposals.filter { showAll || ui.stocks.any { c -> c.id == it.companyId && (c.myShares ?: 0.0) > 0 } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionCard(title = "股东会") {
                Text("同股同权。任一股东可提案，NPC 股东按自身利益自动投票；赞成票达到总股本 50% 且多于反对票即通过并自动执行；未达门槛的提案在月末自动否决。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showCreate = true
                            selCompanyId = shareholdersCompanies.firstOrNull()?.id
                            selType = "DIVIDEND_RATE"; paramValue = "0.30"; paramText = ""
                        },
                        enabled = shareholdersCompanies.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("发起提案") }
                    OutlinedButton(
                        onClick = { showAll = !showAll; vm.refreshProposals() },
                        enabled = ui.stocks.any { (it.myShares ?: 0.0) > 0 } || showAll,
                        modifier = Modifier.weight(1f)
                    ) { Text(if (showAll) "只看我持股" else "查看全部") }
                }
                if (shareholdersCompanies.isEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("你目前没有持有任何企业股份，无法发起提案。可在「股市」买入或直接创建企业。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }
        if (visible.isEmpty()) {
            item { SectionCard { EmptyHint("暂无相关提案。") } }
        }
        items(visible, key = { it.id }) { p ->
            val isOpen = p.status == "OPEN"
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("#${p.id} ${proposalTypeLabel(p.type)} · ${p.companyName}", style = MaterialTheme.typography.titleSmall, color = Ink)
                        Text("提案人 ${p.proposerName} · 第 ${p.createdGameDay ?: "-"} 日", style = MaterialTheme.typography.bodySmall)
                    }
                    Pill(
                        proposalStatusLabel(p.status),
                        when (p.status) { "PASSED" -> Color(0xFFDFF0E0); "REJECTED" -> Color(0xFFFBE3E3); else -> GoldSoft },
                        when (p.status) { "PASSED" -> Positive; "REJECTED" -> Negative; else -> Ink }
                    )
                }
                Spacer(Modifier.height(4.dp))
                val detail = when (p.type) {
                    "DIVIDEND_RATE" -> "目标分红率 ${pct(p.paramValue ?: 0.0)}"
                    "SHARE_ISSUE" -> "增发 ${fmt(p.paramValue)} 股"
                    "MERGER" -> "吸收合并企业 ID ${p.paramText ?: "-"}"
                    "CHANGE_TYPE" -> "变更为 ${companyTypeLabel(p.paramText)}"
                    "LISTING" -> if (p.paramText == "DELIST") "申请退市" else "申请挂牌上市"
                    else -> ""
                }
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Gold)
                InfoRow("赞成 / 反对 / 总股本", "${fmt(p.votesFor)} / ${fmt(p.votesAgainst)} / ${fmt(p.totalShares)} 股")
                if (isOpen) {
                    LinearProgressIndicator(
                        progress = { ((p.votesFor / maxOf(p.totalShares, 1.0)) * 0.5).coerceIn(0.0, 1.0).toFloat() },
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                        color = Positive, trackColor = Color(0xFFE9E3D5)
                    )
                }
                if (!p.resultMemo.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(p.resultMemo, style = MaterialTheme.typography.bodySmall, color = if (p.status == "PASSED") Positive else Negative)
                }
                if (isOpen && p.canVote) {
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.voteProposal(p.id, true) }, modifier = Modifier.weight(1f)) {
                            Text(if (p.myVoted && p.mySupported == true) "已投赞成（重申）" else "赞成")
                        }
                        OutlinedButton(onClick = { vm.voteProposal(p.id, false) }, modifier = Modifier.weight(1f)) {
                            Text(if (p.myVoted && p.mySupported == false) "已投反对（重申）" else "反对", color = Negative)
                        }
                    }
                }
            }
        }
    }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            title = { Text("发起股东会提案") },
            text = {
                Column(Modifier.heightIn(max = 440.dp).verticalScroll(rememberScrollState())) {
                    Text("选择企业（你持股的）", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        shareholdersCompanies.forEach { c ->
                            FilterChip(selected = selCompanyId == c.id, onClick = { selCompanyId = c.id }, label = { Text("${c.name} ${pct(c.myShareRatio ?: 0.0)}") })
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("提案类型", style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PROPOSAL_TYPES.forEach { (code, label) ->
                            FilterChip(selected = selType == code, onClick = { selType = code }, label = { Text(label) })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    when (selType) {
                        "DIVIDEND_RATE" -> OutlinedTextField(value = paramValue, onValueChange = { paramValue = it }, label = { Text("新分红率（0~1，如 0.3 表示 30%）") }, singleLine = true)
                        "SHARE_ISSUE" -> OutlinedTextField(value = paramValue, onValueChange = { paramValue = it }, label = { Text("增发股数") }, singleLine = true)
                        "MERGER" -> OutlinedTextField(value = paramText, onValueChange = { paramText = it }, label = { Text("被合并企业 ID（数字）") }, singleLine = true)
                        "CHANGE_TYPE" -> {
                            Text("目标企业类型", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                COMPANY_TYPES.forEach { (code, label) ->
                                    FilterChip(selected = paramText == code, onClick = { paramText = code }, label = { Text(label) })
                                }
                            }
                        }
                        "LISTING" -> Text("将通过提案自动切换挂牌/退市状态（股份公司挂牌需支付挂牌费并满足总股本要求）。", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                val cid = selCompanyId
                TextButton(enabled = cid != null, onClick = {
                    if (cid != null) {
                        val pv = when (selType) {
                            "DIVIDEND_RATE", "SHARE_ISSUE" -> paramValue.toDoubleOrNull()
                            else -> null
                        }
                        val pt = when (selType) {
                            "MERGER", "CHANGE_TYPE" -> paramText.trim()
                            else -> null
                        }
                        vm.createProposal(cid, selType, pv, pt)
                    }
                    showCreate = false
                }) { Text("提交提案") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false }) { Text("取消") } }
        )
    }
}