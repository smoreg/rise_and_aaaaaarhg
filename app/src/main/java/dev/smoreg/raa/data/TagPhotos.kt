package dev.smoreg.raa.data

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.util.UUID

/**
 * Photos of tags, next to the database in device-protected storage: the ringing screen shows them
 * over the lock screen, before the first unlock after a reboot.
 */
object TagPhotos {
    private fun dir(context: Context) = File(context.createDeviceProtectedStorageContext().filesDir, "tags").apply { mkdirs() }

    fun file(context: Context, name: String) = File(dir(context), name)

    /** Saves [picture] as JPEG and returns the name to keep in [QrCode.photo]. */
    fun save(context: Context, picture: Bitmap): String {
        val name = UUID.randomUUID().toString() + ".jpg"
        file(context, name).outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        return name
    }

    fun delete(context: Context, name: String?) {
        if (name != null) file(context, name).delete()
    }
}
