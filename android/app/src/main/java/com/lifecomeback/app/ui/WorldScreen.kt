package com.lifecomeback.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun WorldScreen(vm: GameViewModel, ui: UiState) {
    val w = ui.world
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Cream),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionCard(title = "世界概况") {
                if (w == null) {
                    EmptyHint("正在加载世界状态…")
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("游戏日 第 ${w.gameDay} 天", style = MaterialTheme.typography.headlineSmall)
                            Text("${w.gameDate} · 第 ${w.month} 月 第 ${w.dayOfMonth} 日 · ${w.tickSeconds} 秒 / 天", style = MaterialTheme.typography.bodySmall)
                        }
                        if (w.moneyConserved) Pill("货币守恒 ✓", Color(0xFFDFF0E0), Positive)
                        else Pill("货币校验异常", Color(0xFFFBE3E3), Negative)
                    }
                    Spacer(Modifier.height(10.dp))
                    InfoRow("世界货币总量", money(w.totalMoney), Gold)
                    InfoRow("开服初始总量", money(w.initialTotalMoney))
                    InfoRow("政府财政余额", money(w.governmentBalance), Ink)
                    InfoRow("财富集中度（基尼系数，含房产/股票）", String.format("%.4f", w.gini))
                    InfoRow("企业所得税率（按基尼动态）", pct(w.taxRate), if (w.taxRate > 0.15) Negative else InkText)
                    InfoRow("NPC / 玩家", "${w.npcCount} 人 / ${w.playerCount} 人")
                    InfoRow("在营企业 / 全部企业", "${w.activeCompanyCount} / ${w.companyCount}")
                    InfoRow("待售 / 待租房源", "${w.propertiesForSale} / ${w.propertiesForRent}")
                    if (!w.lastTickSummary.isNullOrBlank()) {
                        Spacer(Modifier.height(8.dp))
                        Text("最近结算：${w.lastTickSummary}", style = MaterialTheme.typography.bodySmall)
                    }
                    ui.wsStatus?.let {
                        Spacer(Modifier.height(4.dp))
                        Text("实时推送：$it", style = MaterialTheme.typography.bodySmall, color = Gold)
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = { vm.manualTick() }, modifier = Modifier.fillMaxWidth()) {
                        Text("推进一个游戏日（开发调试）")
                    }
                }
            }
        }

        if (ui.leaderboard.isNotEmpty()) {
            item { Text("财富排行榜", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(ui.leaderboard, key = { it.accountId }) { e ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(Paper, MaterialTheme.shapes.medium).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "${e.rank}",
                        fontWeight = FontWeight.Black,
                        fontSize = 18.sp,
                        color = when (e.rank) { 1 -> Gold; 2 -> Color(0xFF8E9AAF); 3 -> Color(0xFFB07D4F); else -> Muted },
                        modifier = Modifier.width(32.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(e.name, fontWeight = FontWeight.SemiBold, color = InkText)
                        Text((if (e.type == "PLAYER") "玩家" else "NPC") + " · 企业 ${e.companyCount} 家 · 现金 ${money(e.balance)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(money(e.wealth ?: e.balance), fontWeight = FontWeight.Bold, color = Gold)
                }
            }
        }

        if (ui.globalLedger.isNotEmpty()) {
            item { Text("世界资金流水（最近 50 笔）", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(horizontal = 4.dp)) }
            item {
                SectionCard {
                    ui.globalLedger.forEach { l -> LedgerRow(l) }
                }
            }
        }
    }
}