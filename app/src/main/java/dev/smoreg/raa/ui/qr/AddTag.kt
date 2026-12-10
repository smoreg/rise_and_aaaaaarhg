package dev.smoreg.raa.ui.qr

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.smoreg.raa.R
import dev.smoreg.raa.RaaApp
import dev.smoreg.raa.data.QrCode
import dev.smoreg.raa.data.TagPhotos
import dev.smoreg.raa.mission.MIN_GAP
import dev.smoreg.raa.mission.QrScanner
import dev.smoreg.raa.mission.Scan
import dev.smoreg.raa.mission.likeness
import dev.smoreg.raa.mission.lineBetween
import dev.smoreg.raa.mission.packShots
import dev.smoreg.raa.ui.Hint
import dev.smoreg.raa.ui.PrimaryButton
import dev.smoreg.raa.ui.theme.LocalPalette
import dev.smoreg.raa.ui.theme.Type
import kotlinx.coroutines.launch

/** The code has to be out of sight this long before the check read counts: a real second look. */
private const val LOOK_AWAY_MS = 1000L

/**
 * Registers a barcode the user already has. The first read takes a photo; the code is kept only
 * if, after the camera looked away, the same text reads again. A one-off misread never makes it in,
 * and the user sees which of the codes on a package was taken.
 */
@Composable
fun AddCodeFlow(existing: List<QrCode>, onFinished: () -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var first by remember { mutableStateOf<Pair<Scan, Bitmap>?>(null) }
    var lastSeen by remember { mutableLongStateOf(0L) }
    var other by remember { mutableStateOf<Scan?>(null) }
    var duplicate by remember { mutableStateOf(false) }
    var confirmed by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        val f = first
        Hint(stringResource(if (f == null) R.string.scan_own_hint else R.string.code_verify))
        Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(top = 16.dp).clip(RoundedCornerShape(28.dp))) {
            QrScanner(
                onFrame = { frame ->
                    val code = frame.code
                    val now = SystemClock.elapsedRealtime()
                    when {
                        confirmed -> Unit
                        f == null -> if (code != null && frame.picture != null) {
                            duplicate = existing.any { it.payload == code.text }
                            if (!duplicate) {
                                first = code to frame.picture
                                lastSeen = now
                            }
                        }
                        code?.text == f.first.text -> {
                            if (now - lastSeen >= LOOK_AWAY_MS) confirmed = true
                            lastSeen = now
                        }
                        code != null -> other = code
                    }
                },
                torch = false,
                onUnavailable = onFinished,
                modifier = Modifier.fillMaxSize(),
                picture = f == null,
            )
        }
        if (duplicate) Text(stringResource(R.string.code_duplicate), Modifier.padding(top = 10.dp), color = p.scream)
        if (f != null) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Image(f.second.asImageBitmap(), null, Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                Column {
                    Text(stringResource(R.string.code_read_as, formatName(f.first.format.name)), style = Type.title, color = p.ink)
                    other?.let { Hint(stringResource(R.string.code_other, formatName(it.format.name))) }
                }
            }
            TextButton(onClick = { first = null; other = null }) { Text(stringResource(R.string.start_over)) }
        }
    }

    val f = first
    if (confirmed && f != null) {
        NameDialog(onDismiss = onFinished, onSave = { name ->
            scope.launch {
                val photo = TagPhotos.save(context, f.second)
                RaaApp.container.db.qrCodes().insert(
                    QrCode(name = name, payload = f.first.text, generated = false, format = f.first.format.name, photo = photo),
                )
                onFinished()
            }
        })
    }
}

private enum class ThingStage { SHOTS, AWAY, BACK, FAILED, NAMING }

private const val SHOTS = 3
private const val AWAY_MS = 2000L
private const val BACK_HOLD_MS = 1000L
private const val BACK_TIMEOUT_MS = 20_000L
/** Frames without a look this long in a row mean the model does not run on this phone. */
private const val NO_LOOK_FRAMES = 40

/**
 * Teaches the app a thing: [SHOTS] photos from different sides, then how alike the rest of the
 * room looks (pointing away), then the thing again. Its own line is drawn between the two; a thing
 * the camera cannot tell from the room is refused rather than saved to fail at 7 am.
 */
@Composable
fun AddThingFlow(onFinished: () -> Unit) {
    val context = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val shots = remember { mutableStateListOf<Pair<FloatArray, Bitmap>>() }
    var stage by remember { mutableStateOf(ThingStage.SHOTS) }
    var shutter by remember { mutableStateOf(false) }
    var sampling by remember { mutableStateOf(false) }
    var stageStart by remember { mutableLongStateOf(0L) }
    var elsewhere by remember { mutableFloatStateOf(0f) }
    var streakStart by remember { mutableLongStateOf(0L) }
    val streak = remember { mutableStateListOf<Float>() }
    var line by remember { mutableFloatStateOf(0f) }
    var current by remember { mutableFloatStateOf(0f) }
    var noLook by remember { mutableIntStateOf(0) }

    fun restart() {
        shots.clear()
        stage = ThingStage.SHOTS
        sampling = false
        elsewhere = 0f
        streak.clear()
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Hint(
            when (stage) {
                ThingStage.SHOTS -> stringResource(R.string.thing_shots, shots.size + 1, SHOTS)
                ThingStage.AWAY -> stringResource(if (sampling) R.string.thing_away_wait else R.string.thing_away)
                ThingStage.BACK, ThingStage.NAMING -> stringResource(R.string.thing_back)
                ThingStage.FAILED -> stringResource(if (noLook >= NO_LOOK_FRAMES) R.string.thing_no_model else R.string.thing_failed)
            },
        )
        if (stage != ThingStage.FAILED) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).padding(top = 16.dp).clip(RoundedCornerShape(28.dp))) {
                QrScanner(
                    onFrame = { frame ->
                        val look = frame.look
                        val now = SystemClock.elapsedRealtime()
                        if (look == null) {
                            if (++noLook >= NO_LOOK_FRAMES) stage = ThingStage.FAILED
                            return@QrScanner
                        }
                        noLook = 0
                        val refs = shots.map { it.first }
                        when (stage) {
                            ThingStage.SHOTS -> if (shutter && frame.picture != null) {
                                shutter = false
                                shots.add(look to frame.picture)
                                if (shots.size == SHOTS) stage = ThingStage.AWAY
                            }
                            ThingStage.AWAY -> if (sampling) {
                                current = likeness(look, refs)
                                elsewhere = maxOf(elsewhere, current)
                                if (now - stageStart >= AWAY_MS) {
                                    stage = ThingStage.BACK
                                    stageStart = now
                                }
                            }
                            ThingStage.BACK -> {
                                current = likeness(look, refs)
                                if (current >= elsewhere + MIN_GAP) {
                                    if (streak.isEmpty()) streakStart = now
                                    streak.add(current)
                                    if (now - streakStart >= BACK_HOLD_MS) {
                                        lineBetween(elsewhere, streak.sorted()[streak.size / 2])?.let {
                                            line = it
                                            stage = ThingStage.NAMING
                                        }
                                    }
                                } else {
                                    streak.clear()
                                }
                                if (stage == ThingStage.BACK && now - stageStart >= BACK_TIMEOUT_MS) stage = ThingStage.FAILED
                            }
                            else -> Unit
                        }
                    },
                    torch = false,
                    onUnavailable = onFinished,
                    modifier = Modifier.fillMaxSize(),
                    look = true,
                    picture = stage == ThingStage.SHOTS,
                )
            }
        }
        if (shots.isNotEmpty()) {
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shots.forEach { (_, pic) ->
                    Image(pic.asImageBitmap(), null, Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)), contentScale = ContentScale.Crop)
                }
            }
        }
        when (stage) {
            ThingStage.SHOTS -> PrimaryButton(stringResource(R.string.take_shot), { shutter = true }, Modifier.padding(top = 12.dp))
            ThingStage.AWAY -> if (!sampling) {
                PrimaryButton(stringResource(R.string.check_away), {
                    sampling = true
                    stageStart = SystemClock.elapsedRealtime()
                }, Modifier.padding(top = 12.dp))
            }
            ThingStage.BACK -> {
                Hint(stringResource(R.string.thing_like, (current * 100).toInt()), Modifier.padding(top = 12.dp))
                LinearProgressIndicator(
                    progress = { ((current - elsewhere) / MIN_GAP).coerceIn(0f, 1f) },
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    color = p.dawn,
                )
            }
            else -> Unit
        }
        if (shots.isNotEmpty() || stage == ThingStage.FAILED) {
            TextButton(onClick = ::restart, Modifier.padding(top = 4.dp)) { Text(stringResource(R.string.start_over)) }
        }
    }

    if (stage == ThingStage.NAMING) {
        NameDialog(onDismiss = onFinished, onSave = { name ->
            scope.launch {
                val photo = TagPhotos.save(context, shots.first().second)
                RaaApp.container.db.qrCodes().insert(
                    QrCode(
                        name = name,
                        payload = QrCode.newThingPayload(),
                        generated = false,
                        photo = photo,
                        shots = packShots(shots.map { it.first }),
                        line = line,
                    ),
                )
                onFinished()
            }
        })
    }
}
