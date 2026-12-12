package com.pesante.training.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pesante.training.domain.LiftRecordData
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.liftSummary
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.SectionTitle
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.theme.LocalP

@Composable
fun HomeScreen(
    records: List<LiftRecordData>,
    workouts: List<WorkoutData>,
    onLifts: () -> Unit,
    onLog: () -> Unit,
    onNewWorkout: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
) {
    val p = LocalP.current
    val sum = liftSummary(records)
    val t = todayStr()
    val todays = workouts.filter { it.date == t }
    val recent = workouts.filter { it.date != t }.take(7)
    val thisMonth = workouts.count { it.date.startsWith(t.take(7)) }

    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            SectionTitle("3대 최고 기록") { TextButton(onClick = onLifts) { Text("자세히 ›", color = p.text2) } }
            LiftTiles(sum)
            Spacer(Modifier.height(8.dp))
            TotalCard(sum)
            SectionTitle("오늘 훈련") { Sub(fmtDay(t)) }
            if (todays.isNotEmpty()) {
                PCard(padding = 0.dp) { todays.forEachIndexed { i, w -> WorkoutRow(w, i > 0) { onOpenWorkout(w.id) } } }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onNewWorkout, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("+ 오늘 훈련 기록하기", fontWeight = FontWeight.SemiBold) }
            } else {
                Button(onNewWorkout, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("+ 오늘 훈련 기록하기", fontWeight = FontWeight.SemiBold) }
            }
            SectionTitle("최근 훈련") { Sub("이번 달 ${thisMonth}회") }
            if (recent.isEmpty()) {
                PCard { Sub("아직 훈련 기록이 없습니다.\n오늘 한 운동부터 기록해 보세요.", color = p.muted, modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp)) }
            } else {
                PCard(padding = 0.dp) { recent.forEachIndexed { i, w -> WorkoutRow(w, i > 0) { onOpenWorkout(w.id) } } }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onLog, Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) { Text("훈련 일지 전체 보기") }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

