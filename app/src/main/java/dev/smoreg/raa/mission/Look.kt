package dev.smoreg.raa.mission

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/** Cosine similarity of two embeddings: 1 is the same picture, unrelated scenes sit well below. */
fun similarity(a: FloatArray, b: FloatArray): Float {
    var dot = 0f
    var na = 0f
    var nb = 0f
    for (i in a.indices) {
        dot += a[i] * b[i]
        na += a[i] * a[i]
        nb += b[i] * b[i]
    }
    return if (na == 0f || nb == 0f) 0f else dot / sqrt(na * nb)
}

/** How much a frame looks like a thing: the best match among the shots taken of it. */
fun likeness(frame: FloatArray, shots: List<FloatArray>): Float = shots.maxOfOrNull { similarity(frame, it) } ?: 0f

/** Shots of one thing packed for the database: count, size, then the floats. */
fun packShots(shots: List<FloatArray>): ByteArray {
    val size = shots.first().size
    val buffer = ByteBuffer.allocate(8 + shots.size * size * 4).order(ByteOrder.LITTLE_ENDIAN)
    buffer.putInt(shots.size).putInt(size)
    shots.forEach { s -> s.forEach(buffer::putFloat) }
    return buffer.array()
}

fun unpackShots(bytes: ByteArray): List<FloatArray> {
    val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    val count = buffer.int
    val size = buffer.int
    return List(count) { FloatArray(size) { buffer.float } }
}

/**
 * Where to draw the line for one thing, from how alike the rest of the room looked ([elsewhere],
 * the highest likeness seen while pointing away) and how alike the thing itself looked ([itself]).
 * Null when the two are too close to tell apart. The line sits below the middle: a dark bathroom at
 * 7 am makes the thing look less like its daytime shots, not more like anything else.
 */
fun lineBetween(elsewhere: Float, itself: Float): Float? =
    if (itself - elsewhere < MIN_GAP) null else elsewhere + (itself - elsewhere) * LINE_AT

/** Below this gap a thing looks too much like everything else to stop an alarm. */
const val MIN_GAP = 0.08f
private const val LINE_AT = 0.4f

/**
 * Fills while frames look like the thing and drains when they stop, so a glance in passing does
 * not count: about a second of steady looking does.
 */
class LookDetector(private val holdMs: Float = 1000f, private val drainMs: Float = 500f) {
    var progress = 0f
        private set
    val done get() = progress >= 1f

    fun feed(seen: Boolean, dtMs: Long) {
        progress = if (seen) {
            (progress + dtMs / holdMs).coerceAtMost(1f)
        } else {
            max(0f, progress - dtMs / drainMs)
        }
    }
}
