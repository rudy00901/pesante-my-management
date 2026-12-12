package com.pesante.training.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.fmtVolume
import com.pesante.training.domain.workoutStats
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.SectionTitle
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.components.Tile
import com.pesante.training.ui.components.TileLabel
import com.pesante.training.ui.theme.LocalP
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun LogScreen(workouts: List<WorkoutData>, onOpen: (Long) -> Unit, onNew: (String?) -> Unit) {
    val p = LocalP.current
    val now = YearMonth.now()
    var month by rememberSaveable { mutableStateOf(now.toString()) }
    val ym = YearMonth.parse(month)
    val list = workouts.filter { it.date.startsWith(month) }
    val days = list.groupBy { it.date }
    val stats = list.map { workoutStats(it) }

    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                IconButton(onClick = { month = ym.minusMonths(1).toString() }) { Text("‹", fontSize = 22.sp) }
                Text("${ym.year}년 ${ym.monthValue}월", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                IconButton(onClick = { month = ym.plusMonths(1).toString() }, enabled = ym < now) { Text(if (ym < now) "›" else "", fontSize = 22.sp) }
            }
            PCard { Calendar(ym, days.keys) { d -> val ws = days[d]; if (ws?.size == 1) onOpen(ws[0].id) else onNew(d) } }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile { TileLabel("훈련 일수"); Text("${days.size}일", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
                Tile { TileLabel("세트"); Text("${stats.sumOf { it.sets }}", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
                Tile { TileLabel("총 볼륨"); Text(fmtVolume(stats.sumOf { it.volume }), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold) }
            }
            SectionTitle("${ym.monthValue}월 훈련") { Sub("${list.size}개") }
            if (list.isEmpty()) PCard { Sub("이 달에는 훈련 기록이 없습니다.", color = p.muted, modifier = Modifier.padding(vertical = 12.dp)) }
            else PCard(padding = 0.dp) { list.forEachIndexed { i, w -> WorkoutRow(w, i > 0) { onOpen(w.id) } } }
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
private fun Calendar(ym: YearMonth, done: Set<String>, onDay: (String) -> Unit) {
    val p = LocalP.current
    val today = LocalDate.now()
    val first = ym.atDay(1).dayOfWeek.value % 7 // 일요일 = 0
    val n = ym.lengthOfMonth()
    Row(Modifier.fillMaxWidth()) {
        listOf("일", "월", "화", "수", "목", "금", "토").forEachIndexed { i, d ->
            Text(d, Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 12.sp, color = if (i == 0) p.danger else p.muted, fontWeight = FontWeight.SemiBold)
        }
    }
    Spacer(Modifier.height(4.dp))
    val cells = List(first) { null } + (1..n).toList()
    cells.chunked(7).forEach { week ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (k in 0 until 7) {
                val day = week.getOrNull(k)
                Box(Modifier.weight(1f).aspectRatio(1f).padding(vertical = 2.dp), contentAlignment = Alignment.Center) {
                    if (day != null) {
                        val date = ym.atDay(day)
                        val ds = date.toString()
                        val future = date.isAfter(today)
                        val on = ds in done
                        Surface(
                            onClick = { onDay(ds) },
                            enabled = !future,
                            shape = RoundedCornerShape(10.dp),
                            color = if (on) p.primary else p.surface,
                            border = if (date == today) BorderStroke(1.5.dp, p.text2) else null,
                            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    "$day", fontSize = 14.sp,
                                    color = when { on -> p.onPrimary; future -> p.axis; else -> p.text },
                                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
