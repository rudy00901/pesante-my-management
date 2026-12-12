package com.pesante.training.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.AppViewModel
import com.pesante.training.domain.EXERCISE_GROUPS
import com.pesante.training.domain.ItemData
import com.pesante.training.domain.Lift
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.SetData
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.fmtKg
import com.pesante.training.domain.fmtNum
import com.pesante.training.domain.itemBestE1rm
import com.pesante.training.domain.liftSummary
import com.pesante.training.domain.newSinglePrs
import com.pesante.training.domain.presetLift
import com.pesante.training.ui.components.DateField
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.components.toDoubleOrNullSafe
import com.pesante.training.ui.components.toInput
import com.pesante.training.ui.theme.LocalP

// 화면에서 고치는 동안 쓰는 값 (입력칸 글자 그대로)
private class EditSet(kg: String = "", reps: String = "", rpe: String = "") {
    var kg by mutableStateOf(kg)
    var reps by mutableStateOf(reps)
    var rpe by mutableStateOf(rpe)
    fun toData() = SetData(kg.toDoubleOrNullSafe(), reps.trim().toIntOrNull(), rpe.toDoubleOrNullSafe())
}

private class EditItem(val name: String, lift: Lift?, sets: List<EditSet>, note: String) {
    var lift by mutableStateOf(lift)
    val sets: SnapshotStateList<EditSet> = mutableStateListOf<EditSet>().apply { addAll(sets) }
    var note by mutableStateOf(note)
    fun toData() = ItemData(name, lift, sets.map { it.toData() }, note)
}

private fun SetData.toEdit() = EditSet(kg.toInput(), reps?.toString() ?: "", rpe.toInput())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    vm: AppViewModel,
    id: Long?,
    initialDate: String?,
    records: List<LiftRecordData>,
    workouts: List<WorkoutData>,
    onDone: (savedDate: String?) -> Unit,
) {
    val p = LocalP.current
    var loaded by remember { mutableStateOf(id == null) }
    var date by remember { mutableStateOf(initialDate ?: todayStr()) }
    var title by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    val items = remember { mutableStateListOf<EditItem>() }
    var dirty by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var prOffer by remember { mutableStateOf<Pair<List<Pair<Lift, Double>>, String>?>(null) }

    LaunchedEffect(id) {
        if (id != null) {
            val w = runCatching { vm.repo.workout(id) }.getOrNull()
            if (w == null) { vm.say("훈련 기록을 찾을 수 없습니다."); onDone(null); return@LaunchedEffect }
            date = w.date; title = w.title ?: ""; comment = w.comment ?: ""
            items.clear()
            items.addAll(w.items.map { EditItem(it.name, it.lift, it.sets.map { s -> s.toEdit() }, it.note ?: "") })
            loaded = true
        }
    }

    // 종목 이름별 지난번 기록 (지금 날짜 이전, 이 기록 제외) — workouts는 최근 먼저
    fun lastOf(name: String): Pair<String, List<SetData>>? = workouts.asSequence()
        .filter { it.id != id && it.date <= date }
        .firstNotNullOfOrNull { w -> w.items.firstOrNull { it.name == name }?.let { w.date to it.sets } }

    fun leave() { if (dirty) confirmLeave = true else onDone(null) }
    BackHandler(onBack = ::leave)

    fun save() {
        val w = WorkoutData(id ?: 0, date, title, comment, items.map { it.toData() })
        val before = liftSummary(records)
        vm.run({ vm.repo.saveWorkout(w) }) { saved ->
            dirty = false
            vm.say("저장했습니다.")
            val prs = newSinglePrs(saved, before)
            if (prs.isNotEmpty()) prOffer = prs to saved.date else onDone(saved.date)
        }
    }

    Column(Modifier.imePadding()) {
        TopAppBar(
            title = { Text(if (id != null) "훈련 기록 수정" else "훈련 기록", fontWeight = FontWeight.Bold) },
            navigationIcon = { IconButton(onClick = ::leave) { Text("‹", fontSize = 26.sp) } },
            actions = {
                Button(onClick = ::save, enabled = loaded, shape = RoundedCornerShape(10.dp), modifier = Modifier.padding(end = 8.dp)) { Text("저장", fontWeight = FontWeight.Bold) }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = p.page),
            windowInsets = WindowInsets(0, 0, 0, 0), // 바깥 Scaffold가 이미 상태 표시줄 여백을 줌
        )
        LazyColumn(Modifier.padding(horizontal = 16.dp)) {
            item {
                PCard {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DateField(date, { date = it; dirty = true }, "날짜", Modifier.weight(1f))
                        OutlinedTextField(title, { title = it.take(40); dirty = true }, label = { Text("제목 (선택)") }, placeholder = { Text("예) 하체 데이") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
                if (loaded && items.isEmpty()) Sub("아래 + 종목 추가로 오늘 한 운동을 넣으세요.", color = p.muted, modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp))
            }
            itemsIndexed(items, key = { _, it -> System.identityHashCode(it) }) { i, it ->
                Spacer(Modifier.height(12.dp))
                ItemCard(
                    it, i, items.size, lastOf(it.name),
                    onChange = { dirty = true },
                    onMove = { d -> val j = i + d; if (j in items.indices) { val x = items.removeAt(i); items.add(j, x); dirty = true } },
                    onDelete = { items.removeAt(i); dirty = true },
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
                OutlinedButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("+ 종목 추가", fontWeight = FontWeight.SemiBold) }
                Spacer(Modifier.height(12.dp))
                PCard {
                    OutlinedTextField(comment, { comment = it.take(2000); dirty = true }, label = { Text("메모") }, placeholder = { Text("컨디션, 느낀 점 등") }, minLines = 3, modifier = Modifier.fillMaxWidth())
                }
                if (id != null) {
                    Spacer(Modifier.height(20.dp))
                    OutlinedButton({ confirmDelete = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("이 훈련 기록 삭제", color = p.danger) }
                }
                Spacer(Modifier.height(48.dp))
            }
        }
    }

    if (picking) {
        val recent = workouts.flatMap { w -> w.items.map { it.name to it.lift } }.distinctBy { it.first }.take(12)
        ExercisePicker(recent, onDismiss = { picking = false }) { name, lift ->
            picking = false
            items.add(EditItem(name, lift, listOf(EditSet()), ""))
            dirty = true
        }
    }
    if (confirmLeave) ConfirmDialog("저장하지 않고 나갈까요?", "입력한 내용이 사라집니다.", "나가기", onDismiss = { confirmLeave = false }) { onDone(null) }
    if (confirmDelete && id != null) {
        ConfirmDialog("이 훈련 기록을 삭제할까요?", fmtDay(date), "삭제", onDismiss = { confirmDelete = false }, okColor = p.danger) {
            vm.run({ vm.repo.deleteWorkout(id) }) { dirty = false; vm.say("삭제했습니다."); onDone(null) }
        }
    }
    prOffer?.let { (prs, d) ->
        AlertDialog(
            onDismissRequest = { prOffer = null; onDone(d) },
            title = { Text("🏆 3대 최고 기록 갱신!") },
            text = { Text(prs.joinToString(", ") { "${it.first.label} ${fmtKg(it.second)}" } + " 1회 성공. 3대 기록에도 남길까요?") },
            confirmButton = {
                TextButton(onClick = {
                    val r = LiftRecordData(
                        0, d,
                        squat = prs.firstOrNull { it.first == Lift.SQUAT }?.second,
                        bench = prs.firstOrNull { it.first == Lift.BENCH }?.second,
                        deadlift = prs.firstOrNull { it.first == Lift.DEADLIFT }?.second,
                    )
                    vm.run({ vm.repo.addRecord(r) }) { vm.say("3대 기록에 추가했습니다.") }
                    prOffer = null
                    onDone(d)
                }) { Text("3대 기록에 추가", fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { prOffer = null; onDone(d) }) { Text("괜찮아요") } },
        )
    }
}

@Composable
private fun ItemCard(
    it: EditItem, i: Int, count: Int, last: Pair<String, List<SetData>>?,
    onChange: () -> Unit, onMove: (Int) -> Unit, onDelete: () -> Unit,
) {
    val p = LocalP.current
    var liftMenu by remember { mutableStateOf(false) }
    PCard {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(it.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Box {
                    TextButton(onClick = { liftMenu = true }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                        Text(it.lift?.let { l -> "${l.short}로 집계 ▾" } ?: "3대 집계 안 함 ▾", fontSize = 12.5.sp, color = if (it.lift != null) p.good else p.text2)
                    }
                    DropdownMenu(liftMenu, { liftMenu = false }) {
                        DropdownMenuItem({ Text("3대 집계 안 함") }, onClick = { it.lift = null; liftMenu = false; onChange() })
                        Lift.entries.forEach { l -> DropdownMenuItem({ Text("${l.short}로 집계") }, onClick = { it.lift = l; liftMenu = false; onChange() }) }
                    }
                }
            }
            IconButton(onClick = { onMove(-1) }, enabled = i > 0) { Text("↑", color = if (i > 0) p.text2 else p.axis) }
            IconButton(onClick = { onMove(1) }, enabled = i < count - 1) { Text("↓", color = if (i < count - 1) p.text2 else p.axis) }
            IconButton(onClick = onDelete) { Text("✕", color = p.text2) }
        }
        if (last != null && last.second.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sub(
                    "지난번 ${fmtDate(last.first).substring(5)}: " + last.second.joinToString(", ") { s -> "${s.kg?.let { k -> fmtNum(k) } ?: "–"}×${s.reps ?: "–"}" },
                    modifier = Modifier.weight(1f), maxLines = 2,
                )
                if (it.sets.all { s -> s.kg.isBlank() && s.reps.isBlank() }) {
                    TextButton(onClick = { it.sets.clear(); it.sets.addAll(last.second.map { s -> EditSet(s.kg.toInput(), s.reps?.toString() ?: "") }); onChange() }) { Text("그대로") }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("세트" to 0.6f, "무게(kg)" to 1f, "횟수" to 1f, "RPE" to 0.8f, "" to 0.6f).forEach { (h, w) ->
                Text(h, Modifier.weight(w), textAlign = TextAlign.Center, fontSize = 11.5.sp, color = p.muted, fontWeight = FontWeight.SemiBold)
            }
        }
        it.sets.forEachIndexed { j, s ->
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${j + 1}", Modifier.weight(0.6f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, color = p.text2)
                SetInput(s.kg, { v -> s.kg = v; onChange() }, Modifier.weight(1f), decimal = true)
                SetInput(s.reps, { v -> s.reps = v; onChange() }, Modifier.weight(1f), decimal = false)
                SetInput(s.rpe, { v -> s.rpe = v; onChange() }, Modifier.weight(0.8f), decimal = true)
                IconButton(onClick = { it.sets.removeAt(j); onChange() }, modifier = Modifier.weight(0.6f)) { Text("−", color = p.muted, fontSize = 20.sp) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                val l = it.sets.lastOrNull()
                it.sets.add(EditSet(l?.kg ?: "", l?.reps ?: "")); onChange()
            }, shape = RoundedCornerShape(10.dp)) { Text("+ 세트") }
            Spacer(Modifier.weight(1f))
            itemBestE1rm(it.toData())?.let { v -> Sub("추정 1RM "); Text("${fmtNum(v)}kg", fontWeight = FontWeight.Bold, fontSize = 13.sp) }
        }
        OutlinedTextField(it.note, { v -> it.note = v.take(200); onChange() }, placeholder = { Text("종목 메모 (선택)") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
}

@Composable
private fun SetInput(value: String, onChange: (String) -> Unit, modifier: Modifier, decimal: Boolean) {
    val p = LocalP.current
    TextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { c -> c.isDigit() || (decimal && (c == '.' || c == ',')) }.replace(',', '.').take(6)) },
        singleLine = true,
        placeholder = { Text("–", Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center, fontSize = 16.sp, color = p.text),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        shape = RoundedCornerShape(10.dp),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = p.surface2, unfocusedContainerColor = p.surface2,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent, unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
        ),
        modifier = modifier,
    )
}

/** 종목 고르기: 검색 · 최근에 쓴 종목 · 기본 목록 · 직접 입력 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExercisePicker(recent: List<Pair<String, Lift?>>, onDismiss: () -> Unit, onPick: (String, Lift?) -> Unit) {
    val p = LocalP.current
    var q by remember { mutableStateOf("") }
    val key = q.replace(" ", "")
    fun match(n: String) = key.isEmpty() || n.replace(" ", "").contains(key)
    val groups = buildList {
        if (recent.isNotEmpty()) add("최근" to recent)
        EXERCISE_GROUPS.forEach { g -> add(g.name to g.items.map { it.name to it.lift }) }
    }.map { (n, l) -> n to l.filter { match(it.first) } }.filter { it.second.isNotEmpty() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("종목 추가") },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(q, { q = it.take(40) }, placeholder = { Text("검색 또는 새 종목 이름") }, singleLine = true, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = {
                        val n = q.trim()
                        if (n.isNotEmpty()) onPick(n, recent.firstOrNull { it.first == n }?.second ?: presetLift(n))
                    }, shape = RoundedCornerShape(10.dp)) { Text("추가") }
                }
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) {
                    groups.forEach { (g, list) ->
                        Text(g, fontSize = 12.5.sp, color = p.muted, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            list.forEach { (n, l) ->
                                SuggestionChip(onClick = { onPick(n, l) }, label = { Text(n + (l?.let { " · ${it.short}" } ?: "")) })
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("닫기") } },
    )
}
