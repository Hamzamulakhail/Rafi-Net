package com.rafiullah.rafinet.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.BuildConfig
import com.rafiullah.rafinet.core.update.UpdateState
import com.rafiullah.rafinet.core.update.UpdateVersionHelper
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.SettingsGroup
import com.rafiullah.rafinet.ui.design.SettingsRow
import com.rafiullah.rafinet.ui.theme.BrandBlue
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

/**
 * Minimal user-facing software update card.
 * Keeps repository/source configuration strictly out of the user app UI.
 */
@Composable
internal fun UpdatesAndSyncSection(
    viewModel: MainViewModel,
    updateState: UpdateState,
    pillContent: @Composable (label: String, tint: Color, onClick: () -> Unit, modifier: Modifier) -> Unit
) {
    val context = LocalContext.current
    val palette = RafiNetTheme.colors
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    SettingsGroup(title = "Software Update") {
        SettingsRow(
            title = "App Updates",
            subtitle = when (updateState) {
                is UpdateState.Idle -> "v${BuildConfig.VERSION_NAME}"
                is UpdateState.Checking -> "Checking…"
                is UpdateState.UpToDate -> "This is the latest version · v${updateState.currentVersion}"
                is UpdateState.UpdateAvailable -> "New version available · v${updateState.release.versionName}"
                is UpdateState.Downloading -> {
                    val dl = UpdateVersionHelper.formatMb(updateState.downloadedBytes)
                    val tot = UpdateVersionHelper.formatMb(updateState.totalBytes)
                    "$dl / $tot · ${updateState.progressPercent}%"
                }
                is UpdateState.ReadyToInstall -> "New version ready · v${updateState.release.versionName}"
                is UpdateState.Error -> updateState.message
            },
            icon = Icons.Outlined.SystemUpdate,
            iconTint = BrandBlue,
            showDividerBelow = updateState is UpdateState.UpdateAvailable || updateState is UpdateState.Downloading || updateState is UpdateState.ReadyToInstall,
            modifier = Modifier.testTag("settings_app_update_row"),
            onClick = {
                if (updateState !is UpdateState.Checking && updateState !is UpdateState.Downloading) {
                    viewModel.checkForAppUpdate()
                }
            },
            trailingContent = {
                when (updateState) {
                    is UpdateState.Checking -> {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    }
                    is UpdateState.Downloading -> {
                        Text(
                            text = "${updateState.progressPercent}%",
                            style = AppTypography.caption.copy(fontWeight = FontWeight.Bold),
                            color = BrandBlue
                        )
                    }
                    is UpdateState.ReadyToInstall -> {
                        pillContent(
                            "Install",
                            palette.statusProtected,
                            {
                                if (!viewModel.appUpdateManager.canRequestPackageInstalls()) {
                                    Toast.makeText(
                                        context,
                                        "Allow installing updates from RafiNet",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    runCatching {
                                        context.startActivity(viewModel.appUpdateManager.openInstallUnknownAppsSettings())
                                    }
                                } else {
                                    viewModel.installDownloadedUpdate(updateState.apkFile)
                                }
                            },
                            Modifier.testTag("install_update_btn")
                        )
                    }
                    else -> {
                        pillContent(
                            "Check",
                            BrandBlue,
                            { viewModel.checkForAppUpdate() },
                            Modifier.testTag("check_update_btn")
                        )
                    }
                }
            }
        )

        when (updateState) {
            is UpdateState.UpdateAvailable -> {
                val release = updateState.release
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 62.dp, end = 16.dp, bottom = 14.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm)
                ) {
                    if (release.releaseNotes.isNotBlank()) {
                        Text(
                            text = release.releaseNotes,
                            style = AppTypography.caption,
                            color = textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = UpdateVersionHelper.formatMb(release.apkSizeBytes),
                            style = AppTypography.caption,
                            color = textSecondary
                        )
                        Button(
                            onClick = { viewModel.downloadAppUpdate(release) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier.testTag("download_update_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "Download",
                                style = AppTypography.caption.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }
            }
            is UpdateState.Downloading -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 62.dp, end = 16.dp, bottom = 14.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LinearProgressIndicator(
                        progress = { (updateState.progressPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val remaining = (updateState.totalBytes - updateState.downloadedBytes).coerceAtLeast(0L)
                        Text(
                            text = UpdateVersionHelper.formatMb(updateState.downloadedBytes),
                            style = AppTypography.caption,
                            color = textSecondary
                        )
                        Text(
                            text = if (updateState.savedBytes > 0L) {
                                "${UpdateVersionHelper.formatMb(remaining)} left · saved ${UpdateVersionHelper.formatMb(updateState.savedBytes)}"
                            } else {
                                "${UpdateVersionHelper.formatMb(remaining)} left"
                            },
                            style = AppTypography.caption,
                            color = textSecondary
                        )
                    }
                }
            }
            is UpdateState.ReadyToInstall -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 62.dp, end = 16.dp, bottom = 14.dp, top = 4.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = palette.statusProtected.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, palette.statusProtected.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (updateState.savedBytes > 0L) {
                                "Ready to install v${updateState.release.versionName} · saved ${UpdateVersionHelper.formatMb(updateState.savedBytes)}"
                            } else {
                                "Ready to install v${updateState.release.versionName}"
                            },
                            style = AppTypography.caption.copy(fontWeight = FontWeight.Medium),
                            color = palette.statusProtected,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
            else -> Unit
        }
    }
}
