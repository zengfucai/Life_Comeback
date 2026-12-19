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
fun PropertyScreen(vm: GameViewModel, ui: UiState) {
    var filter by remember { mutableStateOf("FOR_SALE") }
    val me = ui.me

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Cream),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 我的住房
        item {
            SectionCard(title = "我的居住状况") {
                val h = me?.housing
                if (h == null) {
                    Text("尚未居住在任何房屋。未配置住房时，系统每天会自动为你租入最便宜的可租房源并支付房租。", style = MaterialTheme.typography.bodySmall)
                } else {
                    InfoRow("房产", h.name)
                    InfoRow("状态", h.statusLabel, if (h.status == "OWNER_OCCUPIED") Positive else InkText)
                    InfoRow("日租金", money(h.dailyRent))
                    if (h.status == "RENTED") {
                        Spacer(Modifier.height(6.dp))
                        OutlinedButton(onClick = { vm.leaveRental() }) { Text("退租") }
                    }
                }
                if (me?.entrepreneur == true) {
                    Spacer(Modifier.height(6.dp))
                    Text("企业家身份要求必须拥有自有住房（自住），否则每月「住」需求不满足。", style = MaterialTheme.typography.bodySmall, color = Gold)
                }
            }
        }

        // 筛选
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "FOR_SALE", onClick = { filter = "FOR_SALE" }, label = { Text("待售房源") }, modifier = Modifier.weight(1f))
                FilterChip(selected = filter == "FOR_RENT", onClick = { filter = "FOR_RENT" }, label = { Text("待租房源") }, modifier = Modifier.weight(1f))
            }
        }

        val list = ui.properties.filter { it.status == filter }
        if (list.isEmpty()) {
            item { SectionCard { EmptyHint("暂无该类房源") } }
        }
        items(list, key = { it.id }) { p ->
            SectionCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🏠", fontSize = 24.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleMedium)
                        Text("开发商：${p.companyName}" + if (p.ownerName != null) " · 房东：${p.ownerName}" else "", style = MaterialTheme.typography.bodySmall)
                    }
                    Pill(p.statusLabel, if (p.status == "FOR_SALE") GoldSoft else Color(0xFFE3ECF2), Ink)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text("售价", style = MaterialTheme.typography.bodySmall)
                        Text(money(p.price), fontWeight = FontWeight.Bold, color = Gold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("月租", style = MaterialTheme.typography.bodySmall)
                        Text(money(p.monthlyRent), fontWeight = FontWeight.Bold, color = InkText)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("日租（按 30 天）", style = MaterialTheme.typography.bodySmall)
                        Text(money(p.dailyRent), fontWeight = FontWeight.Bold, color = InkText)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (filter == "FOR_SALE") {
                    Button(onClick = { vm.buyProperty(p.id) }, modifier = Modifier.fillMaxWidth()) { Text("购买（${money(p.price)}）") }
                } else {
                    Button(onClick = { vm.rentProperty(p.id) }, modifier = Modifier.fillMaxWidth()) { Text("租住（每日 ${money(p.dailyRent)}）") }
                }
            }
        }
    }
}