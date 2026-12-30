package com.unreal.stromort.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unreal.stromort.data.repository.StationRepository
import com.unreal.stromort.domain.model.Station
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ExploreUiState(
    val isLoading: Boolean = false,
    val stations: List<Station> = emptyList(),
    val filteredStations: List<Station> = emptyList(),
    val searchQuery: String = "",
    val errorMessage: String? = null
)

@HiltViewModel
class ExploreViewModel @Inject constructor(
    private val repository: StationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExploreUiState())
    val uiState: StateFlow<ExploreUiState> = _uiState.asStateFlow()

    init {
        loadStations()
    }

    fun loadStations(
        latitude: Double = DEFAULT_LAT,
        longitude: Double = DEFAULT_LNG
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            Log.d("ExploreVM", "Loading stations for $latitude, $longitude")
            repository.getNearbyStations(latitude, longitude)
                .onSuccess { list ->
                    Log.d("ExploreVM", "Loaded ${list.size} stations")
                    _uiState.update { state ->
                        state.copy(
                            isLoading = false,
                            stations = list,
                            filteredStations = filterStations(list, state.searchQuery)
                        )
                    }
                }
                .onFailure { error ->
                    Log.e("ExploreVM", "Failed to load stations", error)
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = error.localizedMessage ?: "Failed to load stations"
                        )
                    }
                }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { state ->
            state.copy(
                searchQuery = query,
                filteredStations = filterStations(state.stations, query)
            )
        }
    }

    private fun filterStations(list: List<Station>, query: String): List<Station> {
        if (query.isBlank()) return list
        val q = query.trim().lowercase()
        return list.filter { station ->
            station.name.lowercase().contains(q) ||
                station.address.lowercase().contains(q) ||
                station.town.lowercase().contains(q)
        }
    }

    companion object {
        // Bengaluru default (matches your city pill); swap to 50.1460, 8.6644 for Frankfurt
        const val DEFAULT_LAT = 12.9716
        const val DEFAULT_LNG = 77.5946
    }
}