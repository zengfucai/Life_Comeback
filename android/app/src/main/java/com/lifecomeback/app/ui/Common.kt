package com.lifecomeback.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

fun money(v: Double?): String = "¥" + String.format(Locale.US, "%,.2f", v ?: 0.0)

fun pct(v: Double): String = String.format(Locale.US, "%.1f%%", v * 100)

fun industryIcon(industry: String): String = when (industry) {
    "CLOTHING" -> "👕"
    "RESTAURANT" -> "🍜"
    "REAL_ESTATE" -> "🏠"
    "CAR_DEALER" -> "🚗"
    "BUS" -> "🚌"
    "BAR" -> "🍺"
    "CASINO" -> "🎲"
    else -> "🏢"
}

fun txLabel(type: String): String = when (type) {
    "INITIAL_ENDOWMENT" -> "初始资金"
    "WAGE" -> "工资"
    "CONSUME" -> "消费"
    "RENT" -> "房租"
    "TAX" -> "税款"
    "WELFARE" -> "救助金"
    "MEDICAL" -> "医药费"
    "ENTRY_FEE" -> "入场费"
    "GAMBLE_STAKE" -> "下注"
    "GAMBLE_PAYOUT" -> "赌场赔付"
    "PROPERTY_PURCHASE" -> "购房款"
    "CAR_PURCHASE" -> "购车款"
    "COMPANY_REGISTER_FEE" -> "注册手续费"
    "CAPITAL_INJECT" -> "注资"
    "COMPANY_SALE" -> "企业收购款"
    "OPERATING_FEE" -> "经营费"
    "CASINO_FORCED_SALE" -> "赌场变卖"
    "DIVIDEND" -> "现金分红"
    "PERSONAL_TAX" -> "个人所得税"
    "PROPERTY_TAX" -> "房产持有税"
    "RETAINED_TAX" -> "未分配利润税"
    "SHARE_ISSUE" -> "增发认购款"
    "SHARE_TRADE" -> "股权转让款"
    "LISTING_FEE" -> "挂牌费"
    "GROUP_POOL" -> "集团资金划转"
    "MERGER_BUYOUT" -> "合并买断款"
    else -> type
}

fun proposalStatusLabel(status: String): String = when (status) {
    "PASSED" -> "已通过"
    "REJECTED" -> "被否决"
    "OPEN" -> "表决中"
    else -> status
}

fun proposalTypeLabel(type: String): String = when (type) {
    "DIVIDEND_RATE" -> "调整分红率"
    "SHARE_ISSUE" -> "增发股份"
    "MERGER" -> "吸收合并"
    "CHANGE_TYPE" -> "变更企业类型"
    "LISTING" -> "挂牌/退市"
    else -> type
}

fun companyTypeLabel(type: String?): String = when (type) {
    "LIMITED" -> "有限公司"
    "UNLIMITED" -> "无限公司"
    "JOINT_STOCK" -> "股份公司"
    else -> type ?: "-"
}

@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Paper)
            .padding(16.dp)
    ) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Ink)
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}

@Composable
fun InfoRow(label: String, value: String, valueColor: Color = InkText) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = valueColor)
    }
}

@Composable
fun Pill(text: String, bg: Color = GoldSoft, fg: Color = Ink) {
    Text(
        text,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 3.dp),
        color = fg,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold
    )
}

@Composable
fun EmptyHint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp))
}

fun statusLabelColor(outcome: String): Pair<Color, String> = when (outcome) {
    "WIN" -> Positive to "赢"
    "HOUSE_TRIPLE" -> Negative to "豹子·庄家通吃"
    else -> Negative to "输"
}