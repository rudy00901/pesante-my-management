package com.pesante.training.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pesante.training.domain.fmtNum
import com.pesante.training.ui.theme.LocalP

/** style.css의 .card: 둥근 모서리 14, 얇은 테두리 */
@Composable
fun PCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalP.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 24.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun Sub(text: String, modifier: Modifier = Modifier, color: Color = LocalP.current.text2, size: TextUnit = 13.sp, maxLines: Int = Int.MAX_VALUE) {
    Text(text, modifier = modifier, color = color, fontSize = size, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Dot(color: Color, size: Dp = 8.dp) = Box(Modifier.size(size).background(color, CircleShape))

/** 큰 숫자 + 작은 단위 (예: 112.5kg) */
@Composable
fun BigValue(value: Double?, unit: String = "kg", size: TextUnit = 24.sp, color: Color = LocalP.current.text) {
    val p = LocalP.current
    if (value == null) { Text("–", fontSize = size, fontWeight = FontWeight.Bold, color = color); return }
    Text(
        buildAnnotatedString {
            append(fmtNum(value))
            withStyle(SpanStyle(fontSize = size * 0.54f, fontWeight = FontWeight.SemiBold, color = p.text2)) { append(unit) }
        },
        fontSize = size, fontWeight = FontWeight.ExtraBold, color = color, letterSpacing = (-0.3).sp,
    )
}

/** 지난 측정 대비 ▲▼ */
@Composable
fun Delta(d: Double?) {
    if (d == null) return
    val p = LocalP.current
    val (mark, color) = when {
        d > 0 -> "▲" to p.good
        d < 0 -> "▼" to p.danger
        else -> "–" to p.text2
    }
    Text("$mark ${fmtNum(kotlin.math.abs(d))}kg", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
}

/** style.css의 .tile */
@Composable
fun RowScope.Tile(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalP.current
    Surface(
        modifier = modifier.weight(1f),
        shape = RoundedCornerShape(12.dp),
        color = p.surface,
        border = BorderStroke(1.dp, p.border),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) { Column(Modifier.padding(12.dp), content = content) }
}

@Composable
fun TileLabel(text: String, dot: Color? = null, trailing: String? = null) {
    val p = LocalP.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) { Dot(dot); Spacer(Modifier.width(6.dp)) }
        Text(text, fontSize = 12.5.sp, color = p.text2, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, fontSize = 12.sp, color = p.muted)
    }
}

/** 목록 한 줄 (카드 안 구분선) */
@Composable
fun ListRow(onClick: (() -> Unit)? = null, divider: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val p = LocalP.current
    if (divider) HorizontalDivider(color = p.border)
    Row(
        (if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

/** 숫자 입력칸 (소수점 키패드) */
@Composable
fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = "kg", decimal: Boolean = true) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.replace(',', '.')) },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
    )
}

fun String.toDoubleOrNullSafe(): Double? = trim().replace(',', '.').toDoubleOrNull()
fun Double?.toInput(): String = if (this == null) "" else fmtNum(this)

/** 날짜 칸: 누르면 달력이 열림 (오늘 이후는 고를 수 없음) */
@Composable
fun DateField(date: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val d = java.time.LocalDate.parse(date)
    Box(modifier) {
        OutlinedTextField(
            value = date.replace('-', '.'), onValueChange = {}, readOnly = true, singleLine = true,
            label = { Text(label) }, trailingIcon = { Text("📅") }, modifier = Modifier.fillMaxWidth(),
        )
        // 읽기 전용 입력칸 위를 덮어서 누르면 달력
        Box(
            Modifier.matchParentSize().clickable {
                android.app.DatePickerDialog(ctx, { _, y, m, day -> onChange(java.time.LocalDate.of(y, m + 1, day).toString()) }, d.year, d.monthValue - 1, d.dayOfMonth)
                    .apply { datePicker.maxDate = System.currentTimeMillis() }
                    .show()
            },
        )
    }
}
