package dev.smoreg.raa.mission

import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import dev.smoreg.raa.data.QrCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BarcodeDecoderTest {
    /** Renders [format] into a camera-like frame: dark code on light paper with a margin. */
    private fun frame(text: String, format: BarcodeFormat, w: Int, h: Int): ByteArray {
        val m = MultiFormatWriter().encode(text, format, w, h)
        return ByteArray(w * h) { i -> if (m[i % w, i / w]) 20 else 230.toByte() }
    }

    @Test fun readsOurQrPayload() {
        val payload = QrCode.newPayload()
        assertEquals(Scan(payload, BarcodeFormat.QR_CODE), BarcodeDecoder().decode(frame(payload, BarcodeFormat.QR_CODE, 640, 480), 640, 480))
    }

    @Test fun readsSidewaysBarcodeLikeAPortraitCameraSeesIt() {
        // A shampoo barcode held level in portrait arrives rotated in the landscape sensor frame.
        val w = 480
        val h = 640
        val level = frame("4006381333931", BarcodeFormat.EAN_13, h, w)
        val sideways = ByteArray(w * h)
        for (y in 0 until w) for (x in 0 until h) sideways[(h - 1 - x) * w + y] = level[y * h + x]
        assertEquals(Scan("4006381333931", BarcodeFormat.EAN_13), BarcodeDecoder().decode(sideways, w, h))
    }

    @Test fun readsMirrorCodeInItsReflection() {
        // The front camera sees the phone's own screen in a mirror: the code arrives flipped left to right.
        val w = 640
        val h = 480
        val payload = MirrorCode.newPayload()
        val straight = frame(payload, BarcodeFormat.QR_CODE, w, h)
        val flipped = ByteArray(w * h) { i -> straight[(i / w) * w + (w - 1 - i % w)] }
        assertEquals(payload, BarcodeDecoder().decode(flipped, w, h)?.text)
    }

    @Test fun readsMarkingDataMatrixTheSameEveryTime() {
        // A Chestny Znak code: GS1 DataMatrix, group separators between the fields.
        val gs = '\u001d'
        val text = "0104607012345678215Abc!d${gs}91EE10${gs}92dGVzdHRlc3R0ZXN0dGVzdHRlc3Q="
        val image = frame(text, BarcodeFormat.DATA_MATRIX, 640, 480)
        val first = BarcodeDecoder().decode(image, 640, 480)
        assertEquals(BarcodeFormat.DATA_MATRIX, first?.format)
        assertEquals(first, BarcodeDecoder().decode(image, 640, 480))
    }

    @Test fun shortItfAndCode39AreNotRead() {
        // Neither has a real checksum: small print reads as them. ITF-14 on cartons still reads.
        assertNull(BarcodeDecoder().decode(frame("123456", BarcodeFormat.ITF, 640, 480), 640, 480))
        assertNull(BarcodeDecoder().decode(frame("CODE39", BarcodeFormat.CODE_39, 640, 480), 640, 480))
        assertEquals(BarcodeFormat.ITF, BarcodeDecoder().decode(frame("10012345678902", BarcodeFormat.ITF, 640, 480), 640, 480)?.format)
    }

    @Test fun blankFrameIsNothing() {
        assertNull(BarcodeDecoder().decode(ByteArray(640 * 480) { 128.toByte() }, 640, 480))
    }
}
