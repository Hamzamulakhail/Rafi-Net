package com.rafiullah.rafinet.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.core.model.AppLogger
import com.rafiullah.rafinet.core.model.CrashHandler
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

@Composable
fun LogsScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = RafiNetTheme.colors
    val liveLogs by viewModel.liveLogs.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Live, 1: Last Crash, 2: Exit Reasons

    val crashReport = remember(selectedTab) { CrashHandler.getLastCrashReport(context) ?: "No uncaught crash report recorded." }
    val exitReasons = remember(selectedTab) { CrashHandler.getHistoricalExitReasons(context) }
    val lifecycleLogs = remember(selectedTab) { CrashHandler.getPersistentLifecycleLogs(context) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .padding(horizontal = AppDimensions.screenPadding)
        ) {
            Spacer(modifier = Modifier.height(AppSpacing.sm))

            // Header with Back Arrow returning to Settings
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                    modifier = Modifier
                        .size(AppDimensions.touchTargetMin)
                        .testTag("logs_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(AppSpacing.xs))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tunnel Logs & Diagnostics",
                        style = AppTypography.heading.copy(fontWeight = FontWeight.Bold),
                        color = textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Zero payload, zero credentials logged",
                        style = AppTypography.caption,
                        color = textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Frosted Action Pills (accessible 48dp touch targets & 1.3x font scale safe)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm)
            ) {
                LogActionPill(
                    icon = Icons.Default.ContentCopy,
                    label = "Copy",
                    tint = primaryColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("logs_copy_btn"),
                    onClick = {
                        val contentToCopy = when (selectedTab) {
                            0 -> liveLogs.joinToString("\n") { "[${it.formattedTime()}] [${it.level}] ${it.tag}: ${it.message}" } +
                                "\n\n=== PERSISTENT LIFECYCLE LOG ===\n" + lifecycleLogs
                            1 -> crashReport
                            else -> exitReasons
                        }
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("RafiNet Logs", contentToCopy))
                    }
                )

                LogActionPill(
                    icon = Icons.Default.Share,
                    label = "Share",
                    tint = primaryColor,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("logs_share_btn"),
                    onClick = {
                        val contentToShare = when (selectedTab) {
                            0 -> liveLogs.joinToString("\n") { "[${it.formattedTime()}] [${it.level}] ${it.tag}: ${it.message}" }
                            1 -> crashReport
                            else -> exitReasons
                        }
                        val sendIntent = Intent().apply {
                            action = Intent.ACTION_SEND
                            putExtra(Intent.EXTRA_TEXT, contentToShare)
                            type = "text/plain"
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share RafiNet Logs"))
                    }
                )

                LogActionPill(
                    icon = Icons.Default.Delete,
                    label = "Clear",
                    tint = palette.statusFailed,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("logs_clear_btn"),
                    onClick = {
                        when (selectedTab) {
                            0 -> {
                                AppLogger.clearLogs()
                                CrashHandler.clearLifecycleLogs(context)
                            }
                            1 -> CrashHandler.clearCrashReport(context)
                            else -> {}
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Scrollable Segmented Tab Pills (never truncates at 1.3x font scale)
            val tabs = listOf("Live Logs", "Last Crash", "Exit Reasons")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = AppSpacing.md)
            ) {
                itemsIndexed(tabs) { index, title ->
                    val isSelected = selectedTab == index
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) primaryColor.copy(alpha = 0.16f) else palette.glassSurfaceStrong,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) primaryColor else palette.glassBorderBottom
                        ),
                        modifier = Modifier
                            .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                            .testTag("logs_tab_$index")
                            .bouncyClickable { selectedTab = index }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = AppSpacing.lg, vertical = AppSpacing.sm)
                        ) {
                            Text(
                                text = title,
                                style = AppTypography.caption.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) primaryColor else textSecondary,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            AppCard(
                contentPadding = PaddingValues(AppSpacing.md),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .navigationBarsPadding()
                    .padding(bottom = 96.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    when (selectedTab) {
                        0 -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)) {
                                item {
                                    Text(
                                        text = "=== PERSISTENT TUNNEL LIFECYCLE LOG ===",
                                        style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                                        color = primaryColor
                                    )
                                    Text(
                                        text = lifecycleLogs,
                                        style = AppTypography.code,
                                        color = textPrimary,
                                        modifier = Modifier.padding(bottom = AppSpacing.md)
                                    )
                                    Text(
                                        text = "=== REAL-TIME MEMORY LOGS ===",
                                        style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                                        color = primaryColor
                                    )
                                }
                                items(liveLogs) { entry ->
                                    Column {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "[${entry.formattedTime()}]",
                                                style = AppTypography.code,
                                                color = textSecondary
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(
                                                text = "[${entry.level}]",
                                                style = AppTypography.code.copy(fontWeight = FontWeight.Bold),
                                                color = when (entry.level) {
                                                    "ERROR" -> palette.statusFailed
                                                    "WARN" -> palette.statusConnecting
                                                    else -> primaryColor
                                                }
                                            )
                                            Spacer(modifier = Modifier.width(AppSpacing.xs))
                                            Text(
                                                text = entry.tag,
                                                style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                                                color = textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = entry.message,
                                            style = AppTypography.code,
                                            color = textPrimary
                                        )
                                        entry.throwableMessage?.let { err ->
                                            Text(
                                                text = "Ex: $err",
                                                style = AppTypography.code,
                                                color = palette.statusFailed
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        1 -> {
                            LazyColumn {
                                item {
                                    Text(
                                        text = crashReport,
                                        style = AppTypography.code,
                                        color = textPrimary
                                    )
                                }
                            }
                        }
                        2 -> {
                            LazyColumn {
                                item {
                                    Text(
                                        text = exitReasons,
                                        style = AppTypography.code,
                                        color = textPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LogActionPill(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val palette = RafiNetTheme.colors
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = palette.glassSurfaceStrong,
        border = BorderStroke(1.dp, palette.glassBorderBottom),
        modifier = modifier
            .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
            .bouncyClickable(onClick = onClick)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(AppIconSize.inline)
            )
            Spacer(modifier = Modifier.width(AppSpacing.xs))
            Text(
                text = label,
                style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

