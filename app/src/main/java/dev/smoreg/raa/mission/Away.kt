package dev.smoreg.raa.mission

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dev.smoreg.raa.data.QrCode
import kotlin.coroutines.resume
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** A point on Earth and how far off the phone said it might be, in metres. */
data class Spot(val lat: Double, val lon: Double, val accuracyM: Float)

/** Farther than this from every code with a known place, a QR alarm takes a shake instead. */
const val AWAY_RADIUS_M = 1000.0

private const val EARTH_RADIUS_M = 6_371_000.0

/**
 * True only when [here] is beyond [AWAY_RADIUS_M] from every place in [codes] even after both
 * fixes' error is counted against the distance. No known places means nothing to be away from.
 */
fun isAway(here: Spot, codes: List<Spot>): Boolean =
    codes.isNotEmpty() && codes.all { metersBetween(here, it) - here.accuracyM - it.accuracyM > AWAY_RADIUS_M }

/** Haversine distance. */
fun metersBetween(a: Spot, b: Spot): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).pow(2)
    return 2 * EARTH_RADIUS_M * asin(sqrt(h))
}

fun QrCode.spot(): Spot? = if (lat != null && lon != null && accuracyM != null) Spot(lat, lon, accuracyM) else null

/** Fine and coarse together: Android 12+ lets the user grant only the coarse one, which is too rough for 1 km. */
val LOCATION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

fun hasLocationPermission(context: Context) =
    LOCATION_PERMISSIONS.any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

private const val FIX_TIMEOUT_MS = 30_000L

/**
 * One current fix from the platform, no Play services. Null when there is no permission, location
 * is off, no fix comes within [FIX_TIMEOUT_MS] or it has no accuracy: a QR alarm then stays a QR alarm.
 */
suspend fun currentSpot(context: Context): Spot? {
    if (!hasLocationPermission(context)) return null
    val manager = context.getSystemService(LocationManager::class.java) ?: return null
    val provider = provider(manager) ?: return null
    val location = withTimeoutOrNull(FIX_TIMEOUT_MS) {
        suspendCancellableCoroutine<Location?> { cont ->
            val cancel = CancellationSignal()
            cont.invokeOnCancellation { cancel.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(manager, provider, cancel, ContextCompat.getMainExecutor(context)) {
                    cont.resume(it)
                }
            } catch (e: SecurityException) {
                // Permission revoked between the check and the request.
                cont.resume(null)
            }
        }
    }
    return location?.takeIf { it.hasAccuracy() }?.let { Spot(it.latitude, it.longitude, it.accuracy) }
}

/** Fused where the platform has it (Wi-Fi works indoors at 7 am), else network, else GPS. */
private fun provider(manager: LocationManager): String? {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && manager.hasProvider(LocationManager.FUSED_PROVIDER)) {
            add(LocationManager.FUSED_PROVIDER)
        }
        add(LocationManager.NETWORK_PROVIDER)
        add(LocationManager.GPS_PROVIDER)
    }
    return candidates.firstOrNull { manager.isProviderEnabled(it) }
}
