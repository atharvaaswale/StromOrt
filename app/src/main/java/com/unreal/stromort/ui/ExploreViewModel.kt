package com.unreal.stromort.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unreal.stromort.R
import com.unreal.stromort.data.location.LocationRepository
import com.unreal.stromort.data.repository.StationRepository
import com.unreal.stromort.domain.model.CitySuggestion
import com.unreal.stromort.domain.model.Station
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

enum class StationFilter(val label: String) {
    ALL("All"),
    OPERATIONAL_ONLY("Operational Only"),
    CCS2("CCS2"),
    TYPE2("Type 2"),
    FAST("Fast (≥ 50 kW)")
}

data class ExploreError(
    val title: String,
    val message: String,
    val isOffline: Boolean = false
)

data class ExploreUiState(
    val isLoading: Boolean = false,
    val isRefreshing: Boolean = false,
    val stations: List<Station> = emptyList(),
    val filteredStations: List<Station> = emptyList(),
    val searchQuery: String = "",
    val cityName: String = ExploreViewModel.DEFAULT_CITY,
    val currentLat: Double = ExploreViewModel.DEFAULT_LAT,
    val currentLng: Double = ExploreViewModel.DEFAULT_LNG,
    val selectedFilter: StationFilter = StationFilter.ALL,
    val suggestions: List<CitySuggestion> = emptyList(),
    val error: ExploreError? = null
)

sealed interface ExploreEvent {
    object LocationDisabled : ExploreEvent
    object LocationPermissionDenied : ExploreEvent
    object LocationUnavailable : ExploreEvent
    object ClearSearch : ExploreEvent
}

@HiltViewModel
class ExploreViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: StationRepository,
    private val locationRepository: LocationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    private val _events = Channel<ExploreEvent>(Channel.BUFFERED)
    val events: Flow<ExploreEvent> = _events.receiveAsFlow()

    private var loadJob: Job? = null
    private var locationJob: Job? = null
    private var searchJob: Job? = null

    private var currentLat = DEFAULT_LAT
    private var currentLng = DEFAULT_LNG

    var hasRequestedLocationPermission: Boolean = false
        private set

    init {
        loadStations()
    }

    fun markLocationPermissionRequested() {
        hasRequestedLocationPermission = true
    }

    fun loadStations(
        latitude: Double = DEFAULT_LAT,
        longitude: Double = DEFAULT_LNG,
        isRefresh: Boolean = false
    ) {
        currentLat = latitude
        currentLng = longitude
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { state ->
                if (isRefresh) {
                    state.copy(
                        isRefreshing = true,
                        error = null,
                        currentLat = latitude,
                        currentLng = longitude
                    )
                } else {
                    state.copy(
                        isLoading = true,
                        isRefreshing = false,
                        error = null,
                        currentLat = latitude,
                        currentLng = longitude
                    )
                }
            }
            Log.d("ExploreVM", "Loading stations for $latitude, $longitude")
            repository.getNearbyStations(latitude, longitude)
                .onSuccess { list ->
                    Log.d("ExploreVM", "Loaded ${list.size} stations")
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            isRefreshing = false,
                            stations = list,
                            filteredStations = filterStations(
                                list,
                                state.searchQuery,
                                state.selectedFilter
                            ),
                            error = null
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) return@onFailure
                    Log.e("ExploreVM", "Failed to load stations", error)
                    val offline = !isNetworkAvailable() || error.isNetworkFailure()
                    val exploreError = if (offline) {
                        ExploreError(
                            title = context.getString(R.string.no_internet_title),
                            message = context.getString(R.string.no_internet_subtitle),
                            isOffline = true
                        )
                    } else {
                        ExploreError(
                            title = context.getString(R.string.load_error_title),
                            message = context.getString(R.string.load_error_subtitle)
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            error = exploreError
                        )
                    }
                }
        }
    }

    fun refreshStations() {
        loadStations(currentLat, currentLng, isRefresh = true)
    }

    fun retry() {
        val state = _uiState.value
        if (state.error != null || state.stations.isEmpty()) {
            loadStations(currentLat, currentLng)
            return
        }
        if (state.searchQuery.isNotBlank() || state.selectedFilter != StationFilter.ALL) {
            _uiState.update {
                it.copy(
                    searchQuery = "",
                    selectedFilter = StationFilter.ALL,
                    filteredStations = filterStations(it.stations, "", StationFilter.ALL),
                    suggestions = emptyList()
                )
            }
            _events.trySend(ExploreEvent.ClearSearch)
        } else {
            loadStations(currentLat, currentLng)
        }
    }

    fun onFilterSelected(filter: StationFilter) {
        _uiState.update { state ->
            state.copy(
                selectedFilter = filter,
                filteredStations = filterStations(state.stations, state.searchQuery, filter)
            )
        }
    }
    var hasLoadedStations = false
        private set

    fun onLocationPermissionGranted() {
        hasLoadedStations = true
        if (!locationRepository.isLocationEnabled()) {
            _events.trySend(ExploreEvent.LocationDisabled)
            return
        }
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            val location = locationRepository.getBestLocation()
            if (location == null) {
                _events.send(ExploreEvent.LocationUnavailable)
                return@launch
            }
            val city = locationRepository.reverseGeocodeCity(
                location.latitude,
                location.longitude
            )
            if (!city.isNullOrBlank()) {
                _uiState.update { it.copy(cityName = city) }
            }
            loadStations(location.latitude, location.longitude)
        }
    }

    fun onLocationPermissionDenied() {
        _events.trySend(ExploreEvent.LocationPermissionDenied)
    }

    fun useDefaultLocation() {
        locationJob?.cancel()
        _uiState.update { it.copy(cityName = DEFAULT_CITY) }
        loadStations(DEFAULT_LAT, DEFAULT_LNG)
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredStations = filterStations(
                    state.stations,
                    query,
                    state.selectedFilter
                )
            )
        }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < MIN_SEARCH_LENGTH) {
            _uiState.update { it.copy(suggestions = emptyList()) }
            return
        }
        searchJob = viewModelScope.launch {
            val suggestions = withContext(Dispatchers.IO) {
                delay(SEARCH_DEBOUNCE_MS)
                locationRepository.searchCities(trimmed)
            }
            if (_uiState.value.searchQuery.trim() == trimmed) {
                _uiState.update { it.copy(suggestions = suggestions) }
            }
        }
    }

    fun onCitySuggestionSelected(suggestion: CitySuggestion) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                cityName = suggestion.displayName,
                searchQuery = "",
                suggestions = emptyList()
            )
        }
        loadStations(suggestion.latitude, suggestion.longitude)
    }

    private fun filterStations(
        list: List<Station>,
        query: String,
        filter: StationFilter
    ): List<Station> {
        val q = query.trim().lowercase()
        return list.filter { station ->
            val matchesQuery = q.isBlank() ||
                station.name.lowercase().contains(q) ||
                station.address.lowercase().contains(q) ||
                station.town.lowercase().contains(q)
            matchesQuery && matchesFilter(station, filter)
        }
    }

    private fun matchesFilter(station: Station, filter: StationFilter): Boolean =
        when (filter) {
            StationFilter.ALL -> true
            StationFilter.OPERATIONAL_ONLY -> station.isOperational
            StationFilter.CCS2 -> station.connectors.any {
                it.typeName.contains("CCS", ignoreCase = true)
            }
            StationFilter.TYPE2 -> station.connectors.any {
                it.typeName.contains("Type 2", ignoreCase = true) &&
                    !it.typeName.contains("CCS", ignoreCase = true)
            }
            StationFilter.FAST -> station.maxPowerKw >= FAST_POWER_KW
        }

    private fun isNetworkAvailable(): Boolean {
        val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return true
        return try {
            val network = connectivityManager.activeNetwork ?: return false
            val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
            capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: SecurityException) {
            true
        }
    }

    private fun Throwable.isNetworkFailure(): Boolean =
        generateSequence(this) { it.cause }.any { it is IOException }

    companion object {
        // Bengaluru default (matches the default city pill); swap to 50.1460, 8.6644 for Frankfurt
        const val DEFAULT_LAT = 12.9716
        const val DEFAULT_LNG = 77.5946
        const val DEFAULT_CITY = "Bengaluru"

        private const val MIN_SEARCH_LENGTH = 2
        private const val SEARCH_DEBOUNCE_MS = 400L
        private const val FAST_POWER_KW = 50.0
    }
}
