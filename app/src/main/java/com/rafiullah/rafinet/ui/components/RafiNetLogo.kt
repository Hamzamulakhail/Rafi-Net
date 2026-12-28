package com.rafiullah.rafinet.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

@Composable
fun RafiNetLogo(
    size: Dp = AppIconSize.feature + AppSpacing.xs,
    modifier: Modifier = Modifier
) {
    Image(
        painter = painterResource(id = R.drawable.rafinet_logo_master),
        contentDescription = "RafiNet Logo",
        modifier = modifier.size(size)
    )
}

@Composable
fun RafiNetWordmark(
    logoSize: Dp = AppIconSize.feature,
    fontSize: Int = 18,
    modifier: Modifier = Modifier
) {
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val gradientBrush = Brush.linearGradient(colors = RafiNetTheme.colors.brandGradient)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        RafiNetLogo(size = logoSize)
        Spacer(modifier = Modifier.width(AppSpacing.md))
        Row {
            Text(
                text = "Rafi",
                fontWeight = FontWeight.Bold,
                color = textPrimary,
                fontSize = fontSize.sp
            )
            Text(
                text = "Net",
                fontWeight = FontWeight.Bold,
                style = TextStyle(brush = gradientBrush),
                fontSize = fontSize.sp
            )
        }
    }
}
