package com.rafiullah.rafinet.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rafiullah.rafinet.R
import com.rafiullah.rafinet.core.model.SplitTunnelMode
import com.rafiullah.rafinet.ui.MainViewModel
import com.rafiullah.rafinet.ui.Screen
import com.rafiullah.rafinet.ui.components.bouncyClickable
import com.rafiullah.rafinet.ui.design.AppCard
import com.rafiullah.rafinet.ui.design.AppDimensions
import com.rafiullah.rafinet.ui.design.AppIconSize
import com.rafiullah.rafinet.ui.design.AppSpacing
import com.rafiullah.rafinet.ui.design.AppSwitch
import com.rafiullah.rafinet.ui.design.AppTypography
import com.rafiullah.rafinet.ui.design.SectionHeader
import com.rafiullah.rafinet.ui.theme.RafiNetTheme

@Composable
fun SplitTunnelingScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val palette = RafiNetTheme.colors
    val settings by viewModel.settings.collectAsState()
    val installedApps by viewModel.installedApps.collectAsState()
    val isLoadingApps by viewModel.isLoadingApps.collectAsState()

    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterChip by remember { mutableIntStateOf(0) } // 0: All, 1: User, 2: System, 3: Selected
    var selectedPackages by remember { mutableStateOf(settings.splitTunnelPackages) }
    var currentMode by remember { mutableStateOf(settings.splitTunnelMode) }
    var showBypassWarning by remember { mutableStateOf(false) }

    val primaryColor = MaterialTheme.colorScheme.primary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val textPrimary = MaterialTheme.colorScheme.onBackground
    val textSecondary = MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(settings) {
        selectedPackages = settings.splitTunnelPackages
        currentMode = settings.splitTunnelMode
    }

    val filteredApps = remember(installedApps, searchQuery, selectedFilterChip, selectedPackages) {
        installedApps.filter { app ->
            val matchesSearch = app.appName.contains(searchQuery, ignoreCase = true) ||
                app.packageName.contains(searchQuery, ignoreCase = true)

            val matchesFilter = when (selectedFilterChip) {
                1 -> !app.isSystemApp
                2 -> app.isSystemApp
                3 -> selectedPackages.contains(app.packageName)
                else -> true
            }
            matchesSearch && matchesFilter
        }
    }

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

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.navigateTo(Screen.SETTINGS) },
                    modifier = Modifier
                        .size(AppDimensions.touchTargetMin)
                        .testTag("split_tunnel_back_btn")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(AppSpacing.xs))

                SectionHeader(
                    title = stringResource(R.string.split_title),
                    subtitle = stringResource(R.string.split_subtitle),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // 3-Option Segmented Cards
            Column(
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                SplitModeCard(
                    title = stringResource(R.string.split_mode_all),
                    subtitle = "All device applications route through RafiNet encrypted tunnel",
                    isSelected = currentMode == SplitTunnelMode.ALL,
                    modifier = Modifier.testTag("split_mode_all"),
                    onClick = {
                        currentMode = SplitTunnelMode.ALL
                        viewModel.updateSplitTunnelSettings(SplitTunnelMode.ALL, selectedPackages)
                    }
                )

                SplitModeCard(
                    title = stringResource(R.string.split_mode_include),
                    subtitle = "Only selected applications route through RafiNet tunnel",
                    isSelected = currentMode == SplitTunnelMode.INCLUDE,
                    modifier = Modifier.testTag("split_mode_include"),
                    onClick = {
                        currentMode = SplitTunnelMode.INCLUDE
                        viewModel.updateSplitTunnelSettings(SplitTunnelMode.INCLUDE, selectedPackages)
                    }
                )

                SplitModeCard(
                    title = stringResource(R.string.split_mode_exclude),
                    subtitle = "Selected applications bypass RafiNet directly to ISP network",
                    isSelected = currentMode == SplitTunnelMode.EXCLUDE,
                    modifier = Modifier.testTag("split_mode_exclude"),
                    onClick = {
                        currentMode = SplitTunnelMode.EXCLUDE
                        if (settings.killSwitchEnabled) showBypassWarning = true
                        viewModel.updateSplitTunnelSettings(SplitTunnelMode.EXCLUDE, selectedPackages)
                    }
                )
            }

            Spacer(modifier = Modifier.height(AppSpacing.md))

            // Search Bar & Scrollable Filter Chips
            if (currentMode != SplitTunnelMode.ALL) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.split_search),
                            color = textSecondary,
                            style = AppTypography.caption,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(AppIconSize.default)
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(AppDimensions.cardCornerRadius),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = palette.glassSurfaceStrong,
                        unfocusedContainerColor = palette.glassSurfaceStrong,
                        focusedBorderColor = primaryColor,
                        unfocusedBorderColor = palette.glassBorderBottom
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("split_search_input")
                )

                Spacer(modifier = Modifier.height(AppSpacing.sm))

                val filterChips = listOf(
                    "All Apps",
                    "User Apps",
                    "System Apps",
                    "Selected (${selectedPackages.size})"
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    itemsIndexed(filterChips) { index, label ->
                        val isSelected = selectedFilterChip == index
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = if (isSelected) primaryColor.copy(alpha = 0.16f) else palette.glassSurfaceStrong,
                            border = BorderStroke(
                                1.dp,
                                if (isSelected) primaryColor else palette.glassBorderBottom
                            ),
                            modifier = Modifier
                                .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                                .testTag("split_filter_$index")
                                .bouncyClickable { selectedFilterChip = index }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs)
                            ) {
                                Text(
                                    text = label,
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

                Spacer(modifier = Modifier.height(AppSpacing.md))
            }

            // App List
            if (isLoadingApps) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = primaryColor)
                        Spacer(modifier = Modifier.height(AppSpacing.md))
                        Text(
                            text = "Loading installed applications…",
                            style = AppTypography.caption,
                            color = textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            } else if (currentMode == SplitTunnelMode.ALL) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                        .padding(bottom = 96.dp)
                ) {
                    Text(
                        text = "Split tunneling disabled. All device traffic routes through RafiNet.",
                        style = AppTypography.label,
                        color = textSecondary,
                        textAlign = TextAlign.Center,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(AppSpacing.xxl)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
                    contentPadding = PaddingValues(bottom = 176.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .navigationBarsPadding()
                ) {
                    items(filteredApps, key = { it.packageName }) { app ->
                        val isChecked = selectedPackages.contains(app.packageName)
                        AppCard(
                            onClick = {
                                val updated = selectedPackages.toMutableSet()
                                if (isChecked) updated.remove(app.packageName) else updated.add(app.packageName)
                                selectedPackages = updated
                                viewModel.updateSplitTunnelSettings(currentMode, updated)
                            },
                            contentPadding = PaddingValues(AppSpacing.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = primaryColor.copy(alpha = 0.12f),
                                        modifier = Modifier.size(AppDimensions.touchTargetMin)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.Apps,
                                                contentDescription = null,
                                                tint = primaryColor,
                                                modifier = Modifier.size(AppIconSize.default)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(AppSpacing.md))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = app.appName,
                                            style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                                            color = textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = app.packageName,
                                            style = AppTypography.caption,
                                            color = textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                AppSwitch(
                                    checked = isChecked,
                                    onCheckedChange = { checked ->
                                        val updated = selectedPackages.toMutableSet()
                                        if (checked) updated.add(app.packageName) else updated.remove(app.packageName)
                                        selectedPackages = updated
                                        viewModel.updateSplitTunnelSettings(currentMode, updated)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Frosted Sticky Action Bar above Floating Glass Bottom Nav
        if (currentMode != SplitTunnelMode.ALL) {
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = AppDimensions.screenPadding)
                    .padding(bottom = 88.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = palette.glassSurfaceStrong,
                    border = BorderStroke(1.dp, palette.glassBorderBottom),
                    shadowElevation = if (palette.isLight) 8.dp else 0.dp,
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.lg, vertical = AppSpacing.xs),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedPackages.size} apps selected",
                            style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                            color = textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs)) {
                            TextButton(
                                onClick = {
                                    val allPkgs = installedApps.map { it.packageName }.toSet()
                                    selectedPackages = allPkgs
                                    viewModel.updateSplitTunnelSettings(currentMode, allPkgs)
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                                    .testTag("split_select_all_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.split_select_all),
                                    style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = primaryColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            TextButton(
                                onClick = {
                                    selectedPackages = emptySet()
                                    viewModel.updateSplitTunnelSettings(currentMode, emptySet())
                                },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                                    .testTag("split_clear_all_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.split_clear_all),
                                    style = AppTypography.caption.copy(fontWeight = FontWeight.SemiBold),
                                    color = palette.statusFailed,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Kill Switch Bypass Warning Dialog
        if (showBypassWarning) {
            AlertDialog(
                onDismissRequest = { showBypassWarning = false },
                icon = {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = palette.statusConnecting
                    )
                },
                title = { Text("Kill Switch Bypass Warning", fontWeight = FontWeight.Bold) },
                text = {
                    Text(
                        text = "Bypassed applications will communicate directly with your physical ISP network even when the Kill Switch is active. Ensure you trust these applications.",
                        style = AppTypography.caption
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = { showBypassWarning = false },
                        modifier = Modifier.defaultMinSize(minHeight = AppDimensions.touchTargetMin)
                    ) {
                        Text(
                            text = "I Understand",
                            style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                            color = primaryColor
                        )
                    }
                },
                containerColor = surfaceColor,
                titleContentColor = textPrimary,
                textContentColor = textSecondary
            )
        }
    }
}

@Composable
fun SplitModeCard(
    title: String,
    subtitle: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    AppCard(
        onClick = onClick,
        borderColor = if (isSelected) primaryColor.copy(alpha = 0.6f) else RafiNetTheme.colors.glassBorderBottom,
        contentPadding = PaddingValues(AppSpacing.md),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (isSelected) primaryColor else Color.Transparent,
                border = BorderStroke(
                    2.dp,
                    if (isSelected) primaryColor else MaterialTheme.colorScheme.outline
                ),
                modifier = Modifier.size(AppIconSize.inline)
            ) {
                if (isSelected) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(AppSpacing.md)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(AppSpacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = AppTypography.label.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = AppTypography.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

