package io.github.alokdebnath.parlo.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.alokdebnath.parlo.core.designsystem.R

private fun variableFamily(resId: Int, vararg weights: Int) = FontFamily(
    weights.map { weight ->
        Font(
            resId = resId,
            weight = FontWeight(weight),
            variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
    },
)

/** Geist: the text face for everything. */
val Geist = variableFamily(R.font.geist, 300, 400, 500, 600, 700)

private val base = TextStyle(fontFamily = Geist)

internal val ParloMaterialTypography = Typography(
    displayLarge = base.copy(
        fontWeight = FontWeight.Light,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.02).em,
    ),
    displayMedium = base.copy(
        fontWeight = FontWeight.Light,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.02).em,
    ),
    displaySmall = base.copy(
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.01).em,
    ),
    headlineLarge = base.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 32.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.01).em,
    ),
    headlineMedium = base.copy(fontWeight = FontWeight.Medium, fontSize = 28.sp, lineHeight = 36.sp),
    headlineSmall = base.copy(fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 32.sp),
    titleLarge = base.copy(fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleMedium = base.copy(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = base.copy(fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = base.copy(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = base.copy(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = base.copy(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = base.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.04.em,
    ),
    labelSmall = base.copy(
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.06.em,
    ),
)

/** Text styles Material does not have: tabular numbers and One UI's large header title. */
@Immutable
data class ParloExtraTypography(
    /** The large title of a One UI-style expanded header. */
    val headerTitle: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.SemiBold,
            fontSize = 28.sp,
            lineHeight = 36.sp,
            letterSpacing = (-0.01).em,
        ),
    /** A list row's title: One UI's settings size, regular weight. */
    val listTitle: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 17.sp,
            lineHeight = 23.sp,
        ),
    /** The muted caption under a list row's title. */
    val listCaption: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 19.sp,
        ),
    /** Phone numbers and durations. */
    val number: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontFeatureSettings = TABULAR,
        ),
    /** The number as it is typed on the keypad. */
    val numberLarge: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 34.sp,
            lineHeight = 42.sp,
            fontFeatureSettings = TABULAR,
        ),
    /** The call timer and big numbers on the call screen. */
    val numberDisplay: TextStyle =
        TextStyle(
            fontFamily = Geist,
            fontWeight = FontWeight.Normal,
            fontSize = 20.sp,
            lineHeight = 28.sp,
            fontFeatureSettings = TABULAR,
        ),
)

val LocalParloTypography = staticCompositionLocalOf { ParloExtraTypography() }

/** Equal-width digits, so timers and numbers don't jiggle as they change. */
private const val TABULAR = "tnum"
