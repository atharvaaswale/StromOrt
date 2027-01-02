package com.unreal.stromort.fragments

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.OnMapReadyCallback
import com.google.android.gms.maps.SupportMapFragment
import com.google.android.gms.maps.model.BitmapDescriptor
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.color.MaterialColors
import com.unreal.stromort.R
import com.unreal.stromort.databinding.FragmentMapBinding
import com.unreal.stromort.domain.model.Connector
import com.unreal.stromort.domain.model.Station
import com.unreal.stromort.ui.ExploreUiState
import com.unreal.stromort.ui.ExploreViewModel
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@AndroidEntryPoint
class MapFragment : Fragment(), OnMapReadyCallback {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ExploreViewModel by activityViewModels()

    private var googleMap: GoogleMap? = null
    private var renderedStations: List<Station>? = null
    private var selectedStationId: Int? = null
    private var lastCenteredCoords: Pair<Double, Double>? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val mapFragment = childFragmentManager.findFragmentById(R.id.map_container)
            as? SupportMapFragment
            ?: SupportMapFragment.newInstance().also { fragment ->
                childFragmentManager.beginTransaction()
                    .replace(R.id.map_container, fragment)
                    .commitNow()
            }
        mapFragment.getMapAsync(this)

        binding.btnPreviewDetails.setOnClickListener { navigateToSelectedStationDetail() }
        binding.btnPreviewClose.setOnClickListener { hidePreview() }

        observeUiState()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderState(state)
                }
            }
        }
    }

    private fun renderState(state: ExploreUiState) {
        if (state.filteredStations != renderedStations) {
            renderMarkers(state.filteredStations)
        }
        renderPreview(state.filteredStations)
        centerCameraIfNeeded(state.currentLat, state.currentLng)
    }

    private fun renderMarkers(stations: List<Station>) {
        val map = googleMap ?: return
        map.clear()
        stations.forEach { station ->
            if (!station.latitude.isFinite() || !station.longitude.isFinite()) return@forEach
            if (station.latitude !in -90.0..90.0 || station.longitude !in -180.0..180.0) return@forEach
            /*val hue = if (station.isOperational) {
                BitmapDescriptorFactory.HUE_GREEN
            } else {
                BitmapDescriptorFactory.HUE_ORANGE
            }*/
            val customIcon = requireContext().bitmapDescriptorFromVector(R.drawable.ic_marker)
            val marker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(station.latitude, station.longitude))
                    .title(station.name)
                    .icon(customIcon)
            )
            marker?.tag = station.id
        }
        renderedStations = stations
    }

    private fun renderPreview(stations: List<Station>) {
        val binding = _binding ?: return
        val station = selectedStationId?.let { id ->
            stations.firstOrNull { it.id == id }
        }
        if (station == null) {
            if (selectedStationId != null) selectedStationId = null
            binding.cardPreview.isVisible = false
            return
        }

        binding.tvPreviewName.text = station.name

        val distanceKm = station.distanceKm
        if (distanceKm != null) {
            binding.rowPreviewDistance.isVisible = true
            binding.tvPreviewDistance.text =
                String.format(Locale.US, "%.1f km away", distanceKm)
        } else {
            binding.rowPreviewDistance.isVisible = false
        }

        val operational = station.isOperational
        val pillBackgroundAttr = if (operational) {
            com.google.android.material.R.attr.colorPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorSecondaryContainer
        }
        binding.cardPreviewStatusPill.setCardBackgroundColor(
            MaterialColors.getColor(binding.cardPreviewStatusPill, pillBackgroundAttr)
        )

        val dotColorAttr = if (operational) {
            ContextCompat.getColor(requireContext(), R.color.dark_green)
        } else {
            ContextCompat.getColor(requireContext(), R.color.dark_orange)
        }
        binding.viewPreviewStatusDot.setCardBackgroundColor(
            dotColorAttr
        )

        binding.tvPreviewStatusPill.text = buildConnectorSummary(station)
        val pillTextColorAttr = if (operational) {
            com.google.android.material.R.attr.colorOnPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorOnSecondaryContainer
        }
        binding.tvPreviewStatusPill.setTextColor(
            MaterialColors.getColor(binding.tvPreviewStatusPill, pillTextColorAttr)
        )

        val maxPowerKw = station.maxPowerKw
        if (maxPowerKw > 0.0) {
            binding.cardPreviewPowerPill.isVisible = true
            binding.tvPreviewPower.text = "${maxPowerKw.toInt()} kW"
        } else {
            binding.cardPreviewPowerPill.isVisible = false
        }

        binding.cardPreview.isVisible = true
    }

    private fun buildConnectorSummary(station: Station): String {
        val connectors = station.connectors
        if (station.isOperational) {
            val totalQuantity = connectors.sumOf { it.quantity }
            if (totalQuantity > 0) {
                val types = connectorTypes(connectors)
                return if (types.isNotBlank()) {
                    "$totalQuantity pts • $types"
                } else {
                    "$totalQuantity pts"
                }
            }
            return station.statusText.takeIf { it.isNotBlank() }
                ?: getString(R.string.operational)
        }

        val available = connectors.filter { it.isOperational }
        val availableQuantity = available.sumOf { it.quantity }
        if (availableQuantity > 0) {
            val types = connectorTypes(available)
            return if (types.isNotBlank()) {
                "$availableQuantity Available $types"
            } else {
                "$availableQuantity Available"
            }
        }
        return station.statusText.takeIf { it.isNotBlank() }
            ?: getString(R.string.unavailable)
    }

    private fun connectorTypes(connectors: List<Connector>): String =
        connectors.map { connector ->
            when {
                connector.typeName.contains("CCS", ignoreCase = true) -> "CCS"
                connector.typeName.contains("Type 2", ignoreCase = true) -> "Type 2"
                else -> connector.typeName.trim()
            }
        }.filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")

    private fun hidePreview() {
        selectedStationId = null
        _binding?.cardPreview?.isVisible = false
    }

    private fun selectedStation(): Station? {
        val id = selectedStationId ?: return null
        return viewModel.uiState.value.filteredStations.firstOrNull { it.id == id }
    }

    private fun navigateToSelectedStationDetail() {
        val station = selectedStation() ?: return
        val navController = findNavController()
        if (navController.currentDestination?.id == R.id.mapFragment) {
            navController.navigate(
                MapFragmentDirections.actionMapFragmentToDetailFragment(station.id)
            )
        }
    }

    private fun centerCameraIfNeeded(latitude: Double, longitude: Double) {
        val map = googleMap ?: return
        val coords = latitude to longitude
        if (coords == lastCenteredCoords) return
        lastCenteredCoords = coords
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(LatLng(latitude, longitude), DEFAULT_ZOOM)
        )
    }

    override fun onMapReady(map: GoogleMap) {
        googleMap = map
        applyNightStyleIfNeeded(map)

        map.setOnMarkerClickListener { marker ->
            val stationId = marker.tag as? Int
            if (stationId != null) {
                selectedStationId = stationId
                renderPreview(viewModel.uiState.value.filteredStations)
            }
            true
        }
        map.setOnMapClickListener { hidePreview() }

        updateMyLocationEnabled()
        renderedStations = null
        renderState(viewModel.uiState.value)
    }

    private fun applyNightStyleIfNeeded(map: GoogleMap) {
        val nightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        if (nightMask != Configuration.UI_MODE_NIGHT_YES) return
        val context = context ?: return
        try {
            MapStyleOptions.loadRawResourceStyle(context, R.raw.map_style_dark)?.let { style ->
                map.setMapStyle(style)
            }
        } catch (_: Resources.NotFoundException) {
            // Keep the default map style if the raw resource cannot be loaded.
        }
    }

    private fun updateMyLocationEnabled() {
        val map = googleMap ?: return
        val granted = hasLocationPermission()
        try {
            map.isMyLocationEnabled = granted
        } catch (_: SecurityException) {
            map.isMyLocationEnabled = false
        }
    }

    private fun hasLocationPermission(): Boolean {
        val context = context ?: return false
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

    override fun onResume() {
        super.onResume()
        updateMyLocationEnabled()
    }

    override fun onDestroyView() {
        googleMap = null
        renderedStations = null
        selectedStationId = null
        lastCenteredCoords = null
        super.onDestroyView()
        _binding = null
    }

    companion object {
        private const val DEFAULT_ZOOM = 13f
    }


    fun Context.bitmapDescriptorFromVector(
        @DrawableRes vectorResId: Int,
        widthDp: Int = 26,  // Default reduced width in dp
        heightDp: Int = 30  // Default reduced height in dp
    ): BitmapDescriptor? {
        val drawable = ContextCompat.getDrawable(this, vectorResId) ?: return null

        // Convert dp to pixels based on screen density
        val density = resources.displayMetrics.density
        val widthPx = (widthDp * density).roundToInt()
        val heightPx = (heightDp * density).roundToInt()

        drawable.setBounds(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)

        val canvas = Canvas(bitmap)
        drawable.draw(canvas)

        return BitmapDescriptorFactory.fromBitmap(bitmap)
    }

}
