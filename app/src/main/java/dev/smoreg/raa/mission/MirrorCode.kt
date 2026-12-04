package dev.smoreg.raa.mission

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.security.SecureRandom

/**
 * The code the phone shows itself in a mirror. A fresh one every ring, so a photo of yesterday's
 * screen is useless. Short alphanumeric text keeps it a version 1 QR: 21 fat modules that the
 * fixed-focus front camera still resolves from arm's length through the mirror and back.
 */
object MirrorCode {
    private const val PREFIX = "RAA"
    private const val DIGITS = 9
    private const val MARGIN = 3

    fun newPayload(): String {
        val random = SecureRandom()
        return PREFIX + (1..DIGITS).joinToString("") { random.nextInt(10).toString() }
    }

    /** One cell per module with a white margin of [MARGIN] modules: the reflection around it is anything but white. */
    fun matrix(payload: String): BitMatrix =
        QRCodeWriter().encode(
            payload,
            BarcodeFormat.QR_CODE,
            0,
            0,
            mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.L, EncodeHintType.MARGIN to MARGIN),
        )
}
