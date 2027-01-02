package com.unreal.stromort.fragments

import android.Manifest
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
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
import com.google.android.gms.maps.model.BitmapDescriptorFactory
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.material.color.MaterialColors
import com.unreal.stromort.R
import com.unreal.stromort.databinding.FragmentMapBinding
import com.unreal.stromort.domain.model.Station
import com.unreal.stromort.ui.ExploreUiState
import com.unreal.stromort.ui.ExploreViewModel
import com.unreal.stromort.util.MapUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale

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
        binding.btnPreviewDirections.setOnClickListener {
            selectedStation()?.let { station ->
                MapUtils.openDirections(requireContext(), station)
            }
        }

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
            val hue = if (station.isOperational) {
                BitmapDescriptorFactory.HUE_GREEN
            } else {
                BitmapDescriptorFactory.HUE_ORANGE
            }
            val marker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(station.latitude, station.longitude))
                    .title(station.name)
                    .icon(BitmapDescriptorFactory.defaultMarker(hue))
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
        binding.tvPreviewMeta.text = buildStationMeta(station)

        val operational = station.isOperational
        binding.tvPreviewStatus.text = if (operational) {
            getString(R.string.operational)
        } else {
            station.statusText.takeIf { it.isNotBlank() } ?: getString(R.string.unavailable)
        }
        binding.tvPreviewStatus.setBackgroundResource(
            if (operational) {
                R.drawable.bg_status_operational
            } else {
                R.drawable.bg_status_unavailable
            }
        )
        val statusColorAttr = if (operational) {
            com.google.android.material.R.attr.colorOnPrimaryContainer
        } else {
            com.google.android.material.R.attr.colorOnErrorContainer
        }
        binding.tvPreviewStatus.setTextColor(
            MaterialColors.getColor(binding.tvPreviewStatus, statusColorAttr)
        )
        binding.cardPreview.isVisible = true
    }

    private fun buildStationMeta(station: Station): String {
        val distancePart = station.distanceKm?.let {
            String.format(Locale.US, "%.1f km", it)
        }
        val connectorCount = station.connectors.sumOf { it.quantity }
            .takeIf { it > 0 }
            ?.let { "$it pts" }
        val powerPart = station.maxPowerKw.takeIf { it > 0.0 }?.let {
            "up to ${it.toInt()} kW"
        }
        return listOfNotNull(distancePart, connectorCount, powerPart)
            .joinToString(" • ")
            .ifBlank { station.address }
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
        map.setOnMapClickListener {
            selectedStationId = null
            _binding?.cardPreview?.isVisible = false
        }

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
}
