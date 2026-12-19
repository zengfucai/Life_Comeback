package com.lifecomeback.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifecomeback.app.data.CompanyView
import com.lifecomeback.app.data.HoldingView
import com.lifecomeback.app.data.LedgerView
import com.lifecomeback.app.data.NeedView

@Composable
fun MeScreen(vm: GameViewModel, ui: UiState) {
    val me = ui.me ?: return
    var prefDialogNeed by remember { mutableStateOf<NeedView?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Cream),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- 角色总览 ----------
        item {
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Ink),
                        contentAlignment = Alignment.Center
                    ) { Text(me.displayName.take(1), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(me.displayName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("@${me.username}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("第${me.month}月 第${me.dayOfMonth}日 · ${me.gameDate}", style = MaterialTheme.typography.bodySmall, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(me.balance), color = Gold, fontSize = 22.sp, fontWeight = FontWeight.Black)
                        Text("可用资金", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("总财富（现金 + 房产 + 持股市值）", money(me.wealth ?: me.balance), Gold)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (me.entrepreneur) Pill("企业家", GoldSoft, Ink) else Pill("打工人", Color(0xFFE3ECF2), Ink)
                    if (me.ownsCar) Pill("有车族", Color(0xFFDFF0E0), Positive)
                    Pill("本月收入 ${money(me.monthlyIncome)}", Color(0xFFEFE9DB), Ink)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("生命值", style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(52.dp))
                    LinearProgressIndicator(
                        progress = { me.health / 100f },
                        modifier = Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(50)),
                        color = when {
                            me.health >= 80 -> Positive
                            me.health >= 40 -> Gold
                            else -> Negative
                        },
                        trackColor = Color(0xFFE9E3D5)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("${me.health}/100", fontWeight = FontWeight.Bold, color = if (me.health < 40) Negative else InkText)
                }
                if (me.entrepreneur) {
                    Spacer(Modifier.height(8.dp))
                    Text("企业家消费要求：必须拥有自有住房、自有汽车，精神文明消费必须前往赌场。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }

        // ---------- 五维需求 ----------
        item {
            SectionCard(title = "五大生活需求 · 每月重算") {
                Text("每项占血条的 20%，当月未满足将扣 20 血并产生医药费；每日由系统自动消费。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(6.dp))
                me.needs.forEach { need ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(need.label, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = InkText)
                                Spacer(Modifier.width(6.dp))
                                if (need.satisfiedThisMonth) Pill("本月已满足", Color(0xFFDFF0E0), Positive)
                                else Pill("本月未满足", Color(0xFFFBE3E3), Negative)
                            }
                            Spacer(Modifier.height(2.dp))
                            val detail = when {
                                need.venueName != null -> "最近：${need.venueName} · 支付 ${money(need.lastPaid)}"
                                else -> "尚未产生消费记录"
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (need.preferredCompanyName != null) {
                                Text("偏好商家：${need.preferredCompanyName}", style = MaterialTheme.typography.bodySmall, color = Gold)
                            }
                        }
                        if (need.type != "HOUSING") {
                            TextButton(onClick = { prefDialogNeed = need }) { Text("设场所") }
                        }
                    }
                    HorizontalDivider(color = Divider)
                }
            }
        }

        // ---------- 工作 ----------
        item {
            SectionCard(title = "我的工作") {
                val emp = me.employment
                if (emp == null) {
                    Text("当前无业。切换到「商业」页选择一家企业应聘，开启自动工作后下线也会持续发工资。", style = MaterialTheme.typography.bodySmall)
                } else {
                    InfoRow("就职企业", "${emp.companyName}（${emp.industryLabel}）")
                    InfoRow("日薪", money(emp.dailySalary), Gold)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("自动工作", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.width(8.dp))
                            Switch(checked = emp.autoWork, onCheckedChange = { vm.setAutoWork(it) })
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!emp.autoWork) {
                                Button(onClick = { vm.workNow() }, enabled = !emp.workedToday) {
                                    Text(if (emp.workedToday) "今日已打卡" else "上班打卡")
                                }
                            }
                            OutlinedButton(onClick = { vm.quitJob() }) { Text("辞职") }
                        }
                    }
                }
            }
        }

        // ---------- 住房与汽车 ----------
        item {
            SectionCard(title = "住房与出行") {
                val h = me.housing
                if (h == null) {
                    Text("暂无住房。系统会自动为你租入最便宜的房源；也可到「房产」页购房或选租。", style = MaterialTheme.typography.bodySmall)
                } else {
                    InfoRow("当前住房", h.name)
                    InfoRow("状态", h.statusLabel)
                    InfoRow("月租", money(h.monthlyRent))
                    InfoRow("日租", money(h.dailyRent))
                    if (h.status == "RENTED") {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { vm.leaveRental() }) { Text("退租") }
                    }
                }
                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = Divider)
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text(if (me.ownsCar) "已拥有汽车，出行需求免费满足" else "尚未购车，当前通过公交出行满足", style = MaterialTheme.typography.bodyMedium)
                        Text("日常消费" + if (me.ownsCar) "免交通费" else "乘坐公交", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!me.ownsCar) Button(onClick = { vm.buyCar() }) { Text("购买汽车") }
                }
            }
        }

        // ---------- 我的企业 ----------
        if (me.companies.isNotEmpty()) {
            item {
                SectionCard(title = "我的企业（${me.companies.size}）") {
                    me.companies.forEach { c ->
                        CompanyMiniRow(c)
                        Spacer(Modifier.height(6.dp))
                    }
                    Text("到「商业」页管理定价、招聘、注资与转让。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }

        // ---------- 我的持股 ----------
        if (me.holdings.isNotEmpty()) {
            item {
                SectionCard(title = "我的持股（${me.holdings.size}）") {
                    me.holdings.forEach { h ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("${industryIcon(h.industry)} ${h.companyName}", fontWeight = FontWeight.SemiBold, color = InkText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${h.companyTypeLabel ?: "-"} · ${if (h.listed) "已上市" else "未上市"} · 持股 ${String.format(java.util.Locale.US, "%.2f", h.shares)} 股（${pct(h.ratio)}）", style = MaterialTheme.typography.bodySmall)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(money(h.marketValue), fontWeight = FontWeight.Bold, color = Gold)
                                Text("股价 ${money(h.sharePrice)}${if (h.controlling) " · 控股" else ""}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    Text("到「商业 → 股市」可买入/卖出股份。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }

        // ---------- 最近账本 ----------
        item {
            SectionCard(title = "我的资金流水") {
                if (me.recentLedger.isEmpty()) EmptyHint("暂无流水")
                else me.recentLedger.take(15).forEach { l -> LedgerRow(l) }
            }
        }
    }

    // 消费场所选择弹窗
    prefDialogNeed?.let { need ->
        val eligible = ui.companies.filter { c ->
            when (need.type) {
                "CLOTHING" -> c.industry == "CLOTHING"
                "FOOD" -> c.industry == "RESTAURANT"
                "TRANSPORT" -> c.industry == "BUS"
                "SPIRITUAL" -> if (me.entrepreneur) c.industry == "CASINO" else (c.industry == "BAR" || c.industry == "CASINO")
                else -> false
            }
        }
        AlertDialog(
            onDismissRequest = { prefDialogNeed = null },
            title = { Text("设置【${need.label}】消费场所") },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    item {
                        ListItem(
                            headlineContent = { Text("自动选择（推荐）") },
                            supportingContent = { Text("系统每天自动挑选价格最低且可接待的商家") },
                            modifier = Modifier.clickable {
                                vm.setConsumption(need.type, null)
                                prefDialogNeed = null
                            }
                        )
                    }
                    items(eligible) { c ->
                        ListItem(
                            headlineContent = { Text("${industryIcon(c.industry)} ${c.name}") },
                            supportingContent = { Text("单价 ${money(c.price)} · 在职 ${c.employeeCount}/${c.maxEmployees} · 今日余量 ${c.dailyCapacityLeft?.toInt() ?: 0}") },
                            modifier = Modifier.clickable {
                                vm.setConsumption(need.type, c.id)
                                prefDialogNeed = null
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { prefDialogNeed = null }) { Text("取消") }
            }
        )
    }
}

@Composable
fun CompanyMiniRow(c: CompanyView) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0xFFF7F3EA)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(industryIcon(c.industry), fontSize = 22.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, fontWeight = FontWeight.SemiBold, color = InkText)
            Text("${c.industryLabel} · 单价 ${money(c.price)} · 日薪 ${money(c.dailySalary)}", style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money(c.balance), color = Gold, fontWeight = FontWeight.Bold)
            Text("员工 ${c.employeeCount}/${c.maxEmployees}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun LedgerRow(l: LedgerView) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(l.memo ?: txLabel(l.type), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("第${l.gameDay ?: "-"}日 · ${txLabel(l.type)} · ${l.fromName ?: "?"} → ${l.toName ?: "?"}", style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        when (l.direction) {
            "IN" -> Text("+${money(l.amount)}", color = Positive, fontWeight = FontWeight.Bold)
            "OUT" -> Text("-${money(l.amount)}", color = Negative, fontWeight = FontWeight.Bold)
            else -> Text(money(l.amount), color = Ink, fontWeight = FontWeight.Bold)
        }
    }
}