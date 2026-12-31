package com.quranmushaf.designsystem

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.quranmushaf.core.model.TajweedRule

@Immutable
data class TajweedColors(
    val plain: Color,
    val ghunnah: Color,
    val ikhfa: Color,
    val idghamWithGhunnah: Color,
    val idghamWithoutGhunnah: Color,
    val iqlab: Color,
    val qalqalah: Color,
    val maddNormal: Color,
    val maddPermissible: Color,
    val maddObligatory: Color,
    val silent: Color,
    val pageBackground: Color,
    val pageBorder: Color,
    val ayahHighlight: Color,
    val wordHighlight: Color,
    val ayahMarker: Color,
) {
    fun colorFor(rule: TajweedRule): Color = when (rule) {
        TajweedRule.PLAIN -> plain
        TajweedRule.GHUNNAH -> ghunnah
        TajweedRule.IKHFA -> ikhfa
        TajweedRule.IDGHAM_WITH_GHUNNAH -> idghamWithGhunnah
        TajweedRule.IDGHAM_WITHOUT_GHUNNAH -> idghamWithoutGhunnah
        TajweedRule.IQLAB -> iqlab
        TajweedRule.QALQALAH -> qalqalah
        TajweedRule.MADD_NORMAL -> maddNormal
        TajweedRule.MADD_PERMISSIBLE -> maddPermissible
        TajweedRule.MADD_OBLIGATORY -> maddObligatory
        TajweedRule.SILENT -> silent
    }
}

object TajweedPaletteDefaults {
    val Light = TajweedColors(
        plain = Color(0xFF1B1F1D),
        ghunnah = Color(0xFFFF7E1E),
        ikhfa = Color(0xFF9400A8),
        idghamWithGhunnah = Color(0xFF169777),
        idghamWithoutGhunnah = Color(0xFF7D8590),
        iqlab = Color(0xFF26BFFD),
        qalqalah = Color(0xFFDD0008),
        maddNormal = Color(0xFF537FFF),
        maddPermissible = Color(0xFF4050FF),
        maddObligatory = Color(0xFF2144C1),
        silent = Color(0xFFA8A8A8),
        pageBackground = Color(0xFFFFFBF2),
        pageBorder = Color(0xFFD6C39A),
        ayahHighlight = Color(0x420F766E),
        wordHighlight = Color(0x8CF59E0B),
        ayahMarker = Color(0xFF0F766E),
    )

    val Dark = TajweedColors(
        plain = Color(0xFFF2EFE8),
        ghunnah = Color(0xFFFFA552),
        ikhfa = Color(0xFFDF7BFF),
        idghamWithGhunnah = Color(0xFF34D399),
        idghamWithoutGhunnah = Color(0xFF9CA3AF),
        iqlab = Color(0xFF56CCF2),
        qalqalah = Color(0xFFFF5C63),
        maddNormal = Color(0xFF82A4FF),
        maddPermissible = Color(0xFF93A8FF),
        maddObligatory = Color(0xFF6088FF),
        silent = Color(0xFF6B7280),
        pageBackground = Color(0xFF121816),
        pageBorder = Color(0xFF2A3B35),
        ayahHighlight = Color(0x5514B8A6),
        wordHighlight = Color(0x99F59E0B),
        ayahMarker = Color(0xFF2DD4BF),
    )
}

val LocalTajweedColors = staticCompositionLocalOf { TajweedPaletteDefaults.Light }
