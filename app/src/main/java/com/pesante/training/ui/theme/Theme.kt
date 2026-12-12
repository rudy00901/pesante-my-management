package com.pesante.training.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pesante.training.domain.Lift

// 색은 PESANTE 회원 관리 디자인(public/style.css)의 값을 그대로 씀 — 라이트/다크
@Immutable
data class PColors(
    val page: Color, val surface: Color, val surface2: Color,
    val text: Color, val text2: Color, val muted: Color, val border: Color,
    val grid: Color, val axis: Color,
    val primary: Color, val onPrimary: Color,
    val series1: Color, val series2: Color, val series3: Color,
    val good: Color, val danger: Color, val critical: Color,
) {
    fun lift(l: Lift) = when (l) {
        Lift.SQUAT -> series2
        Lift.BENCH -> series1
        Lift.DEADLIFT -> series3
    }
}

val LightP = PColors(
    page = Color(0xFFF4F4F1), surface = Color(0xFFFCFCFB), surface2 = Color(0xFFEFEEEA),
    text = Color(0xFF0B0B0B), text2 = Color(0xFF52514E), muted = Color(0xFF898781), border = Color(0x1A0B0B0B),
    grid = Color(0xFFE1E0D9), axis = Color(0xFFC3C2B7),
    primary = Color(0xFF141413), onPrimary = Color.White,
    series1 = Color(0xFF2A78D6), series2 = Color(0xFFEB6834), series3 = Color(0xFF1BAF7A),
    good = Color(0xFF006300), danger = Color(0xFFB42323), critical = Color(0xFFD03B3B),
)

val DarkP = PColors(
    page = Color(0xFF0D0D0D), surface = Color(0xFF1A1A19), surface2 = Color(0xFF252523),
    text = Color(0xFFF0EFEC), text2 = Color(0xFFC3C2B7), muted = Color(0xFF898781), border = Color(0x1AFFFFFF),
    grid = Color(0xFF2C2C2A), axis = Color(0xFF383835),
    primary = Color(0xFFF0EFEC), onPrimary = Color(0xFF111110),
    series1 = Color(0xFF3987E5), series2 = Color(0xFFD95926), series3 = Color(0xFF199E70),
    good = Color(0xFF0CA30C), danger = Color(0xFFEE7A7A), critical = Color(0xFFD03B3B),
)

val LocalP = staticCompositionLocalOf { LightP }

/** 화면 모드: auto(시스템 따름) · light · dark */
enum class ThemeMode(val label: String) { AUTO("자동"), LIGHT("라이트"), DARK("다크") }

@Composable
fun PesanteTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val p = if (dark) DarkP else LightP
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = p.primary, onPrimary = p.onPrimary,
        background = p.page, onBackground = p.text,
        surface = p.surface, onSurface = p.text, surfaceVariant = p.surface2, onSurfaceVariant = p.text2,
        surfaceContainer = p.surface, surfaceContainerHigh = p.surface, surfaceContainerHighest = p.surface2,
        surfaceContainerLow = p.surface, surfaceContainerLowest = p.surface,
        secondaryContainer = p.surface2, onSecondaryContainer = p.text,
        outline = p.axis, outlineVariant = p.border, error = p.critical,
    )
    val t = Typography()
    val typography = t.copy(
        headlineSmall = t.headlineSmall.copy(fontWeight = FontWeight.Bold, fontSize = 22.sp),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp),
        bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    )
    CompositionLocalProvider(LocalP provides p) {
        MaterialTheme(colorScheme = scheme, typography = typography, content = content)
    }
}
