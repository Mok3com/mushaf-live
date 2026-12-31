package com.quranmushaf.feature.mushaf.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.quranmushaf.core.model.MushafWord
import com.quranmushaf.core.text.TajweedColorParser
import com.quranmushaf.designsystem.LocalMushafFontFamily
import com.quranmushaf.designsystem.LocalTajweedColors

/**
 * Renders a single Mushaf word with color-coded Tajweed spans and vivid
 * background highlighting for both the active ayah and the active spoken word.
 * Ayah end-markers render with `maxLines = 1, softWrap = false` so they never split across lines.
 */
@Composable
fun TajweedWordText(
    word: MushafWord,
    isAyahActive: Boolean,
    isWordActive: Boolean,
    modifier: Modifier = Modifier,
    fontSize: TextUnit = 23.sp,
) {
    val palette = LocalTajweedColors.current
    val mushafFont = LocalMushafFontFamily.current

    val annotated = remember(word.tajweedMarkup, word.uthmaniText, word.isAyahEndMarker, palette) {
        if (word.isAyahEndMarker) {
            val cleanDigits = word.uthmaniText
                .replace("﴿", "")
                .replace("﴾", "")
                .replace("\u06DD", "")
                .trim()
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = palette.ayahMarker,
                        fontWeight = FontWeight.Bold,
                    ),
                ) {
                    append("($cleanDigits)")
                }
            }
        } else {
            val segments = TajweedColorParser.parse(word.tajweedMarkup)
            buildAnnotatedString {
                for (segment in segments) {
                    withStyle(SpanStyle(color = palette.colorFor(segment.rule))) {
                        append(segment.text)
                    }
                }
            }
        }
    }

    val targetBackground = when {
        isWordActive -> palette.wordHighlight
        isAyahActive -> palette.ayahHighlight
        else -> Color.Transparent
    }
    val animatedBg by animateColorAsState(
        targetValue = targetBackground,
        animationSpec = spring(),
        label = "wordHighlight",
    )

    Text(
        text = annotated,
        fontFamily = if (word.isAyahEndMarker) null else mushafFont,
        fontSize = if (word.isAyahEndMarker) (fontSize.value * 0.72f).sp else fontSize,
        lineHeight = (fontSize.value * 1.32f).sp,
        softWrap = false,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(animatedBg)
            .padding(horizontal = 3.dp, vertical = 1.dp),
    )
}
