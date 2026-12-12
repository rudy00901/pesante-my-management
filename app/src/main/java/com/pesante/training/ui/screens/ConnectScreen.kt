package com.pesante.training.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.AppViewModel
import com.pesante.training.Conn
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.theme.LocalP

/** 서버 연결 화면: 서버 주소 입력 → 비밀번호 로그인(처음이면 정하기). 서버에 닿지 않을 때 안내 */
@Composable
fun ConnectScreen(vm: AppViewModel, conn: Conn, busy: Boolean) {
    val p = LocalP.current
    Box(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), contentAlignment = Alignment.Center) {
        PCard(Modifier.widthIn(max = 420.dp)) {
            Text("PESANTE", fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when (conn) {
                    Conn.Checking -> {
                        Text("서버에 연결하는 중…", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Sub(vm.api.baseUrl)
                    }
                    Conn.NeedServer -> ServerForm(vm)
                    is Conn.NeedLogin -> LoginForm(vm, conn.hasPassword, busy)
                    is Conn.Offline -> {
                        Text("서버에 연결할 수 없습니다", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Sub(conn.message)
                        Sub("서버 주소: ${vm.api.baseUrl}", color = p.muted)
                        Button({ vm.check() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("다시 시도") }
                        OutlinedButton({ vm.changeServer() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("서버 주소 바꾸기") }
                    }
                    Conn.Ready -> Unit
                }
            }
        }
    }
}

@Composable
private fun ServerForm(vm: AppViewModel) {
    var url by remember { mutableStateOf(vm.api.baseUrl.ifEmpty { "http://" }) }
    Text("서버 연결", fontWeight = FontWeight.Bold, fontSize = 20.sp)
    Sub("기록은 PC의 운동 기록 서버에 저장됩니다. PC 서버 창에 나온 주소를 입력하세요.")
    OutlinedTextField(
        url, { url = it.trim() }, label = { Text("서버 주소") }, placeholder = { Text("http://192.168.0.10:3100") },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
    )
    Sub("기본 주소: ${com.pesante.training.data.ServerApi.DEFAULT_SERVER} (비우고 연결하면 기본 주소)", color = LocalP.current.muted, size = 12.sp)
    Button(
        { vm.setServer(if (url.removePrefix("http://").removePrefix("https://").isBlank()) "" else url) },
        Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp),
    ) { Text("연결", fontWeight = FontWeight.Bold) }
}

@Composable
private fun LoginForm(vm: AppViewModel, hasPassword: Boolean, busy: Boolean) {
    var pw by remember { mutableStateOf("") }
    var pw2 by remember { mutableStateOf("") }
    val setup = !hasPassword
    Text(if (setup) "비밀번호 정하기" else "로그인", fontWeight = FontWeight.Bold, fontSize = 20.sp)
    Sub(if (setup) "처음 한 번만 정합니다. 이 비밀번호로 휴대폰 앱과 PC 웹 화면에서 기록을 엽니다." else "서버 비밀번호를 입력해 주세요.")
    OutlinedTextField(
        pw, { pw = it }, label = { Text(if (setup) "비밀번호 (8자 이상)" else "비밀번호") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    if (setup) OutlinedTextField(
        pw2, { pw2 = it }, label = { Text("비밀번호 확인") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    Button(
        {
            when {
                pw.isEmpty() -> vm.say("비밀번호를 입력해 주세요.")
                setup && pw.length < 8 -> vm.say("비밀번호는 8자 이상으로 정해 주세요.")
                setup && pw != pw2 -> vm.say("비밀번호 확인이 다릅니다.")
                else -> vm.login(pw, setup)
            }
        },
        Modifier.fillMaxWidth().heightIn(min = 48.dp), enabled = !busy, shape = RoundedCornerShape(12.dp),
    ) { Text(if (setup) "시작하기" else "들어가기", fontWeight = FontWeight.Bold) }
    OutlinedButton({ vm.changeServer() }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("서버 주소 바꾸기 (${vm.api.baseUrl})", maxLines = 1) }
}
