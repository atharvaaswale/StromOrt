package com.unreal.stromort.ui

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.unreal.stromort.R
import com.unreal.stromort.data.repository.StationRepository
import com.unreal.stromort.domain.model.Station
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import javax.inject.Inject

data class DetailError(
    val title: String,
    val message: String,
    val isOffline: Boolean = false
)

data class DetailUiState(
    val isLoading: Boolean = true,
    val station: Station? = null,
    val isBookmarked: Boolean = false,
    val error: DetailError? = null
)

@HiltViewModel
class DetailViewModel @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: StationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(DetailUiState())
    val uiState: StateFlow<DetailUiState> = _uiState.asStateFlow()

    private var stationId: Int? = null
    private var loadJob: Job? = null
    private var bookmarkJob: Job? = null

    fun loadStation(stationId: Int) {
        if (this.stationId == stationId &&
            (_uiState.value.isLoading || _uiState.value.station != null)
        ) {
            return
        }
        this.stationId = stationId
        observeBookmark(stationId)
        fetchStation(stationId)
    }

    fun retry() {
        stationId?.let { fetchStation(it) }
    }

    fun toggleBookmark() {
        val station = _uiState.value.station ?: return
        viewModelScope.launch {
            try {
                val isNowBookmarked = repository.toggleBookmark(station)
                _uiState.update { it.copy(isBookmarked = isNowBookmarked) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("DetailVM", "Failed to toggle bookmark", e)
            }
        }
    }

    private fun observeBookmark(stationId: Int) {
        bookmarkJob?.cancel()
        bookmarkJob = viewModelScope.launch {
            repository.getSavedStationIds().collect { savedIds ->
                _uiState.update { it.copy(isBookmarked = stationId in savedIds) }
            }
        }
    }

    private fun fetchStation(stationId: Int) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, error = null) }
            repository.getStationDetail(stationId)
                .onSuccess { station ->
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            station = station,
                            isBookmarked = station.isBookmarked,
                            error = null
                        )
                    }
                }
                .onFailure { error ->
                    if (error is CancellationException) return@onFailure
                    Log.e("DetailVM", "Failed to load station $stationId", error)
                    val offline = !isNetworkAvailable() || error.isNetworkFailure()
                    val detailError = if (offline) {
                        DetailError(
                            title = context.getString(R.string.station_detail_offline_title),
                            message = context.getString(R.string.station_detail_offline_subtitle),
                            isOffline = true
                        )
                    } else {
                        DetailError(
                            title = context.getString(R.string.station_detail_error_title),
                            message = context.getString(R.string.station_detail_error_subtitle)
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            error = detailError
                        )
                    }
                }
        }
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
}
