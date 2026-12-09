package com.ariful.euthopiar.update

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ariful.euthopiar.ui.theme.AvoColors
import com.ariful.euthopiar.ui.theme.LocalAccentColor
import java.util.Locale

@Composable
fun UpdateAvailableBanner(
    uiState: UpdateUiState,
    onOpenDialog: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    val config = extractConfig(uiState.phase)
    val visible = uiState.bannerVisible && !uiState.dialogVisible && config != null

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        if (config != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(top = 66.dp, start = 20.dp, end = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xEB0E1320))
                        .border(1.dp, AvoColors.GlassBorderStrong, RoundedCornerShape(50))
                        .clickable { onOpenDialog() }
                        .padding(start = 14.dp, end = 10.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Update v${config.latestVersion} available · Tap to view",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable { onDismissBanner() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss update notice",
                            tint = AvoColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UpdateDialog(
    uiState: UpdateUiState,
    onStartUpdate: () -> Unit,
    onRetry: () -> Unit,
    onDismissLater: () -> Unit,
    onPermissionReturned: () -> Unit
) {
    if (!uiState.dialogVisible) return

    val context = LocalContext.current
    val accent = LocalAccentColor.current
    val phase = uiState.phase
    val config = extractConfig(phase)
    val isMandatory = isPhaseMandatory(phase)

    val unknownSourcesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        onPermissionReturned()
    }

    Dialog(
        onDismissRequest = {
            if (!isMandatory) onDismissLater()
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory,
            usePlatformDefaultWidth = false
        )
    ) {
        if (isMandatory) {
            BackHandler(enabled = true) {
                // Prevent navigating back into main app while mandatory update is active
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isMandatory) Color(0xF505070B) else Color(0xCC04060A)
                )
                .clickable(enabled = !isMandatory) { onDismissLater() }
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF151926), Color(0xFF0B0E17))
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = if (isMandatory) accent.copy(alpha = 0.55f) else AvoColors.GlassBorderStrong,
                        shape = RoundedCornerShape(28.dp)
                    )
                    .clickable(enabled = false) {}
                    .heightIn(max = (LocalConfiguration.current.screenHeightDp - 72).coerceAtLeast(320).dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Badge
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            if (phase is UpdatePhase.Error) Color(0x2AEF4444)
                            else accent.copy(alpha = 0.16f)
                        )
                        .border(
                            1.dp,
                            if (phase is UpdatePhase.Error) Color(0x66EF4444)
                            else accent.copy(alpha = 0.45f),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = when (phase) {
                            is UpdatePhase.Error -> Icons.Rounded.Warning
                            is UpdatePhase.Verifying -> Icons.Rounded.Security
                            is UpdatePhase.ReadyToInstall -> Icons.Rounded.VerifiedUser
                            else -> Icons.Rounded.SystemUpdate
                        },
                        contentDescription = null,
                        tint = if (phase is UpdatePhase.Error) Color(0xFFF87171) else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                if (isMandatory) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(accent.copy(alpha = 0.18f))
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "MANDATORY UPDATE REQUIRED",
                            color = Color.White,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }

                // Title & Version Line
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (isMandatory) "Update Required" else "Software Update",
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )

                    if (config != null) {
                        val sizePart = if (config.fileSizeBytes > 0L) {
                            " · ${formatMb(config.fileSizeBytes)}"
                        } else ""
                        Text(
                            text = "${config.appName} v${config.latestVersion} (Build ${config.latestVersionCode}) is available$sizePart",
                            color = AvoColors.TextSecondary,
                            fontSize = 13.sp,
                            textAlign = TextAlign.Center
                        )
                        if (uiState.currentVersionName.isNotBlank()) {
                            Text(
                                text = "Installed: v${uiState.currentVersionName} (${uiState.currentVersionCode})",
                                color = AvoColors.TextMuted,
                                fontSize = 11.5.sp
                            )
                        }
                    }
                }

                // Release Notes Card
                if (config != null && config.releaseNotes.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x6606080E))
                            .border(1.dp, AvoColors.GlassBorder, RoundedCornerShape(16.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "What's New",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = config.releaseNotes,
                                color = Color(0xFFCBD5E1),
                                fontSize = 12.5.sp,
                                lineHeight = 19.sp
                            )
                        }
                    }
                }

                // Dynamic Phase Body
                when (phase) {
                    is UpdatePhase.Downloading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x55000000))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading AVOPLAY.apk...",
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (phase.totalBytes > 0L) "${phase.progressPercent}%" else formatMb(phase.bytesDownloaded),
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            if (phase.totalBytes > 0L) {
                                LinearProgressIndicator(
                                    progress = { (phase.progressPercent / 100f).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                                Text(
                                    text = "${formatMb(phase.bytesDownloaded)} / ${formatMb(phase.totalBytes)}",
                                    color = AvoColors.TextSecondary,
                                    fontSize = 11.5.sp
                                )
                            } else {
                                LinearProgressIndicator(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50)),
                                    color = Color.White,
                                    trackColor = Color.White.copy(alpha = 0.16f)
                                )
                            }
                        }
                    }

                    is UpdatePhase.Verifying -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x2210B981))
                                .border(1.dp, AvoColors.Emerald.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                color = AvoColors.Emerald,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Verifying SHA-256 checksum & signing certificate...",
                                color = Color.White,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    is UpdatePhase.PermissionRequired -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x24F59E0B))
                                .border(1.dp, Color(0x55F59E0B), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Install Permission Required",
                                color = Color(0xFFFDE68A),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Allow \"Install unknown apps\" for AVOPLAY in Android Settings to launch the official package installer.",
                                color = Color(0xFFE2E8F0),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    is UpdatePhase.ReadyToInstall -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x2210B981))
                                .border(1.dp, AvoColors.Emerald.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VerifiedUser,
                                contentDescription = null,
                                tint = AvoColors.Emerald,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "APK integrity & signing certificate verified. Ready to install.",
                                color = AvoColors.Emerald,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    is UpdatePhase.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x26EF4444))
                                .border(1.dp, Color(0x55EF4444), RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Update Error",
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = phase.message,
                                color = Color(0xFFFEE2E2),
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }

                    else -> Unit
                }

                // Action Buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    when (phase) {
                        is UpdatePhase.Available -> {
                            PrimaryActionButton(
                                text = "UPDATE NOW",
                                onClick = onStartUpdate
                            )
                        }

                        is UpdatePhase.PermissionRequired -> {
                            PrimaryActionButton(
                                text = "ALLOW INSTALL PERMISSION",
                                onClick = {
                                    val intent = ApkInstaller.buildManageUnknownSourcesIntent(context)
                                    unknownSourcesLauncher.launch(intent)
                                }
                            )
                        }

                        is UpdatePhase.ReadyToInstall -> {
                            PrimaryActionButton(
                                text = "INSTALL NOW",
                                onClick = onStartUpdate
                            )
                        }

                        is UpdatePhase.Error -> {
                            PrimaryActionButton(
                                text = "RETRY",
                                isRetry = true,
                                onClick = onRetry
                            )
                        }

                        is UpdatePhase.Downloading, is UpdatePhase.Verifying -> {
                            Spacer(modifier = Modifier.height(2.dp))
                        }

                        else -> Unit
                    }

                    if (!isMandatory) {
                        TextButton(
                            onClick = onDismissLater,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "LATER",
                                color = AvoColors.TextSecondary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.6.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryActionButton(
    text: String,
    isRetry: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.White,
            contentColor = Color(0xFF050609)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Icon(
            imageVector = if (isRetry) Icons.Rounded.Refresh else Icons.Rounded.Download,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.4.sp
        )
    }
}

private fun extractConfig(phase: UpdatePhase): UpdateConfig? = when (phase) {
    is UpdatePhase.Available -> phase.config
    is UpdatePhase.Downloading -> phase.config
    is UpdatePhase.Verifying -> phase.config
    is UpdatePhase.PermissionRequired -> phase.config
    is UpdatePhase.ReadyToInstall -> phase.config
    is UpdatePhase.Error -> phase.config
    else -> null
}

private fun isPhaseMandatory(phase: UpdatePhase): Boolean = when (phase) {
    is UpdatePhase.Available -> phase.isMandatory
    is UpdatePhase.Downloading -> phase.isMandatory
    is UpdatePhase.Verifying -> phase.isMandatory
    is UpdatePhase.PermissionRequired -> phase.isMandatory
    is UpdatePhase.ReadyToInstall -> phase.isMandatory
    is UpdatePhase.Error -> phase.isMandatory
    else -> false
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0.0 MB"
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.US, "%.1f MB", mb)
}
