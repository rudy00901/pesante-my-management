package com.pesante.training.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.AppViewModel
import com.pesante.training.domain.Lift
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.bestE1rmFromWorkouts
import com.pesante.training.domain.fmtKg
import com.pesante.training.domain.fmtNum
import com.pesante.training.domain.liftSummary
import com.pesante.training.domain.prMarks
import com.pesante.training.domain.repWeight
import com.pesante.training.domain.round1
import com.pesante.training.domain.totalOf
import com.pesante.training.ui.components.BigValue
import com.pesante.training.ui.components.DateField
import com.pesante.training.ui.components.Dot
import com.pesante.training.ui.components.LineChart
import com.pesante.training.ui.components.ListRow
import com.pesante.training.ui.components.NumField
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.SectionTitle
import com.pesante.training.ui.components.Series
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.components.toDoubleOrNullSafe
import com.pesante.training.ui.components.toInput
import com.pesante.training.ui.theme.LocalP

private val REP_ROWS = listOf(1, 2, 3, 5, 8, 10, 12, 15)
private enum class ChartTab(val label: String) { ALL("3대 전체"), SQUAT("스쿼트"), BENCH("벤치"), DEADLIFT("데드"), TOTAL("합계"), BW("체중") }

@Composable
fun LiftsScreen(vm: AppViewModel, records: List<LiftRecordData>, workouts: List<WorkoutData>, addRequest: Int) {
    val p = LocalP.current
    val sum = liftSummary(records)
    val est = bestE1rmFromWorkouts(workouts.reversed())
    val marks = prMarks(records)
    val base = Lift.entries.associateWith { l -> maxOf(sum[l].best ?: 0.0, est[l]?.value ?: 0.0).takeIf { it > 0 } }

    var single by remember { mutableStateOf<Lift?>(null) }
    var editing by remember { mutableStateOf<LiftRecordData?>(null) }
    // 위쪽 '+ 측정 기록' 버튼: 누를 때마다 addRequest가 1씩 늘어남 (화면에 들어올 때 열리지 않게 지금 값부터)
    var handled by rememberSaveable { mutableIntStateOf(addRequest) }
    var tab by rememberSaveable { mutableStateOf(ChartTab.ALL) }

    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            Sub("칸을 누르면 그 종목 무게만 바로 기록합니다. ▲▼는 지난 측정 대비.", modifier = Modifier.padding(top = 12.dp, bottom = 10.dp))
            LiftTiles(sum) { single = it }
            Spacer(Modifier.height(8.dp))
            TotalCard(sum)

            SectionTitle("훈련 기반 추정 1RM") { Sub("훈련 일지의 3대 종목 세트") }
            PCard(padding = 0.dp) {
                Lift.entries.forEachIndexed { i, l ->
                    val e = est[l]
                    val over = e != null && sum[l].best != null && e.value > sum[l].best!!
                    ListRow(divider = i > 0) {
                        Dot(p.lift(l), 10.dp)
                        Column(Modifier.weight(1f)) {
                            Text(l.label, fontWeight = FontWeight.SemiBold)
                            Sub(if (e != null) "${fmtNum(e.kg)}kg × ${e.reps}회 · ${fmtDate(e.date)}" else "훈련 일지에 기록이 없습니다")
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            BigValue(e?.value, size = 20.sp)
                            if (over) Text("최고 기록보다 높음", color = p.good, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            Sub("추정 1RM = 무게 × (1 + 0.025 × 횟수). 1회는 그 무게 그대로.", color = p.muted, size = 12.sp, modifier = Modifier.padding(top = 6.dp))

            SectionTitle("횟수별 중량표") { Sub("최고 기록·추정 1RM 중 높은 값") }
            PCard(padding = 0.dp) {
                TableRow(listOf("횟수") + Lift.entries.map { it.short }, header = true)
                REP_ROWS.forEach { n ->
                    HorizontalDivider(color = p.border)
                    TableRow(listOf("${n}회") + Lift.entries.map { fmtNum(repWeight(base[it], n)) })
                }
            }
            Sub("n회 중량 = 1RM ÷ (1 + 0.025 × n), 2.5kg 단위 내림 (PESANTE 회원 관리와 같은 공식)", color = p.muted, size = 12.sp, modifier = Modifier.padding(top = 6.dp))

            SectionTitle("기록 추이")
            PCard {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ChartTab.entries.forEach { t ->
                        FilterChip(
                            selected = tab == t, onClick = { tab = t }, label = { Text(t.label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = p.primary, selectedLabelColor = p.onPrimary),
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                val labels = records.map { it.date }
                val series = when (tab) {
                    ChartTab.ALL -> Lift.entries.map { l -> Series(l.short, p.lift(l), records.map { it.value(l) }) }
                    ChartTab.SQUAT -> listOf(Series("스쿼트", p.lift(Lift.SQUAT), records.map { it.squat }))
                    ChartTab.BENCH -> listOf(Series("벤치", p.lift(Lift.BENCH), records.map { it.bench }))
                    ChartTab.DEADLIFT -> listOf(Series("데드", p.lift(Lift.DEADLIFT), records.map { it.deadlift }))
                    ChartTab.TOTAL -> listOf(Series("3대 합계", p.series1, records.map { totalOf(it) }))
                    ChartTab.BW -> listOf(Series("체중", p.muted, records.map { it.bodyweight }))
                }
                LineChart(labels, series)
            }

            SectionTitle("측정 히스토리") { Sub("눌러서 수정") }
            if (records.isEmpty()) {
                PCard { Sub("아직 측정 기록이 없습니다.\n위 칸이나 오른쪽 위 + 로 시작하세요.", color = p.muted, modifier = Modifier.padding(vertical = 12.dp)) }
            } else {
                PCard(padding = 0.dp) {
                    TableRow(listOf("날짜", "스쿼트", "벤치", "데드", "합계", "체중"), header = true, firstWeight = 1.6f)
                    records.reversed().forEach { r ->
                        HorizontalDivider(color = p.border)
                        Column(Modifier.clickable { editing = r }) {
                            TableRow(
                                listOf(fmtDate(r.date).substring(2)) + Lift.entries.map { l -> fmtNum(r.value(l)) + if ((r.id to l) in marks) " ▲" else "" } +
                                    listOf(fmtNum(totalOf(r)), fmtNum(r.bodyweight)),
                                firstWeight = 1.6f,
                                highlight = Lift.entries.mapIndexedNotNull { i, l -> if ((r.id to l) in marks) i + 1 else null }.toSet(),
                            )
                            r.memo?.let { Sub(it, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp)) }
                        }
                    }
                }
                Row(Modifier.padding(top = 6.dp)) { Text("▲", color = p.good, fontSize = 12.sp); Sub(" 이전 최고 기록을 넘은 PR", color = p.muted, size = 12.sp) }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    single?.let { l -> SingleLiftDialog(vm, l, records) { single = null } }
    if (addRequest != handled) RecordDialog(vm, null, records) { handled = addRequest }
    editing?.let { r -> RecordDialog(vm, r, records) { editing = null } }
}

@Composable
private fun TableRow(cells: List<String>, header: Boolean = false, firstWeight: Float = 1f, highlight: Set<Int> = emptySet()) {
    val p = LocalP.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (header) 8.dp else 10.dp)) {
        cells.forEachIndexed { i, c ->
            Text(
                c,
                modifier = Modifier.weight(if (i == 0) firstWeight else 1f),
                textAlign = if (i == 0) TextAlign.Start else TextAlign.End,
                fontSize = if (header) 12.sp else 14.sp,
                color = when { header -> p.muted; i in highlight -> p.good; else -> p.text },
                fontWeight = if (i in highlight) FontWeight.Bold else if (header) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
            )
        }
    }
}

/** 측정 기록 추가·수정 (같은 날짜 기록이 있으면 입력한 칸만 합침) */
@Composable
fun RecordDialog(vm: AppViewModel, rec: LiftRecordData?, records: List<LiftRecordData>, onClose: () -> Unit) {
    val p = LocalP.current
    var date by remember { mutableStateOf(rec?.date ?: todayStr()) }
    var squat by remember { mutableStateOf(rec?.squat.toInput()) }
    var bench by remember { mutableStateOf(rec?.bench.toInput()) }
    var dead by remember { mutableStateOf(rec?.deadlift.toInput()) }
    var bw by remember { mutableStateOf(rec?.bodyweight.toInput()) }
    var memo by remember { mutableStateOf(rec?.memo ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    val exists = rec == null && records.any { it.date == date }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (rec != null) "측정 기록 수정" else "측정 기록 추가") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(date, { date = it }, "날짜")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(squat, { squat = it }, "스쿼트", Modifier.weight(1f))
                    NumField(bench, { bench = it }, "벤치", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumField(dead, { dead = it }, "데드", Modifier.weight(1f))
                    NumField(bw, { bw = it }, "체중", Modifier.weight(1f))
                }
                OutlinedTextField(memo, { memo = it.take(500) }, label = { Text("메모 (선택)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (exists) Sub("이 날짜에 기록이 이미 있습니다. 입력한 칸만 바뀌고 비워 둔 칸은 그대로 둡니다.", color = p.muted, size = 12.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val r = LiftRecordData(rec?.id ?: 0, date, squat.toDoubleOrNullSafe(), bench.toDoubleOrNullSafe(), dead.toDoubleOrNullSafe(), bw.toDoubleOrNullSafe(), memo)
                vm.run({ if (rec != null) vm.repo.updateRecord(r) else vm.repo.addRecord(r) }) { vm.say("저장했습니다."); onClose() }
            }) { Text("저장", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (rec != null) TextButton(onClick = { confirmDelete = true }) { Text("삭제", color = p.danger) }
                TextButton(onClick = onClose) { Text("취소") }
            }
        },
    )
    if (confirmDelete && rec != null) {
        ConfirmDialog("이 측정 기록을 삭제할까요?", fmtDate(rec.date), "삭제", onDismiss = { confirmDelete = false }) {
            vm.run({ vm.repo.deleteRecord(rec.id) }) { vm.say("삭제했습니다."); onClose() }
        }
    }
}

/** 한 종목만 갱신: 날짜를 바꾸면 그 날짜에 이미 있는 값이 채워짐 */
@Composable
fun SingleLiftDialog(vm: AppViewModel, l: Lift, records: List<LiftRecordData>, onClose: () -> Unit) {
    val sum = liftSummary(records)
    var date by remember { mutableStateOf(todayStr()) }
    var kg by remember { mutableStateOf(records.firstOrNull { it.date == todayStr() }?.value(l).toInput()) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("${l.label} 기록") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DateField(date, { d -> date = d; records.firstOrNull { it.date == d }?.value(l)?.let { kg = it.toInput() } }, "날짜")
                NumField(kg, { kg = it }, "무게 (1회 최대)", Modifier.fillMaxWidth())
                val best = sum[l].best
                Sub(if (best != null) "지금 최고 기록: ${fmtKg(best)} (${fmtDate(sum[l].bestDate)})" else "첫 기록입니다.")
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = kg.toDoubleOrNullSafe()
                if (v == null || v <= 0) { vm.say("무게를 입력해 주세요."); return@TextButton }
                val r = when (l) {
                    Lift.SQUAT -> LiftRecordData(0, date, squat = v)
                    Lift.BENCH -> LiftRecordData(0, date, bench = v)
                    Lift.DEADLIFT -> LiftRecordData(0, date, deadlift = v)
                }
                val best = sum[l].best
                vm.run({ vm.repo.addRecord(r) }) {
                    vm.say(if (best != null && v > best) "🏆 ${l.short} 최고 기록 갱신! +${fmtNum(round1(v - best))}kg" else "저장했습니다.")
                    onClose()
                }
            }) { Text("저장", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("취소") } },
    )
}

@Composable
fun ConfirmDialog(title: String, body: String, ok: String, onDismiss: () -> Unit, okColor: Color? = null, onOk: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { if (body.isNotEmpty()) Text(body) },
        confirmButton = { TextButton(onClick = { onDismiss(); onOk() }) { Text(ok, fontWeight = FontWeight.Bold, color = okColor ?: LocalP.current.text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

