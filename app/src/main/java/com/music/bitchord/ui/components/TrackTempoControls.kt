package com.music.bitchord.ui.components

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.ListenTogether
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.TrackTempo
import com.music.bitchord.playback.cast.CastController
import com.music.bitchord.playback.smart.AnalysisStore
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.wear.WearBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private data class TempoSource(val detected: Double?, val tapped: Double?)

/** A tap calibrates the song. Only the step buttons change the normal playback speed setting. */
@Composable
internal fun TrackTempoControls(mediaId: String, player: Player, speed: Float) {
    val party by ListenTogether.state.collectAsStateWithLifecycle()
    val cast by CastController.state.collectAsStateWithLifecycle()
    val watch by WearBridge.watchOutput.collectAsStateWithLifecycle()
    if (party.inParty || cast.casting || watch.active) return
    key(mediaId) {
        val context = LocalContext.current.applicationContext
        val prefs = remember { context.getSharedPreferences("plonker_tempo", Context.MODE_PRIVATE) }
        val id = remember { Uri.encode(mediaId) }
        val source by produceState<TempoSource?>(null, id) {
            value = withContext(Dispatchers.IO) {
                val detected = AnalysisStore { context.filesDir }.load(mediaId)
                    ?.takeIf { it.isUsable }?.bpm?.takeIf { it in 20.0..400.0 }
                val tapped = prefs.getFloat(id, 0f).toDouble().takeIf { it in 20.0..400.0 }
                TempoSource(detected, tapped)
            }
        }
        val loaded = source ?: return@key
        var manual by remember { mutableStateOf(loaded.tapped) }
        var taps by remember(speed) { mutableStateOf(emptyList<Long>()) }
        LaunchedEffect(taps) {
            if (taps.isNotEmpty()) {
                delay(TrackTempo.RESET_MS)
                taps = emptyList()
            }
        }
        val bpm = manual ?: loaded.detected
        val haptics = rememberHaptics()
        val colors = iosMenuColors()
        fun current() = player.currentMediaItem?.mediaId == mediaId &&
            !ListenTogether.state.value.inParty && !CastController.state.value.casting && !WearBridge.watchOutput.value.active
        fun change(rate: Float?) {
            if (rate == null || !current()) return
            haptics.play(Haptic.Select)
            AppSettings.setPlaybackSpeed(rate)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (current()) {
                        haptics.play(Haptic.Select)
                        taps = TrackTempo.tapped(taps, SystemClock.elapsedRealtime())
                        TrackTempo.estimate(taps, speed)?.let { measured ->
                            manual = measured
                            prefs.edit().putFloat(id, measured.toFloat()).apply()
                            taps = emptyList()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.tap_tempo), color = colors.label)
                    val detail = when {
                        taps.isNotEmpty() -> "${taps.size}/${TrackTempo.TAP_COUNT}"
                        bpm != null -> "${(bpm * speed).roundToInt()} BPM"
                        else -> null
                    }
                    if (detail != null) {
                        Text(detail, style = MaterialTheme.typography.labelLarge, color = colors.secondaryLabel)
                    }
                }
            }
            if (manual != null) {
                IconButton(onClick = {
                    manual = null
                    taps = emptyList()
                    prefs.edit().remove(id).apply()
                }) {
                    Icon(SfIcons.Revert, stringResource(R.string.reset_tempo), Modifier.size(18.dp), tint = colors.label)
                }
            }
            if (bpm != null) {
                val slower = TrackTempo.step(bpm, speed, -1)
                val faster = TrackTempo.step(bpm, speed, 1)
                StepButton("−", stringResource(R.string.tempo_slower), slower != null) { change(slower) }
                StepButton("+", stringResource(R.string.tempo_faster), faster != null) { change(faster) }
            }
        }
    }
}
