package dev.smoreg.raa.ui.qr

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import dev.smoreg.raa.R
import dev.smoreg.raa.data.QrCode
import dev.smoreg.raa.data.TagPhotos
import dev.smoreg.raa.ui.Hint

/** What the tag looks like: its photo, our QR for a generated code, a "?" for an old code without one. */
@Composable
fun TagThumb(tag: QrCode, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val shape = RoundedCornerShape(12.dp)
    val photo = remember(tag.photo) {
        tag.photo?.let { BitmapFactory.decodeFile(TagPhotos.file(context, it).path)?.asImageBitmap() }
    }
    when {
        photo != null -> Image(photo, tag.name, modifier.clip(shape), contentScale = ContentScale.Crop)
        tag.generated -> {
            val matrix = remember(tag.payload) {
                QRCodeWriter().encode(tag.payload, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 1))
            }
            QrImage(matrix, modifier.clip(shape).background(Color.White).padding(4.dp))
        }
        else -> Box(modifier.clip(shape).background(Color.Gray), contentAlignment = Alignment.Center) { Hint("?") }
    }
}

@Composable
fun QrImage(matrix: BitMatrix, modifier: Modifier) {
    Canvas(modifier) {
        val cell = size.minDimension / matrix.width
        for (y in 0 until matrix.height) for (x in 0 until matrix.width) {
            // A hair of overlap so no seams show between neighbouring dark modules.
            if (matrix[x, y]) drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
        }
    }
}

/** "Thing", "Code from the app", "Barcode · DataMatrix". */
@Composable
fun tagKind(tag: QrCode): String = when {
    tag.isThing -> stringResource(R.string.tag_thing)
    tag.generated -> stringResource(R.string.code_generated)
    tag.format != null -> stringResource(R.string.code_registered_as, formatName(tag.format))
    else -> stringResource(R.string.code_registered)
}

/** ZXing's DATA_MATRIX as people write it. */
fun formatName(format: String): String = when (format) {
    "QR_CODE" -> "QR"
    "DATA_MATRIX" -> "DataMatrix"
    "EAN_13" -> "EAN-13"
    "EAN_8" -> "EAN-8"
    "UPC_A" -> "UPC-A"
    "UPC_E" -> "UPC-E"
    "CODE_128" -> "Code 128"
    "ITF" -> "ITF-14"
    "AZTEC" -> "Aztec"
    else -> format
}
