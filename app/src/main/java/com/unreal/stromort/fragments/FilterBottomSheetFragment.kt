package com.unreal.stromort.fragments

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.unreal.stromort.R
import com.unreal.stromort.databinding.BottomSheetFiltersBinding
import com.unreal.stromort.ui.StationFilter

class FilterBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetFiltersBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetFiltersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val currentFilter = arguments?.getString(ARG_SELECTED_FILTER)
            ?.let { name -> StationFilter.entries.firstOrNull { it.name == name } }
            ?: StationFilter.ALL

        binding.chipGroupFilters.check(
            when (currentFilter) {
                StationFilter.ALL -> R.id.chip_all
                StationFilter.OPERATIONAL_ONLY -> R.id.chip_operational
                StationFilter.CCS2 -> R.id.chip_ccs2
                StationFilter.TYPE2 -> R.id.chip_type2
                StationFilter.FAST -> R.id.chip_fast
            }
        )

        binding.btnApply.setOnClickListener {
            val selectedFilter = when (binding.chipGroupFilters.checkedChipId) {
                R.id.chip_operational -> StationFilter.OPERATIONAL_ONLY
                R.id.chip_ccs2 -> StationFilter.CCS2
                R.id.chip_type2 -> StationFilter.TYPE2
                R.id.chip_fast -> StationFilter.FAST
                else -> StationFilter.ALL
            }
            parentFragmentManager.setFragmentResult(
                REQUEST_KEY,
                Bundle().apply { putString(RESULT_KEY, selectedFilter.name) }
            )
            dismiss()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    companion object {
        const val TAG = "FilterBottomSheetFragment"
        const val REQUEST_KEY = "filter_request_key"
        const val RESULT_KEY = "filter_result_key"
        private const val ARG_SELECTED_FILTER = "arg_selected_filter"

        fun newInstance(selectedFilter: StationFilter): FilterBottomSheetFragment =
            FilterBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_SELECTED_FILTER, selectedFilter.name)
                }
            }
    }
}
