package com.pesante.training.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.domain.Lift
import com.pesante.training.domain.Summary
import com.pesante.training.domain.WorkoutData
import com.pesante.training.domain.fmtKg
import com.pesante.training.domain.fmtVolume
import com.pesante.training.domain.workoutStats
import com.pesante.training.ui.components.BigValue
import com.pesante.training.ui.components.Delta
import com.pesante.training.ui.components.ListRow
import com.pesante.training.ui.components.PCard
import com.pesante.training.ui.components.Sub
import com.pesante.training.ui.components.Tile
import com.pesante.training.ui.components.TileLabel
import com.pesante.training.ui.theme.LocalP
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

fun fmtDate(d: String?): String = d?.replace('-', '.') ?: "–"
fun dowOf(d: String): String = LocalDate.parse(d).dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.KOREAN)
fun fmtDay(d: String): String { val x = LocalDate.parse(d); return "${x.monthValue}월 ${x.dayOfMonth}일 (${dowOf(d)})" }
fun todayStr(): String = LocalDate.now().toString()

/** 3대 최고 기록 칸 3개 (onClick이 있으면 눌러서 그 종목만 기록) */
@Composable
fun LiftTiles(sum: Summary, onClick: ((Lift) -> Unit)? = null) {
    val p = LocalP.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Lift.entries.forEach { l ->
            val s = sum[l]
            Tile(onClick = onClick?.let { { it(l) } }) {
                TileLabel(l.short, p.lift(l), if (onClick != null) "✎" else null)
                Spacer(Modifier.height(4.dp))
                BigValue(s.best, size = 22.sp)
                Sub(s.bestDate?.let { fmtDate(it) } ?: "기록 없음", color = p.muted, size = 11.5.sp)
                Delta(s.delta)
            }
        }
    }
}

@Composable
fun TotalCard(sum: Summary) {
    val p = LocalP.current
    PCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Sub("3대 합계 (종목별 최고 기록)")
                BigValue(sum.total, size = 30.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Sub("체중")
                Text(fmtKg(sum.bodyweight), fontWeight = FontWeight.Bold)
                sum.bodyweightRatio?.let { Sub("체중의 ${String.format(Locale.US, "%.2f", it)}배") }
            }
        }
    }
}

/** 훈련 목록 한 줄 */
@Composable
fun WorkoutRow(w: WorkoutData, divider: Boolean, onClick: () -> Unit) {
    val p = LocalP.current
    val st = workoutStats(w)
    val names = w.items.map { it.name }
    val head = w.title ?: names.take(3).joinToString(" · ").ifEmpty { "메모" } + if (names.size > 3) " 외 ${names.size - 3}" else ""
    val lifts = w.items.mapNotNull { it.lift?.short }.distinct()
    ListRow(onClick = onClick, divider = divider) {
        Box(Modifier.size(44.dp).background(p.surface2, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(w.date.substring(8).trimStart('0'), fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 18.sp)
                Text(dowOf(w.date), fontSize = 11.sp, color = p.muted, lineHeight = 12.sp, textAlign = TextAlign.Center)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(head, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Sub("${st.exercises}종목 · ${st.sets}세트 · 볼륨 ${fmtVolume(st.volume)}" + if (lifts.isNotEmpty()) " · ${lifts.joinToString("·")}" else "", maxLines = 1)
            if (w.title != null && names.isNotEmpty()) Sub(names.joinToString(" · "), color = p.muted, maxLines = 1)
        }
        Text("›", color = p.muted, fontSize = 18.sp)
    }
}
