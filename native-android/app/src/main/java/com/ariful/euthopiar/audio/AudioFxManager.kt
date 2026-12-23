package com.ariful.euthopiar.audio

import android.content.Context
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ariful.euthopiar.data.AppPreferences
import kotlin.math.roundToInt

/**
 * Shared 200% Audio Boost (LoudnessEnhancer) + 5-Band Equalizer engine.
 * Used by both Video Player (NativePlayerActivity) and Music Tab (MusicPlayerController).
 */
object AudioFxManager {
    val PRESETS: List<Pair<String, List<Int>>> = listOf(
        "Flat" to listOf(0, 0, 0, 0, 0),
        "Bass" to listOf(600, 420, 80, 0, 120),
        "Vocal" to listOf(-120, 150, 480, 320, 60),
        "Cinema" to listOf(480, 180, -80, 260, 420),
        "Rock" to listOf(460, 160, -100, 220, 500),
        "Treble" to listOf(-60, 0, 180, 420, 640),
    )

    val BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")

    var boostPercent by mutableIntStateOf(100)
        private set
    var eqEnabled by mutableStateOf(false)
        private set
    var eqPreset by mutableStateOf("Flat")
        private set
    var bandLevelsMb by mutableStateOf(List(5) { 0 })
        private set
    var isAttached by mutableStateOf(false)
        private set

    private var initialized = false
    private var activeSessionId = 0
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var equalizer: Equalizer? = null
    private var minLevelMb = -1500
    private var maxLevelMb = 1500

    fun ensureLoaded(context: Context) {
        if (initialized) return
        initialized = true
        val prefs = AppPreferences(context.applicationContext)
        boostPercent = prefs.getAudioBoostPercent().coerceIn(100, 200)
        eqEnabled = prefs.getEqEnabled()
        eqPreset = prefs.getEqPreset().ifBlank { "Flat" }
        val saved = prefs.getEqBandLevels()
        bandLevelsMb = if (saved.size == 5) saved else List(5) { 0 }
    }

    @Synchronized
    fun attach(context: Context, audioSessionId: Int) {
        ensureLoaded(context)
        if (audioSessionId <= 0) return
        if (audioSessionId == activeSessionId && (loudnessEnhancer != null || equalizer != null)) {
            applyCurrentSettings()
            return
        }
        releaseEffectsOnly()
        activeSessionId = audioSessionId

        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
        }
        runCatching {
            equalizer = Equalizer(0, audioSessionId).also { eq ->
                val range = eq.bandLevelRange
                if (range != null && range.size >= 2) {
                    minLevelMb = range[0].toInt()
                    maxLevelMb = range[1].toInt()
                }
            }
        }
        isAttached = loudnessEnhancer != null || equalizer != null
        applyCurrentSettings()
    }

    @Synchronized
    fun detachIfSession(audioSessionId: Int) {
        if (audioSessionId != 0 && audioSessionId == activeSessionId) {
            releaseEffectsOnly()
        }
    }

    private fun releaseEffectsOnly() {
        runCatching { loudnessEnhancer?.release() }
        loudnessEnhancer = null
        runCatching { equalizer?.release() }
        equalizer = null
        activeSessionId = 0
        isAttached = false
    }

    fun setBoost(context: Context, percent: Int) {
        ensureLoaded(context)
        val clamped = percent.coerceIn(100, 200)
        boostPercent = clamped
        AppPreferences(context.applicationContext).setAudioBoostPercent(clamped)
        applyBoost()
    }

    fun setEqEnabled(context: Context, enabled: Boolean) {
        ensureLoaded(context)
        eqEnabled = enabled
        AppPreferences(context.applicationContext).setEqEnabled(enabled)
        applyEqualizer()
    }

    fun selectPreset(context: Context, presetName: String) {
        ensureLoaded(context)
        val preset = PRESETS.firstOrNull { it.first.equals(presetName, ignoreCase = true) } ?: return
        eqPreset = preset.first
        bandLevelsMb = preset.second
        eqEnabled = preset.first != "Flat" || eqEnabled
        val prefs = AppPreferences(context.applicationContext)
        prefs.setEqPreset(eqPreset)
        prefs.setEqBandLevels(bandLevelsMb)
        prefs.setEqEnabled(eqEnabled)
        applyEqualizer()
    }

    fun setBandLevel(context: Context, bandIndex: Int, levelMb: Int) {
        ensureLoaded(context)
        if (bandIndex !in 0..4) return
        val clamped = levelMb.coerceIn(-1200, 1200)
        val next = bandLevelsMb.toMutableList()
        next[bandIndex] = clamped
        bandLevelsMb = next
        eqPreset = "Custom"
        eqEnabled = true
        val prefs = AppPreferences(context.applicationContext)
        prefs.setEqBandLevels(next)
        prefs.setEqPreset("Custom")
        prefs.setEqEnabled(true)
        applyEqualizer()
    }

    fun resetAll(context: Context) {
        ensureLoaded(context)
        boostPercent = 100
        eqEnabled = false
        eqPreset = "Flat"
        bandLevelsMb = List(5) { 0 }
        val prefs = AppPreferences(context.applicationContext)
        prefs.setAudioBoostPercent(100)
        prefs.setEqEnabled(false)
        prefs.setEqPreset("Flat")
        prefs.setEqBandLevels(bandLevelsMb)
        applyCurrentSettings()
    }

    private fun applyCurrentSettings() {
        applyBoost()
        applyEqualizer()
    }

    private fun applyBoost() {
        val enhancer = loudnessEnhancer ?: return
        val gainMb = ((boostPercent - 100).coerceIn(0, 100) * 10) // 100% -> 0mB, 200% -> +1000mB (~+10dB)
        runCatching {
            enhancer.setTargetGain(gainMb)
            enhancer.enabled = gainMb > 0
        }
    }

    private fun applyEqualizer() {
        val eq = equalizer ?: return
        runCatching {
            eq.enabled = eqEnabled
            val numBands = eq.numberOfBands.toInt().coerceAtLeast(1)
            for (b in 0 until numBands) {
                val mappedIdx = ((b.toFloat() / numBands) * 5f).toInt().coerceIn(0, 4)
                val target = bandLevelsMb.getOrElse(mappedIdx) { 0 }.coerceIn(minLevelMb, maxLevelMb)
                eq.setBandLevel(b.toShort(), target.toShort())
            }
        }
    }
}

@Composable
fun SharedAudioFxPanel(
    context: Context,
    accentColor: Color = Color(0xFFFFFFFF),
    modifier: Modifier = Modifier
) {
    val boost = AudioFxManager.boostPercent
    val enabled = AudioFxManager.eqEnabled
    val preset = AudioFxManager.eqPreset
    val bands = AudioFxManager.bandLevelsMb

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Volume Booster Card (100% - 200%)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Volume Booster",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (boost > 100) "Boosting quiet audio up to 200%" else "Standard output (100%)",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.5.sp
                    )
                }
                Text(
                    text = "$boost%",
                    color = if (boost > 100) accentColor else Color.White.copy(alpha = 0.85f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.ExtraBold,
                    fontFamily = FontFamily.Monospace
                )
            }
            Slider(
                value = boost.toFloat(),
                onValueChange = { AudioFxManager.setBoost(context, it.roundToInt()) },
                valueRange = 100f..200f,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = accentColor,
                    inactiveTrackColor = Color.White.copy(alpha = 0.18f)
                )
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(100, 125, 150, 175, 200).forEach { pct ->
                    val selected = boost == pct
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                            .border(
                                1.dp,
                                if (selected) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.10f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { AudioFxManager.setBoost(context, pct) }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "$pct%",
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        // Built-in 5-Band Equalizer
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "5-Band Equalizer",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Shared with Music & Video players · Preset: $preset",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { AudioFxManager.setEqEnabled(context, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.Black,
                        checkedTrackColor = accentColor,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.8f),
                        uncheckedTrackColor = Color.White.copy(alpha = 0.18f)
                    )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AudioFxManager.PRESETS.forEach { (name, _) ->
                    val selected = preset.equals(name, ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                            .border(
                                1.dp,
                                if (selected) accentColor.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.12f),
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { AudioFxManager.selectPreset(context, name) }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = name,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            AudioFxManager.BAND_LABELS.forEachIndexed { idx, freq ->
                val valMb = bands.getOrElse(idx) { 0 }
                val dbText = "%+.1fdB".format(valMb / 100f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = freq,
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 11.5.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(52.dp)
                    )
                    Slider(
                        value = valMb.toFloat(),
                        onValueChange = { AudioFxManager.setBandLevel(context, idx, it.roundToInt()) },
                        valueRange = -1000f..1000f,
                        modifier = Modifier.weight(1f).height(28.dp),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = if (enabled) accentColor else Color.White.copy(alpha = 0.35f),
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = dbText,
                        color = if (enabled && valMb != 0) Color.White else Color.White.copy(alpha = 0.52f),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(46.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.End)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .clickable { AudioFxManager.resetAll(context) }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = "Reset Audio FX",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
