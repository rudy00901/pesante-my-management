package com.pesante.training.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.domain.fmtNum
import com.pesante.training.ui.theme.LocalP
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

data class Series(val label: String, val color: Color, val values: List<Double?>)

private fun niceStep(range: Double, ticks: Int): Double {
    val raw = range / ticks
    val mag = 10.0.pow(floor(log10(raw)))
    val n = raw / mag
    return (if (n <= 1) 1.0 else if (n <= 2) 2.0 else if (n <= 2.5) 2.5 else if (n <= 5) 5.0 else 10.0) * mag
}

/**
 * 꺾은선 그래프 (PESANTE 회원 관리 chart.js를 Compose로 옮김): 눈금, 범례, 마지막 값 라벨, 눌러서 값 보기
 * labels: x축 날짜(YYYY-MM-DD), series.values: labels와 같은 길이
 */
@Composable
fun LineChart(labels: List<String>, series: List<Series>, unit: String = "kg", height: Int = 220) {
    val p = LocalP.current
    val tm = rememberTextMeasurer()
    var sel by remember(labels, series) { mutableStateOf<Int?>(null) }
    val rows = labels.indices.filter { i -> series.any { it.values.getOrNull(i) != null } }
    if (rows.isEmpty()) {
        Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) { Sub("아직 기록이 없습니다.", color = p.muted) }
        return
    }
    Column {
        if (series.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                series.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).padding(0.dp)) { Dot(s.color, 10.dp) }
                        Text(" ${s.label}", fontSize = 13.sp, color = p.text2)
                    }
                }
            }
        }
        // 선택한 날짜의 값
        val si = sel
        Sub(
            if (si != null) "${labels[rows[si]].replace('-', '.')}  " + series.joinToString("  ") { "${it.label} ${it.values[rows[si]]?.let { v -> fmtNum(v) + unit } ?: "–"}" }
            else "그래프를 누르면 그날 값이 보입니다",
            color = if (si != null) p.text else p.muted, size = 12.sp, maxLines = 1,
        )
        Canvas(
            Modifier.fillMaxWidth().height(height.dp).padding(top = 6.dp)
                .pointerInput(rows) {
                    fun pick(x: Float) {
                        val l = 40.dp.toPx(); val r = (if (series.size > 1) 64.dp else 24.dp).toPx()
                        val iw = size.width - l - r
                        sel = if (rows.size == 1) 0 else ((x - l) / iw * (rows.size - 1)).let { Math.round(it).coerceIn(0, rows.size - 1) }
                    }
                    detectTapGestures { pick(it.x) }
                }
                .pointerInput(rows) {
                    detectDragGestures { change, _ ->
                        val l = 40.dp.toPx(); val r = (if (series.size > 1) 64.dp else 24.dp).toPx()
                        val iw = size.width - l - r
                        sel = if (rows.size == 1) 0 else ((change.position.x - l) / iw * (rows.size - 1)).let { Math.round(it).coerceIn(0, rows.size - 1) }
                    }
                },
        ) {
            val ml = 40.dp.toPx(); val mr = (if (series.size > 1) 64.dp else 24.dp).toPx(); val mt = 14.dp.toPx(); val mb = 24.dp.toPx()
            val iw = size.width - ml - mr; val ih = size.height - mt - mb
            val vals = rows.flatMap { i -> series.mapNotNull { it.values[i] } }
            var lo = vals.min(); var hi = vals.max()
            if (lo == hi) { lo -= 10; hi += 10 }
            val pad = (hi - lo) * 0.12
            val step = niceStep(hi - lo + pad * 2, 4)
            lo = maxOf(0.0, floor((lo - pad) / step) * step)
            hi = ceil((hi + pad) / step) * step
            fun x(k: Int) = ml + if (rows.size == 1) iw / 2 else k.toFloat() / (rows.size - 1) * iw
            fun y(v: Double) = (mt + ih - (v - lo) / (hi - lo) * ih).toFloat()
            val tick = TextStyle(color = p.muted, fontSize = 11.sp)

            var v = lo
            while (v <= hi + 1e-9) {
                drawLine(p.grid, Offset(ml, y(v)), Offset(size.width - mr, y(v)), 1.dp.toPx())
                drawLabel(tm, fmtNum(v), Offset(ml - 6.dp.toPx(), y(v)), tick, alignEnd = true)
                v += step
            }
            drawLine(p.axis, Offset(ml, mt + ih), Offset(size.width - mr, mt + ih), 1.dp.toPx())
            val every = maxOf(1, ceil(rows.size / maxOf(1f, iw / 48.dp.toPx())).toInt())
            rows.forEachIndexed { k, i ->
                if (k % every == 0 || k == rows.size - 1) {
                    val d = labels[i]
                    drawLabel(tm, "${d.substring(5, 7)}.${d.substring(8, 10)}", Offset(x(k), size.height - 8.dp.toPx()), tick, center = true)
                }
            }
            si?.let { drawLine(p.axis, Offset(x(it), mt), Offset(x(it), mt + ih), 1.dp.toPx()) }

            val lastLabels = mutableListOf<Pair<Float, String>>()
            for (s in series) {
                val pts = rows.mapIndexedNotNull { k, i -> s.values[i]?.let { Offset(x(k), y(it)) to it } }
                if (pts.isEmpty()) continue
                if (pts.size > 1) {
                    val path = Path().apply { moveTo(pts[0].first.x, pts[0].first.y); pts.drop(1).forEach { lineTo(it.first.x, it.first.y) } }
                    drawPath(path, s.color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                pts.forEach {
                    drawCircle(p.surface, 5.5.dp.toPx(), it.first)
                    drawCircle(s.color, 4.dp.toPx(), it.first)
                }
                val last = pts.last()
                lastLabels += last.first.y to if (series.size > 1) "${s.label.take(3)} ${fmtNum(last.second)}" else "${fmtNum(last.second)}$unit"
                if (series.size == 1) {
                    drawLabel(tm, lastLabels.last().second, Offset(last.first.x, last.first.y - 12.dp.toPx()), TextStyle(color = p.text2, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold), center = true)
                }
            }
            if (series.size > 1) {
                val sorted = lastLabels.sortedBy { it.first }.toMutableList()
                for (k in 1 until sorted.size) if (abs(sorted[k].first - sorted[k - 1].first) < 14.dp.toPx()) {
                    sorted[k] = (sorted[k - 1].first + 14.dp.toPx()) to sorted[k].second
                }
                sorted.forEach { (yy, t) ->
                    drawLabel(tm, t, Offset(size.width - mr + 6.dp.toPx(), yy), TextStyle(color = p.text2, fontSize = 11.sp, fontWeight = FontWeight.SemiBold))
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    tm: TextMeasurer, text: String, at: Offset, style: TextStyle, alignEnd: Boolean = false, center: Boolean = false,
) {
    val r = tm.measure(text, style)
    val x = when {
        alignEnd -> at.x - r.size.width
        center -> at.x - r.size.width / 2f
        else -> at.x
    }
    drawText(r, topLeft = Offset(x, at.y - r.size.height / 2f))
}

