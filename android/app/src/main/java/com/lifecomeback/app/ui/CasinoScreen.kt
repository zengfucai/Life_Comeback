package com.lifecomeback.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lifecomeback.app.data.CasinoBetView
import com.lifecomeback.app.data.CompanyView

@Composable
fun CasinoScreen(vm: GameViewModel, ui: UiState) {
    val casinos = ui.companies.filter { it.industry == "CASINO" }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    val selected: CompanyView? = casinos.firstOrNull { it.id == selectedId } ?: casinos.firstOrNull()
    var chips by remember { mutableStateOf(1) }
    var leverage by remember { mutableStateOf(1) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Cream),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            SectionCard(title = "骰子押大小") {
                Text("3 颗骰子：3-10 为小，11-18 为大，开出豹子（三颗相同）庄家通吃。每天首次进入需缴入场费，下注额 = 筹码面额 × 筹码数 × 杠杆。赌场赔不起时将被强制变卖并转让所有权。", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (casinos.isEmpty()) {
            item { SectionCard { EmptyHint("当前没有营业中的赌场") } }
        } else {
            item {
                Text("选择赌场", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(horizontal = 4.dp))
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    casinos.forEach { c ->
                        FilterChip(selected = selected?.id == c.id, onClick = { selectedId = c.id }, label = { Text(c.name) })
                    }
                }
            }
            selected?.let { casino ->
                item {
                    SectionCard(title = "🎲 ${casino.name}") {
                        InfoRow("老板", casino.ownerName ?: "-")
                        InfoRow("入场费（每日首次）", money(casino.price), Gold)
                        InfoRow("筹码面额", money(casino.chipDenomination ?: 100.0))
                        InfoRow("赌场余额", money(casino.balance))
                        Spacer(Modifier.height(10.dp))
                        Text("筹码数量", style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { if (chips > 1) chips-- }) { Text("-") }
                            Text("$chips", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            OutlinedButton(onClick = { if (chips < 100) chips++ }) { Text("+") }
                            Spacer(Modifier.weight(1f))
                            Text("下注额 ${money((casino.chipDenomination ?: 100.0) * chips * leverage)}", color = Gold, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("杠杆倍数（最高 5 倍）", style = MaterialTheme.typography.bodySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            (1..5).forEach { l ->
                                FilterChip(selected = leverage == l, onClick = { leverage = l }, label = { Text("${l}x") })
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { vm.bet(casino.id, chips, leverage, "BIG") },
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) { Text("押 大（11-18）", fontSize = 16.sp) }
                            Button(
                                onClick = { vm.bet(casino.id, chips, leverage, "SMALL") },
                                modifier = Modifier.weight(1f).height(52.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Gold)
                            ) { Text("押 小（3-10）", fontSize = 16.sp) }
                        }
                    }
                }
            }
        }

        ui.lastBet?.let { bet ->
            item { BetResultCard(bet) }
        }

        val myBets = ui.me?.recentBets.orEmpty()
        if (myBets.isNotEmpty()) {
            item { Text("我的下注记录", style = MaterialTheme.typography.titleMedium, color = Ink, modifier = Modifier.padding(horizontal = 4.dp)) }
            items(myBets.take(15), key = { it.id }) { bet -> BetHistoryRow(bet) }
        }
    }
}

@Composable
private fun BetResultCard(bet: CasinoBetView) {
    val (color, label) = statusLabelColor(bet.outcome)
    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (bet.outcome == "WIN") "🎉" else "💸",
                fontSize = 26.sp
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("本轮结果：$label", fontWeight = FontWeight.Bold, color = color, fontSize = 16.sp)
                Text("骰子 ${bet.dice1} + ${bet.dice2} + ${bet.dice3} = ${bet.diceTotal} · 押${if (bet.prediction == "BIG") "大" else "小"} · ${bet.leverage}x 杠杆", style = MaterialTheme.typography.bodySmall)
                Text("下注 ${money(bet.stake)} → 获得 ${money(bet.payout)}", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun BetHistoryRow(bet: CasinoBetView) {
    val (color, label) = statusLabelColor(bet.outcome)
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Paper).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("${bet.casinoName ?: "赌场"} · 押${if (bet.prediction == "BIG") "大" else "小"} ${bet.leverage}x", style = MaterialTheme.typography.bodyMedium)
            Text("骰子 ${bet.dice1}+${bet.dice2}+${bet.dice3}=${bet.diceTotal} · 第${bet.gameDay ?: "-"}日", style = MaterialTheme.typography.bodySmall)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(label, color = color, fontWeight = FontWeight.Bold)
            Text("下注 ${money(bet.stake)} / 赔付 ${money(bet.payout)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}