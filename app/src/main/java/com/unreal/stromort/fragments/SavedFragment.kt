package com.unreal.stromort.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.snackbar.Snackbar
import com.unreal.stromort.R
import com.unreal.stromort.databinding.FragmentSavedBinding
import com.unreal.stromort.ui.SavedViewModel
import com.unreal.stromort.ui.StationAdapter
import com.unreal.stromort.util.MapUtils
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class SavedFragment : Fragment() {

    private var _binding: FragmentSavedBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SavedViewModel by viewModels()
    private lateinit var stationAdapter: StationAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSavedBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        stationAdapter = StationAdapter(
            onStationClick = { station ->
                val navController = findNavController()
                if (navController.currentDestination?.id == R.id.savedFragment) {
                    navController.navigate(
                        SavedFragmentDirections.actionSavedFragmentToDetailFragment(station.id)
                    )
                }
            },
            onDirectionsClick = { station ->
                MapUtils.openDirections(requireContext(), station)
            }
        )
        binding.rvSaved.adapter = stationAdapter

        val swipeCallback = object : ItemTouchHelper.SimpleCallback(
            0,
            ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val position = viewHolder.bindingAdapterPosition
                if (position == RecyclerView.NO_POSITION) return
                val station = stationAdapter.currentList.getOrNull(position) ?: return
                viewModel.deleteStation(station)
                Snackbar.make(
                    binding.root,
                    getString(R.string.station_removed),
                    Snackbar.LENGTH_LONG
                ).setAction(R.string.undo) {
                    viewModel.restoreStation(station)
                }.show()
            }
        }
        ItemTouchHelper(swipeCallback).attachToRecyclerView(binding.rvSaved)

        observeUiState()
    }

    private fun observeUiState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    stationAdapter.submitList(state.stations)
                    binding.progressSaved.isVisible = state.isLoading
                    binding.rvSaved.isVisible = !state.isLoading && state.stations.isNotEmpty()
                    binding.containerEmpty.isVisible = !state.isLoading && state.stations.isEmpty()
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
