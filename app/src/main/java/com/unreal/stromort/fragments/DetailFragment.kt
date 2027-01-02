package com.unreal.stromort.fragments

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import com.google.android.material.color.MaterialColors
import com.unreal.stromort.R
import com.unreal.stromort.databinding.FragmentDetailBinding
import com.unreal.stromort.domain.model.Station
import com.unreal.stromort.ui.ConnectorAdapter
import com.unreal.stromort.ui.DetailUiState
import com.unreal.stromort.ui.DetailViewModel
import com.unreal.stromort.util.MapUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class DetailFragment : Fragment() {

    private var _binding: FragmentDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: DetailViewModel by viewModels()
    private val args: DetailFragmentArgs by navArgs()
    private lateinit var connectorAdapter: ConnectorAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        connectorAdapter = ConnectorAdapter()
        binding.rvConnectors.adapter = connectorAdapter

        binding.toolbar.setNavigationOnClickListener {
            val navController = findNavController()
            if (navController.currentDestination?.id == R.id.detailFragment) {
                navController.navigateUp()
            }
        }
        binding.btnBookmark.setOnClickListener { viewModel.toggleBookmark() }
        binding.btnRetry.setOnClickListener { viewModel.retry() }
        binding.btnDirections.setOnClickListener {
            viewModel.uiState.value.station?.let { station ->
                MapUtils.openDirections(requireContext(), station)
            }
        }

        observeUiState()
        viewModel.loadStation(args.stationId)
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

    private fun renderUiState(state: DetailUiState) {
        val station = state.station
        val error = state.error
        val showContent = !state.isLoading && error == null && station != null

        binding.progressLoading.isVisible = state.isLoading
        binding.containerError.isVisible = !state.isLoading && error != null
        binding.scrollContent.isVisible = showContent
        binding.btnDirections.isVisible = showContent
        binding.btnBookmark.isVisible = showContent

        if (!state.isLoading && error != null) {
            binding.tvErrorTitle.text = error.title
            binding.tvErrorSubtitle.text = error.message
        }

        if (!state.isLoading && error == null && station != null) {
            renderStation(station)
            renderBookmark(state.isBookmarked)
        }
    }

    private fun renderStation(station: Station) {
        binding.tvStationName.text = station.name

        val operational = station.isOperational
        binding.tvStatusBadge.text = if (operational) {
            getString(R.string.operational)
        } else {
            station.statusText.takeIf { it.isNotBlank() } ?: getString(R.string.unavailable)
        }
        binding.tvStatusBadge.setBackgroundResource(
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
        binding.tvStatusBadge.setTextColor(
            MaterialColors.getColor(binding.tvStatusBadge, statusColorAttr)
        )

        binding.tvAddress.text = station.address
        binding.tvOperator.text = station.operatorName
        binding.tvUsageType.text = station.usageType

        connectorAdapter.submitList(station.connectors)
        binding.tvNoConnectors.isVisible = station.connectors.isEmpty()

        val usageCost = station.usageCost?.takeIf { it.isNotBlank() }
        binding.cardUsageCost.isVisible = usageCost != null
        binding.tvUsageCost.text = usageCost.orEmpty()

        val accessComments = station.accessComments?.takeIf { it.isNotBlank() }
        binding.cardAccessComments.isVisible = accessComments != null
        binding.tvAccessComments.text = accessComments.orEmpty()

        val generalComments = station.generalComments?.takeIf { it.isNotBlank() }
        binding.cardGeneralComments.isVisible = generalComments != null
        binding.tvGeneralComments.text = generalComments.orEmpty()
    }

    private fun renderBookmark(isBookmarked: Boolean) {
        binding.btnBookmark.setImageResource(
            if (isBookmarked) R.drawable.ic_heart_filled else R.drawable.ic_heart_border
        )
        val tintAttr = if (isBookmarked) {
            androidx.appcompat.R.attr.colorPrimary
        } else {
            com.google.android.material.R.attr.colorOnSurface
        }
        ImageViewCompat.setImageTintList(
            binding.btnBookmark,
            ColorStateList.valueOf(MaterialColors.getColor(binding.btnBookmark, tintAttr))
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
