package com.unreal.stromort.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unreal.stromort.data.repository.StationRepository
import com.unreal.stromort.domain.model.Station
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SavedUiState(
    val isLoading: Boolean = true,
    val stations: List<Station> = emptyList()
)

@HiltViewModel
class SavedViewModel @Inject constructor(
    private val repository: StationRepository
) : ViewModel() {

    val uiState: StateFlow<SavedUiState> = repository.getSavedStations()
        .map { stations ->
            SavedUiState(
                isLoading = false,
                stations = stations
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = SavedUiState()
        )

    fun deleteStation(station: Station) {
        viewModelScope.launch {
            repository.deleteStation(station)
        }
    }

    fun restoreStation(station: Station) {
        viewModelScope.launch {
            repository.saveStation(station)
        }
    }
}
