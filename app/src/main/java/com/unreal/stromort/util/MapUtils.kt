package com.unreal.stromort.util

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.unreal.stromort.R
import com.unreal.stromort.domain.model.Station

object MapUtils {

    private const val GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"

    fun openDirections(context: Context, station: Station) {
        val url = "https://www.google.com/maps/dir/?api=1&destination=" +
            "${station.latitude},${station.longitude}"
        val uri = Uri.parse(url)

        val mapsIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            setPackage(GOOGLE_MAPS_PACKAGE)
        }
        try {
            context.startActivity(mapsIntent)
            return
        } catch (_: ActivityNotFoundException) {
            // Fall through to browser / default handler.
        } catch (_: SecurityException) {
            // Fall through to browser / default handler.
        }

        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.directions_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}
