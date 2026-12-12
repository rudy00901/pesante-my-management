package com.pesante.training.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pesante.training.AppViewModel
import com.pesante.training.data.BackupFile
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.SectionTitle
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.theme.LocalP
import com.pesante.training.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(vm: AppViewModel, theme: ThemeMode, onTheme: (ThemeMode) -> Unit, counts: Pair<Int, Int>) {
    val p = LocalP.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<Pair<BackupFile, String>?>(null) }

    // 백업 파일 만들기: 저장할 곳(다운로드 폴더, 구글 드라이브 등)을 고르면 JSON을 씀
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val text = vm.repo.exportJson()
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } }
                vm.say("백업 파일을 저장했습니다.")
            } catch (e: Exception) { vm.say("백업하지 못했습니다: ${e.message}") }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = try {
                withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }
            } catch (e: Exception) { null }
            if (text == null) { vm.say("파일을 열 수 없습니다."); return@launch }
            pending = vm.parseBackup(text)?.let { it to text }
        }
    }

    androidx.compose.foundation.layout.Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState())) {
        SectionTitle("화면 모드")
        PCard {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = theme == m, onClick = { onTheme(m) },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                    ) { Text(m.label) }
                }
            }
        }

        SectionTitle("서버")
        PCard {
            Sub("기록은 PC의 운동 기록 서버에 저장됩니다. PC 브라우저에서 같은 주소로 열면 웹 화면에서도 보고 고칠 수 있습니다.")
            Spacer(Modifier.height(8.dp))
            Text(vm.api.baseUrl, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ vm.run({ vm.repo.refresh() }) { vm.say("새로 받아 왔습니다.") } }, Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("새로고침") }
                OutlinedButton({ vm.changeServer() }, Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("주소 바꾸기") }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton({ vm.logout() }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("로그아웃") }
        }

        SectionTitle("백업")
        PCard {
            Sub("서버(PC)에는 매일 자동으로 data/backups/에 백업됩니다. 따로 보관하려면 백업 파일을 만들어 두세요.")
            Spacer(Modifier.height(12.dp))
            Sub("지금 기록: 3대 측정 ${counts.first}개 · 훈련 ${counts.second}개", color = p.muted)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ exporter.launch("training-backup-${LocalDate.now()}.json") }, Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("⬇ 백업 만들기") }
                OutlinedButton({ importer.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.weight(1f).heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("⬆ 되돌리기") }
            }
        }

        SectionTitle("정보")
        PCard {
            Sub("PESANTE 내 운동 기록 1.1")
            Sub("1RM 환산: Wmax = W0 × (1 + 0.025 × n) — PESANTE 회원 관리와 같은 공식", color = p.muted)
        }
        Spacer(Modifier.height(32.dp))
    }

    pending?.let { (f, text) ->
        ConfirmDialog(
            "백업 파일로 되돌릴까요?",
            "지금 기록은 모두 지워지고 파일 내용(측정 기록 ${f.records.size}개, 훈련 ${f.workouts.size}개)으로 바뀝니다.",
            "되돌리기",
            onDismiss = { pending = null },
            okColor = p.danger,
        ) {
            vm.run({ vm.repo.importBackup(text) }) { vm.say("되돌렸습니다. (측정 ${f.records.size}개, 훈련 ${f.workouts.size}개)") }
        }
    }
}
