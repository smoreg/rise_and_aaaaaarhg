package dev.smoreg.raa.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.security.SecureRandom

/**
 * A tag that stops a QR alarm: a code (ours or any barcode) or a thing the app learned to recognise.
 * Things have [shots] and [line] and a made-up [payload] that no barcode produces.
 */
@Entity(tableName = "qr_codes")
data class QrCode(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Exact text a scan must produce: our generated `raa:` token or any registered barcode. */
    val payload: String,
    val generated: Boolean,
    val createdAt: Long = System.currentTimeMillis(),
    /** Where the code first stopped an alarm, for "far from codes — shake". Null until then, or after "forget place". */
    val lat: Double? = null,
    val lon: Double? = null,
    val accuracyM: Float? = null,
    /** ZXing format name of a barcode, shown to the user ("DATA_MATRIX"). Null for things and old codes. */
    val format: String? = null,
    /** File name of the photo taken when it was added, see [TagPhotos]. */
    val photo: String? = null,
    /** Embeddings of the shots of a thing, packed. */
    val shots: ByteArray? = null,
    /** Likeness above which a camera frame counts as the thing; measured for this thing when it was added. */
    val line: Float? = null,
) {
    val isThing get() = shots != null

    companion object {
        private const val PREFIX = "raa:"

        fun newThingPayload() = "obj:" + newPayload().removePrefix(PREFIX)

        fun newPayload(): String {
            val bytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return PREFIX + bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
