package com.example.custom.features.shabbat

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import com.example.custom.core.i18n.LanguageRepository
import com.example.custom.core.system.PermissionHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

object ShabbatLocationProvider {

    @SuppressLint("MissingPermission")
    suspend fun refreshAndSaveLocation(context: Context): ResolvedLocation? =
        withContext(Dispatchers.IO) {
            if (!PermissionHelper.hasLocationPermission(context)) return@withContext null

            val location = getFusedLocation(context) ?: getLastKnownFrameworkLocation(context)
                ?: return@withContext null

            val label = resolveCityLabel(context, location.latitude, location.longitude)
            ShabbatRepository.update(context) { cfg ->
                val observedAt = validLocationFixTime(location.time, System.currentTimeMillis())
                if (cfg.locationUpdatedAtMillis > observedAt) return@update cfg
                cfg.copy(
                    latitude = location.latitude,
                    longitude = location.longitude,
                    locationLabel = label,
                    locationUpdatedAtMillis = observedAt
                )
            }
            ResolvedLocation(location.latitude, location.longitude, label)
        }

    @SuppressLint("MissingPermission")
    private suspend fun getFusedLocation(context: Context): Location? {
        return withTimeoutOrNull(8_000L) {
            runCatching {
                val client = LocationServices.getFusedLocationProviderClient(context)
                suspendCancellableCoroutine<Location?> { cont ->
                    val cts = CancellationTokenSource()
                    cont.invokeOnCancellation { cts.cancel() }
                    client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token)
                        .addOnSuccessListener { loc ->
                            if (loc != null) {
                                if (cont.isActive) cont.resume(loc)
                            } else {
                                client.lastLocation
                                    .addOnSuccessListener { last -> if (cont.isActive) cont.resume(last) }
                                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
                            }
                        }
                        .addOnFailureListener {
                            if (cont.isActive) cont.resume(null)
                        }
                }
            }.getOrNull()
        }
    }

    @SuppressLint("MissingPermission")
    private fun getLastKnownFrameworkLocation(context: Context): Location? {
        val lm = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = listOf(
            LocationManager.GPS_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.PASSIVE_PROVIDER
        )
        return providers.mapNotNull { provider ->
            runCatching { lm.getLastKnownLocation(provider) }.getOrNull()
        }.maxByOrNull { it.time }
    }

    private suspend fun resolveCityLabel(context: Context, lat: Double, lon: Double): String {
        val fallback = String.format(Locale.US, "%.3f, %.3f", lat, lon)
        if (!Geocoder.isPresent()) return fallback
        return runCatching {
            val locale = LanguageRepository.effectiveLocale(LanguageRepository.load(context))
            val geocoder = Geocoder(context, locale)
            val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(lat, lon, 1) { list ->
                        if (cont.isActive) cont.resume(list)
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lon, 1).orEmpty()
            }
            val addr = addresses.firstOrNull()
            listOfNotNull(addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea, addr?.countryName)
                .distinct()
                .joinToString(", ")
                .ifBlank { fallback }
        }.getOrDefault(fallback)
    }
}
