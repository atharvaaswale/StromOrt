package com.unreal.stromort.fragments

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.ImageViewCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.unreal.stromort.R
import com.unreal.stromort.databinding.FragmentExploreBinding
import com.unreal.stromort.domain.model.CitySuggestion
import com.unreal.stromort.ui.CitySuggestionAdapter
import com.unreal.stromort.ui.ExploreEvent
import com.unreal.stromort.ui.ExploreUiState
import com.unreal.stromort.ui.ExploreViewModel
import com.unreal.stromort.ui.StationAdapter
import com.unreal.stromort.ui.StationFilter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class ExploreFragment : Fragment() {

    private var _binding: FragmentExploreBinding? = null
    private val binding get() = _binding!!

    private val viewModel: ExploreViewModel by activityViewModels()
    private lateinit var stationAdapter: StationAdapter
    private lateinit var suggestionAdapter: CitySuggestionAdapter

    private var waitingForLocationSettings = false
    private var locationDialogShowing = false
    private var locationDialog: AlertDialog? = null

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            hasLocationPermission()
        if (granted) {
            viewModel.onLocationPermissionGranted()
        } else {
            viewModel.onLocationPermissionDenied()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExploreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // Apply only top status-bar inset so keyboard never crushes the layout
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val statusBarTop = insets.getInsets(WindowInsetsCompat.Type.statusBars()).top
            v.updatePadding(top = statusBarTop)
            insets
        }

        stationAdapter = StationAdapter(
            onStationClick = { station ->
                val navController = findNavController()
                if (navController.currentDestination?.id == R.id.exploreFragment) {
                    val action = ExploreFragmentDirections.Companion
                        .actionExploreFragmentToDetailFragment(station.id)
                    navController.navigate(action)
                }
            },
            onDirectionsClick = { station ->
                com.unreal.stromort.util.MapUtils.openDirections(requireContext(), station)
            }
        )
        binding.rvStations.adapter = stationAdapter

        suggestionAdapter = CitySuggestionAdapter(::onSuggestionClicked)
        binding.rvSuggestions.adapter = suggestionAdapter
        binding.rvSuggestions.itemAnimator = null

        setupSwipeRefresh()

        binding.btnFilter.setOnClickListener { openFilters() }
        binding.btnRetry.setOnClickListener { viewModel.retry() }

        childFragmentManager.setFragmentResultListener(
            FilterBottomSheetFragment.REQUEST_KEY,
            viewLifecycleOwner
        ) { _, bundle ->
            val filterName = bundle.getString(FilterBottomSheetFragment.RESULT_KEY)
            val filter = StationFilter.entries.firstOrNull { it.name == filterName }
            if (filter != null) viewModel.onFilterSelected(filter)
        }

        binding.etSearch.doAfterTextChanged { text ->
            viewModel.onSearchQueryChanged(text?.toString().orEmpty())
        }

        observeUiState()
        observeEvents()
        requestLocationIfNeeded()
    }

    private fun setupSwipeRefresh() {
        binding.swipeRefresh.setColorSchemeColors(
            MaterialColors.getColor(
                binding.swipeRefresh,
                androidx.appcompat.R.attr.colorPrimary
            )
        )
        binding.swipeRefresh.setProgressBackgroundColorSchemeColor(
            MaterialColors.getColor(
                binding.swipeRefresh,
                com.google.android.material.R.attr.colorSurface
            )
        )
        binding.swipeRefresh.setOnRefreshListener { viewModel.refreshStations() }
    }

    private fun openFilters() {
        if (childFragmentManager.findFragmentByTag(FilterBottomSheetFragment.TAG) != null) return
        hideKeyboard()
        FilterBottomSheetFragment.newInstance(viewModel.uiState.value.selectedFilter)
            .show(childFragmentManager, FilterBottomSheetFragment.TAG)
    }

    private fun requestLocationIfNeeded() {
        if (viewModel.hasLoadedStations) return

        if (hasLocationPermission()) {
            viewModel.onLocationPermissionGranted()
        } else if (!viewModel.hasRequestedLocationPermission) {
            viewModel.markLocationPermissionRequested()
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            requireContext(),
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    private fun onSuggestionClicked(suggestion: CitySuggestion) {
        binding.etSearch.setText("")
        binding.etSearch.clearFocus()
        hideKeyboard()
        binding.cardSuggestions.isVisible = false
        viewModel.onCitySuggestionSelected(suggestion)
    }

    private fun hideKeyboard() {
        val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE)
            as? InputMethodManager
        imm?.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    renderUiState(state)
                }
            }
        }
    }

    private fun renderUiState(state: ExploreUiState) {
        stationAdapter.submitList(state.filteredStations)
        binding.tvCity.text = state.cityName
        suggestionAdapter.submitList(state.suggestions)
        binding.cardSuggestions.isVisible = state.suggestions.isNotEmpty()
        binding.swipeRefresh.isRefreshing = state.isRefreshing

        val showProgress = state.isLoading
        val hasVisibleStations = state.filteredStations.isNotEmpty()
        val hasError = state.error != null
        val showStationList = !state.isLoading && !hasError && hasVisibleStations
        val showStateContainer = !state.isLoading && (hasError || !hasVisibleStations)

        binding.progressLoading.isVisible = showProgress
        binding.swipeRefresh.isVisible = showStationList
        binding.containerState.isVisible = showStateContainer

        if (showStateContainer) {
            renderEmptyOrErrorState(state)
        }

        val filterActive = state.selectedFilter != StationFilter.ALL
        val tintAttr = if (filterActive) {
            androidx.appcompat.R.attr.colorPrimary
        } else {
            com.google.android.material.R.attr.colorOnSurface
        }
        ImageViewCompat.setImageTintList(
            binding.btnFilter,
            ColorStateList.valueOf(MaterialColors.getColor(binding.btnFilter, tintAttr))
        )
    }

    private fun renderEmptyOrErrorState(state: ExploreUiState) {
        val error = state.error
        when {
            error != null -> {
                binding.ivStateIcon.setImageResource(R.drawable.ic_power_station)
                binding.tvStateTitle.text = error.title
                binding.tvStateSubtitle.text = error.message
            }
            state.searchQuery.isNotBlank() || state.selectedFilter != StationFilter.ALL -> {
                binding.ivStateIcon.setImageResource(R.drawable.ic_search)
                binding.tvStateTitle.setText(R.string.no_matches_title)
                binding.tvStateSubtitle.setText(R.string.no_matches_subtitle)
            }
            else -> {
                binding.ivStateIcon.setImageResource(R.drawable.ic_power_station)
                binding.tvStateTitle.setText(R.string.no_stations_title)
                binding.tvStateSubtitle.setText(R.string.no_stations_subtitle)
            }
        }
    }

    private fun observeEvents() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.events.collect { event ->
                    when (event) {
                        ExploreEvent.LocationPermissionDenied -> showPermissionDeniedSnackbar()
                        ExploreEvent.LocationDisabled -> showLocationDisabledDialog()
                        ExploreEvent.LocationUnavailable -> showErrorSnackbar(
                            getString(R.string.location_unavailable_message)
                        )
                        ExploreEvent.ClearSearch -> {
                            binding.etSearch.setText("")
                            binding.etSearch.clearFocus()
                            hideKeyboard()
                        }
                    }
                }
            }
        }
    }

    private fun showErrorSnackbar(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    private fun showPermissionDeniedSnackbar() {
        Snackbar.make(
            binding.root,
            getString(R.string.location_permission_denied_message),
            Snackbar.LENGTH_LONG
        ).setAction(R.string.settings) {
            openAppSettings()
        }.show()
    }

    private fun showLocationDisabledDialog() {
        if (locationDialogShowing) return
        locationDialogShowing = true
        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.location_disabled_title)
            .setMessage(R.string.location_disabled_message)
            .setPositiveButton(R.string.open_location_settings) { _, _ ->
                waitingForLocationSettings = true
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            .setNegativeButton(R.string.use_default_city) { _, _ ->
                viewModel.useDefaultLocation()
            }
            .setOnCancelListener {
                viewModel.useDefaultLocation()
            }
            .create()
        dialog.setOnDismissListener {
            locationDialogShowing = false
            if (locationDialog === dialog) locationDialog = null
        }
        locationDialog = dialog
        dialog.show()
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", requireContext().packageName, null)
        )
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        if (waitingForLocationSettings) {
            waitingForLocationSettings = false
            if (hasLocationPermission()) {
                viewModel.onLocationPermissionGranted()
            } else {
                viewModel.onLocationPermissionDenied()
            }
        }
    }

    override fun onDestroyView() {
        locationDialog?.dismiss()
        locationDialog = null
        super.onDestroyView()
        _binding = null
    }
}
