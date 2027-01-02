package com.unreal.stromort.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import com.unreal.stromort.domain.model.CitySuggestion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class LocationRepository @Inject constructor(
    @param:ApplicationContext private val context: Context
) {
    private val fusedLocationClient: FusedLocationProviderClient =
        LocationServices.getFusedLocationProviderClient(context)

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @Suppress("DEPRECATION")
    fun isLocationEnabled(): Boolean {
        val locationManager =
            context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
                ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            locationManager.isLocationEnabled
        } else {
            locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getLastKnownLocation(): Location? {
        if (!hasLocationPermission()) return null
        return try {
            fusedLocationClient.lastLocation.awaitResult()
        } catch (e: SecurityException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(timeoutMillis: Long = 8_000L): Location? {
        if (!hasLocationPermission()) return null
        val cancellationTokenSource = CancellationTokenSource()
        return try {
            withTimeoutOrNull(timeoutMillis) {
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellationTokenSource.token
                ).awaitResult()
            }
        } catch (e: SecurityException) {
            null
        } catch (e: Exception) {
            null
        } finally {
            cancellationTokenSource.cancel()
        }
    }

    suspend fun getBestLocation(): Location? =
        getLastKnownLocation() ?: getCurrentLocation()

    suspend fun reverseGeocodeCity(latitude: Double, longitude: Double): String? =
        withContext(Dispatchers.IO) {
            if (!Geocoder.isPresent()) return@withContext null
            try {
                val address = geocode(latitude, longitude).firstOrNull() ?: return@withContext null
                address.locality
                    ?: address.subAdminArea
                    ?: address.adminArea
                    ?: address.featureName
                    ?: address.getAddressLine(0)
            } catch (e: IOException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            } catch (e: Exception) {
                null
            }
        }

    suspend fun searchCities(query: String, limit: Int = 6): List<CitySuggestion> =
        withContext(Dispatchers.IO) {
            val trimmed = query.trim()
            if (trimmed.length < 2 || !Geocoder.isPresent()) return@withContext emptyList()
            try {
                @Suppress("DEPRECATION")
                val results = Geocoder(context, Locale.getDefault())
                    .getFromLocationName(trimmed, limit)
                    .orEmpty()
                results.mapNotNull { address ->
                    val primary = address.locality
                        ?: address.subAdminArea
                        ?: address.adminArea
                        ?: address.featureName
                        ?: return@mapNotNull null
                    val region = address.adminArea
                        ?.takeIf { !it.equals(primary, ignoreCase = true) }
                    val secondary = listOfNotNull(region, address.countryName)
                        .distinct()
                        .joinToString(", ")
                        .takeIf { it.isNotBlank() }
                    CitySuggestion(
                        primaryText = primary,
                        secondaryText = secondary,
                        latitude = address.latitude,
                        longitude = address.longitude
                    )
                }.distinctBy { suggestion ->
                    Triple(
                        suggestion.primaryText.lowercase(Locale.ROOT),
                        suggestion.secondaryText?.lowercase(Locale.ROOT),
                        "${suggestion.latitude.roundToThree()},${suggestion.longitude.roundToThree()}"
                    )
                }
            } catch (e: IOException) {
                emptyList()
            } catch (e: IllegalArgumentException) {
                emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        }

    @Suppress("DEPRECATION")
    private fun geocode(latitude: Double, longitude: Double): List<Address> =
        Geocoder(context, Locale.getDefault()).getFromLocation(latitude, longitude, 1).orEmpty()

    private fun Double.roundToThree(): String =
        String.format(Locale.US, "%.3f", this)

    private suspend fun <T> Task<T>.awaitResult(): T? =
        suspendCancellableCoroutine { continuation ->
            addOnSuccessListener { result ->
                if (continuation.isActive) continuation.resume(result)
            }
            addOnFailureListener {
                if (continuation.isActive) continuation.resume(null)
            }
            addOnCanceledListener {
                if (continuation.isActive) continuation.resume(null)
            }
        }
}
