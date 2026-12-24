package com.ariful.euthopiar.ui.screens

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ariful.euthopiar.ui.components.rememberSpringTapModifier
import kotlinx.coroutines.delay

internal const val HIDDEN_VAULT_PASSCODE = "120"

internal data class HiddenVaultTrack(
    val id: String,
    val title: String,
    val subtitle: String,
    val artist: String,
    val assetFileName: String,
    val durationHintSec: Int
)

internal val HIDDEN_VAULT_TRACKS = listOf(
    HiddenVaultTrack(
        id = "vault_minur_beta",
        title = "মিনুর বেটা",
        subtitle = "Track 01 · Exclusive Vault Audio",
        artist = "ariful506",
        assetFileName = "minur_beta.mp3",
        durationHintSec = 92
    ),
    HiddenVaultTrack(
        id = "vault_srk_ajmal_chapters",
        title = "SRK — আজমালের তিন অধ্যায়",
        subtitle = "Track 02 · Full Chapter Edition",
        artist = "ariful506",
        assetFileName = "srk_ajmal_chapters.mp3",
        durationHintSec = 186
    ),
    HiddenVaultTrack(
        id = "vault_srk_ajmal_chapters_v1",
        title = "SRK — আজমালের তিন অধ্যায় (Remix)",
        subtitle = "Track 03 · Alternate Mix",
        artist = "ariful506",
        assetFileName = "srk_ajmal_chapters_v1.mp3",
        durationHintSec = 131
    ),
    HiddenVaultTrack(
        id = "vault_ajmal_don",
        title = "Ajmal Don",
        subtitle = "Track 04 · Special Cut",
        artist = "ariful506",
        assetFileName = "ajmal_don.mp3",
        durationHintSec = 125
    ),
    HiddenVaultTrack(
        id = "vault_srk_as_milk",
        title = "Don-এর কাহিনি (SRK AS MILK)",
        subtitle = "Track 05 · Bonus Session",
        artist = "ariful506",
        assetFileName = "srk_as_milk_don.mp3",
        durationHintSec = 151
    )
)

@Composable
internal fun HiddenVaultPasswordDialog(
    accent: Color,
    surfaceCardColor: Color,
    controlBgColor: Color,
    hairlineColor: Color,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    var passcodeInput by remember { mutableStateOf("") }
    var showDigits by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun verifyAndUnlock(candidate: String = passcodeInput) {
        if (candidate.trim() == HIDDEN_VAULT_PASSCODE) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            errorMessage = null
            onUnlocked()
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            errorMessage = "Incorrect passcode"
            passcodeInput = ""
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.72f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(26.dp))
                    .background(surfaceCardColor.copy(alpha = 0.98f))
                    .border(1.dp, hairlineColor, RoundedCornerShape(26.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = 0.16f))
                                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Lock, null, tint = accent, modifier = Modifier.size(19.dp))
                        }
                        Column {
                            Text(
                                text = "Private Vault",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Enter passcode to unlock",
                                color = Color.White.copy(alpha = 0.54f),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Close, "Close", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                    }
                }

                // Passcode Input Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(controlBgColor)
                        .border(
                            1.dp,
                            if (errorMessage != null) Color(0xFFF87171).copy(alpha = 0.75f)
                            else if (passcodeInput.isNotEmpty()) accent.copy(alpha = 0.6f)
                            else hairlineColor,
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Outlined.Lock, null, tint = Color.White.copy(alpha = 0.5f), modifier = Modifier.size(18.dp))
                    BasicTextField(
                        value = passcodeInput,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() || it.isLetter() }.take(12)
                            passcodeInput = clean
                            if (errorMessage != null) errorMessage = null
                        },
                        singleLine = true,
                        visualTransformation = if (showDigits) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.NumberPassword,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { verifyAndUnlock() }),
                        cursorBrush = SolidColor(accent),
                        textStyle = TextStyle(
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 4.sp
                        ),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (passcodeInput.isEmpty()) {
                                Text(
                                    text = "Passcode",
                                    color = Color.White.copy(alpha = 0.36f),
                                    fontSize = 14.sp,
                                    letterSpacing = 0.sp
                                )
                            }
                            inner()
                        }
                    )
                    Icon(
                        imageVector = if (showDigits) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = "Toggle visibility",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable { showDigits = !showDigits }
                    )
                }

                AnimatedVisibility(
                    visible = errorMessage != null,
                    enter = fadeIn(tween(150)),
                    exit = fadeOut(tween(150))
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                }

                // Compact Tactile Keypad
                val keyRows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("CLR", "0", "DEL")
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    keyRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { key ->
                                val isAction = key == "CLR" || key == "DEL"
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (isAction) Color.White.copy(alpha = 0.05f) else controlBgColor)
                                        .border(1.dp, hairlineColor, RoundedCornerShape(13.dp))
                                        .then(
                                            rememberSpringTapModifier(
                                                onClick = {
                                                    errorMessage = null
                                                    when (key) {
                                                        "CLR" -> passcodeInput = ""
                                                        "DEL" -> if (passcodeInput.isNotEmpty()) {
                                                            passcodeInput = passcodeInput.dropLast(1)
                                                        }
                                                        else -> if (passcodeInput.length < 12) {
                                                            passcodeInput += key
                                                        }
                                                    }
                                                },
                                                scaleDown = 0.93f
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = when (key) {
                                            "CLR" -> "Clear"
                                            "DEL" -> "⌫"
                                            else -> key
                                        },
                                        color = if (isAction) Color.White.copy(alpha = 0.68f) else Color.White,
                                        fontSize = if (key == "CLR") 12.sp else 17.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                // Unlock Button
                val canUnlock = passcodeInput.isNotEmpty()
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (canUnlock) accent else Color.White.copy(alpha = 0.1f))
                        .then(
                            rememberSpringTapModifier(
                                onClick = { if (canUnlock) verifyAndUnlock() },
                                scaleDown = 0.97f
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Unlock Vault",
                        color = if (canUnlock) Color.Black else Color.White.copy(alpha = 0.4f),
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
internal fun HiddenVaultSubPage(
    accent: Color,
    surfaceCardColor: Color,
    controlBgColor: Color,
    hairlineColor: Color,
    onBack: () -> Unit,
    onLockVault: () -> Unit,
    onPauseBackgroundMusic: () -> Unit
) {
    val context = LocalContext.current
    val tracks = HIDDEN_VAULT_TRACKS

    var activeIndex by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(false) }
    var hasLoadedAny by remember { mutableStateOf(false) }
    var shuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableStateOf("all") } // "off", "all", "one"
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(tracks[0].durationHintSec * 1000L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubSliderPosMs by remember { mutableFloatStateOf(0f) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            val attrs = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()
            setAudioAttributes(attrs, true)
        }
    }

    fun playTrackAt(index: Int, autoPlay: Boolean = true) {
        if (index !in tracks.indices) return
        val track = tracks[index]
        activeIndex = index
        hasLoadedAny = true
        currentPosMs = 0L
        durationMs = track.durationHintSec * 1000L
        if (autoPlay) onPauseBackgroundMusic()

        val uri = Uri.parse("asset:///secret_songs/${track.assetFileName}")
        val item = MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle("Private Vault")
                    .build()
            )
            .build()
        exoPlayer.setMediaItem(item)
        exoPlayer.prepare()
        if (autoPlay) {
            exoPlayer.play()
        } else {
            exoPlayer.pause()
        }
    }

    fun playNextTrack(fromAutoEnd: Boolean = false) {
        if (fromAutoEnd && repeatMode == "one") {
            exoPlayer.seekTo(0L)
            exoPlayer.play()
            return
        }
        val nextIdx = if (shuffleEnabled && tracks.size > 1) {
            val pool = tracks.indices.filter { it != activeIndex }
            pool.random()
        } else if (activeIndex + 1 < tracks.size) {
            activeIndex + 1
        } else if (repeatMode == "all" || !fromAutoEnd) {
            0
        } else {
            exoPlayer.pause()
            exoPlayer.seekTo(0L)
            currentPosMs = 0L
            return
        }
        playTrackAt(nextIdx, autoPlay = true)
    }

    fun playPrevTrack() {
        if (exoPlayer.currentPosition > 3_500L) {
            exoPlayer.seekTo(0L)
            currentPosMs = 0L
            return
        }
        val prevIdx = if (activeIndex - 1 >= 0) activeIndex - 1 else tracks.lastIndex
        playTrackAt(prevIdx, autoPlay = true)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    val realDur = exoPlayer.duration
                    if (realDur > 0L) durationMs = realDur
                } else if (playbackState == Player.STATE_ENDED) {
                    playNextTrack(fromAutoEnd = true)
                }
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            runCatching {
                exoPlayer.stop()
                exoPlayer.release()
            }
        }
    }

    LaunchedEffect(exoPlayer, isPlaying, activeIndex) {
        while (isPlaying) {
            if (!isScrubbing) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            val dur = exoPlayer.duration
            if (dur > 0L) durationMs = dur
            delay(180L)
        }
    }

    val currentTrack = tracks[activeIndex]
    val effectivePosMs = if (isScrubbing) scrubSliderPosMs.toLong() else currentPosMs
    val safeDurationMs = durationMs.coerceAtLeast(1_000L)

    Column(modifier = Modifier.fillMaxSize()) {
        // Custom Top Bar with Lock & Hide action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(controlBgColor)
                    .border(1.dp, hairlineColor, RoundedCornerShape(14.dp))
                    .then(rememberSpringTapModifier(onClick = onBack, scaleDown = 0.88f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = Color.White, modifier = Modifier.size(21.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Private Vault",
                    color = Color.White.copy(alpha = 0.96f),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = "${tracks.size} private offline tracks",
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 11.5.sp
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFFF87171).copy(alpha = 0.14f))
                    .border(1.dp, Color(0xFFF87171).copy(alpha = 0.42f), RoundedCornerShape(50))
                    .then(
                        rememberSpringTapModifier(
                            onClick = {
                                runCatching {
                                    exoPlayer.pause()
                                    exoPlayer.stop()
                                    exoPlayer.clearMediaItems()
                                }
                                onLockVault()
                            },
                            scaleDown = 0.93f
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.Lock, null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(14.dp))
                Text("Lock", color = Color(0xFFFCA5A5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 124.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Now Playing Vault Player Card
            item(key = "vaultHeroPlayer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.16f),
                                    surfaceCardColor
                                )
                            )
                        )
                        .border(1.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(22.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(accent.copy(alpha = 0.42f), controlBgColor)
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isPlaying) {
                                VaultEqualizerBars(accent = Color.White)
                            } else {
                                Icon(Icons.Rounded.MusicNote, null, tint = Color.White, modifier = Modifier.size(26.dp))
                            }
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = currentTrack.title,
                                color = Color.White,
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${currentTrack.artist} · ${currentTrack.subtitle}",
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Seek Slider + Timestamps
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Slider(
                            value = effectivePosMs.toFloat().coerceIn(0f, safeDurationMs.toFloat()),
                            onValueChange = { next ->
                                isScrubbing = true
                                scrubSliderPosMs = next
                            },
                            onValueChangeFinished = {
                                val target = scrubSliderPosMs.toLong().coerceIn(0L, safeDurationMs)
                                if (!hasLoadedAny) {
                                    playTrackAt(activeIndex, autoPlay = false)
                                }
                                exoPlayer.seekTo(target)
                                currentPosMs = target
                                isScrubbing = false
                            },
                            valueRange = 0f..safeDurationMs.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = accent,
                                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                            )
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatVaultDuration(effectivePosMs),
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = formatVaultDuration(safeDurationMs),
                                color = Color.White.copy(alpha = 0.68f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Player Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (shuffleEnabled) accent.copy(alpha = 0.2f) else Color.Transparent)
                                .then(rememberSpringTapModifier(onClick = { shuffleEnabled = !shuffleEnabled }, scaleDown = 0.88f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Shuffle,
                                "Shuffle",
                                tint = if (shuffleEnabled) accent else Color.White.copy(alpha = 0.58f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(controlBgColor)
                                .border(1.dp, hairlineColor, CircleShape)
                                .then(rememberSpringTapModifier(onClick = { playPrevTrack() }, scaleDown = 0.88f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(accent)
                                .then(
                                    rememberSpringTapModifier(
                                        onClick = {
                                            if (!hasLoadedAny) {
                                                playTrackAt(activeIndex, autoPlay = true)
                                            } else if (isPlaying) {
                                                exoPlayer.pause()
                                            } else {
                                                onPauseBackgroundMusic()
                                                exoPlayer.play()
                                            }
                                        },
                                        scaleDown = 0.90f
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.Black,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(controlBgColor)
                                .border(1.dp, hairlineColor, CircleShape)
                                .then(rememberSpringTapModifier(onClick = { playNextTrack(fromAutoEnd = false) }, scaleDown = 0.88f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(24.dp))
                        }

                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (repeatMode != "off") accent.copy(alpha = 0.2f) else Color.Transparent)
                                .then(
                                    rememberSpringTapModifier(
                                        onClick = {
                                            repeatMode = when (repeatMode) {
                                                "off" -> "all"
                                                "all" -> "one"
                                                else -> "off"
                                            }
                                        },
                                        scaleDown = 0.88f
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (repeatMode == "one") Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                contentDescription = "Repeat",
                                tint = if (repeatMode != "off") accent else Color.White.copy(alpha = 0.58f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            item(key = "vaultListLabel") {
                Text(
                    text = "VAULT TRACKS",
                    color = Color.White.copy(alpha = 0.45f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.4.sp,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            itemsIndexed(tracks, key = { _, t -> t.id }) { idx, track ->
                val isSelected = idx == activeIndex && hasLoadedAny
                val rowBg by animateColorAsState(
                    targetValue = if (isSelected) accent.copy(alpha = 0.14f) else surfaceCardColor,
                    animationSpec = tween(220),
                    label = "vaultRowBg-$idx"
                )
                val rowBorder by animateColorAsState(
                    targetValue = if (isSelected) accent.copy(alpha = 0.52f) else hairlineColor,
                    animationSpec = tween(220),
                    label = "vaultRowBorder-$idx"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(rowBg)
                        .border(1.dp, rowBorder, RoundedCornerShape(16.dp))
                        .then(
                            rememberSpringTapModifier(
                                onClick = {
                                    if (isSelected && isPlaying) {
                                        exoPlayer.pause()
                                    } else if (isSelected && !isPlaying) {
                                        onPauseBackgroundMusic()
                                        exoPlayer.play()
                                    } else {
                                        playTrackAt(idx, autoPlay = true)
                                    }
                                },
                                scaleDown = 0.98f
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isSelected) accent.copy(alpha = 0.24f) else controlBgColor)
                            .border(
                                1.dp,
                                if (isSelected) accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.08f),
                                RoundedCornerShape(12.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSelected && isPlaying) {
                            Icon(Icons.Rounded.GraphicEq, null, tint = accent, modifier = Modifier.size(21.dp))
                        } else {
                            Text(
                                text = "%02d".format(idx + 1),
                                color = if (isSelected) accent else Color.White.copy(alpha = 0.72f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = track.title,
                            color = if (isSelected) accent else Color.White.copy(alpha = 0.96f),
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} · ${track.subtitle}",
                            color = Color.White.copy(alpha = 0.54f),
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Text(
                        text = formatVaultDuration(track.durationHintSec * 1000L),
                        color = Color.White.copy(alpha = 0.48f),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium
                    )

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(if (isSelected && isPlaying) accent else Color.White.copy(alpha = 0.09f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Play or pause",
                            tint = if (isSelected && isPlaying) Color.Black else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VaultEqualizerBars(accent: Color) {
    val transition = rememberInfiniteTransition(label = "vaultEq")
    val bars = listOf(0.45f to 360, 0.95f to 280, 0.65f to 420, 0.85f to 310)
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.height(22.dp)
    ) {
        bars.forEachIndexed { idx, (maxFrac, dur) ->
            val anim by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = maxFrac,
                animationSpec = infiniteRepeatable(
                    animation = tween(dur, easing = LinearEasing),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "vaultEqBar-$idx"
            )
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height((22f * anim).dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
        }
    }
}

private fun formatVaultDuration(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L).toInt()
    val min = totalSec / 60
    val sec = totalSec % 60
    return "%d:%02d".format(min, sec)
}
