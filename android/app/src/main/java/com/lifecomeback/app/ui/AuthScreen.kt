package com.lifecomeback.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import android.app.Activity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AuthScreen(vm: GameViewModel) {
    var isRegister by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var serverUrl by remember { mutableStateOf(vm.repo.serverUrl) }
    // 登录页为浅色背景：状态栏图标改为深色，避免白图标看不见
    val view = LocalView.current
    SideEffect {
        val w = (view.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(w, view).isAppearanceLightStatusBars = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Cream)
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(48.dp))
        Text("LIFE", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Ink, letterSpacing = 6.sp)
        Text("COMEBACK", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Gold, letterSpacing = 6.sp)
        Spacer(Modifier.height(8.dp))
        Text("多人在线文字社会经济模拟", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(32.dp))

        SectionCard {
            Text(if (isRegister) "创建新居民" else "居民登录", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(14.dp))

            OutlinedTextField(
                value = serverUrl, onValueChange = { serverUrl = it },
                label = { Text("服务器地址") },
                supportingText = { Text("模拟器填 http://10.0.2.2:8080/，真机填电脑局域网 IP", fontSize = 11.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = username, onValueChange = { username = it },
                label = { Text("用户名") },
                supportingText = { Text("3-20 位字母 / 数字 / 下划线", fontSize = 11.sp) },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = password, onValueChange = { password = it },
                label = { Text("密码") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (isRegister) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = displayName, onValueChange = { displayName = it },
                    label = { Text("昵称（可选）") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(Modifier.height(18.dp))
            Button(
                onClick = {
                    vm.repo.serverUrl = serverUrl.trim()
                    if (isRegister) vm.register(username.trim(), password, displayName.trim())
                    else vm.login(username.trim(), password)
                },
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = androidx.compose.ui.graphics.Color.White),
                enabled = username.isNotBlank() && password.isNotBlank()
            ) {
                Text(if (isRegister) "注册并领取初始资金" else "进入世界", fontSize = 16.sp, color = androidx.compose.ui.graphics.Color.White)
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { isRegister = !isRegister }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (isRegister) "已有账号？去登录" else "还没有账号？创建一个")
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            "规则提示：五维生活需求每月重算，未满足将损失血量并产生医药费；\n工资、消费、房租、税收全部在统一账本中流转，货币总量永久守恒。",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 8.dp)
        )
    }
}