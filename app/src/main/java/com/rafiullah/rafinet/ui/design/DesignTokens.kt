package com.rafiullah.rafinet.ui.design

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.ui.theme.Inter
import com.rafiullah.rafinet.ui.theme.PlusJakartaSans
import com.rafiullah.rafinet.ui.theme.Vazirmatn

/**
 * RafiNet Central Design Tokens
 * Strictly enforced across all screens:
 * - Spacing scale: 4, 8, 12, 16, 24, 32 dp ONLY
 * - Icon sizes: 20 (inline), 24 (default), 32 (feature) dp
 * - Component sizes: button 52dp, row min 64dp, card radius 20dp, screen padding 16dp
 * - Typography scale: 6 styles (Title 24sp, Heading 20sp, Body 16sp, Label 14sp, Caption 12sp, Monospaced 12sp)
 */
object AppSpacing {
    val xs: Dp = 4.dp
    val sm: Dp = 8.dp
    val md: Dp = 12.dp
    val lg: Dp = 16.dp
    val xl: Dp = 24.dp
    val xxl: Dp = 32.dp
}

object AppIconSize {
    val inline: Dp = 20.dp
    val default: Dp = 24.dp
    val feature: Dp = 32.dp
}

object AppDimensions {
    val buttonHeight: Dp = 52.dp
    val rowMinHeight: Dp = 64.dp
    val cardCornerRadius: Dp = 20.dp
    val screenPadding: Dp = 16.dp
    val touchTargetMin: Dp = 48.dp
}

object AppTypography {
    val title: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    )

    val heading: TextStyle = TextStyle(
        fontFamily = PlusJakartaSans,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    )

    val body: TextStyle = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 22.sp
    )

    val label: TextStyle = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 18.sp
    )

    val caption: TextStyle = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    val code: TextStyle = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )

    /**
     * Helper for Pashto/Dari (RTL) typography adjustment with Vazirmatn and +1sp line height
     */
    fun forLanguage(baseStyle: TextStyle, isRtlLanguage: Boolean): TextStyle {
        return if (isRtlLanguage) {
            baseStyle.copy(
                fontFamily = Vazirmatn,
                lineHeight = (baseStyle.lineHeight.value + 1).sp
            )
        } else {
            baseStyle
        }
    }
}
