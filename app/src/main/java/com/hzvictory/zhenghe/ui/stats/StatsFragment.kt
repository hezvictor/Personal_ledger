package com.hzvictory.zhenghe.ui.stats

import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.hzvictory.zhenghe.R
import com.hzvictory.zhenghe.databinding.FragmentStatsBinding
import com.hzvictory.zhenghe.ui.common.appContainer
import com.hzvictory.zhenghe.utils.CurrencyUtils
import com.hzvictory.zhenghe.utils.DateUtils
import kotlinx.coroutines.launch

class StatsFragment : Fragment(R.layout.fragment_stats) {
    private var _binding: FragmentStatsBinding? = null
    private val binding get() = _binding!!
    private var currency = "¥"
    private var monthLabelMap: Map<String, String> = emptyMap()

    private val viewModel: StatsViewModel by viewModels {
        StatsViewModel.factory(appContainer.transactionRepository, appContainer.settingsRepository)
    }

    private val categoryAdapter by lazy {
        CategoryTotalAdapter({ currency }) { item ->
            navigateToDataManagement(month = viewModel.uiState.value.selectedMonth, categoryId = item.categoryId)
        }
    }
    private val dailyTrendAdapter by lazy {
        DailyTrendAdapter({ currency }) {
            navigateToDataManagement(month = viewModel.uiState.value.selectedMonth)
        }
    }
    private val monthlyAdapter by lazy {
        MonthlyTotalAdapter({ currency }) { item ->
            navigateToDataManagement(month = item.period)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentStatsBinding.bind(view)

        binding.recyclerCategoryTotals.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerCategoryTotals.adapter = categoryAdapter
        binding.recyclerDailyTrends.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerDailyTrends.adapter = dailyTrendAdapter
        binding.recyclerMonthlyTotals.layoutManager = LinearLayoutManager(requireContext())
        binding.recyclerMonthlyTotals.adapter = monthlyAdapter

        binding.autoMonthSelector.setOnClickListener { binding.autoMonthSelector.showDropDown() }
        binding.autoMonthSelector.setOnItemClickListener { parent, _, position, _ ->
            val label = parent.getItemAtPosition(position) as String
            viewModel.selectMonth(monthLabelMap.getValue(label))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.uiState.collect { state ->
                    currency = state.currencySymbol
                    renderMonthSelector(state)
                    renderOverview(state)
                    categoryAdapter.submitList(state.categoryTotals)
                    dailyTrendAdapter.submitList(state.dailyTrends)
                    monthlyAdapter.submitList(state.monthlyTotals)
                    binding.viewPieChart.submit(state.pieChartEntries)
                    binding.viewLineChart.submit(state.lineChartEntries)
                    binding.viewBarChart.submit(state.barChartEntries)
                    binding.groupStatsContent.isVisible = !state.empty
                    binding.textEmpty.isVisible = state.empty
                }
            }
        }
    }

    private fun renderMonthSelector(state: StatsUiState) {
        val labels = state.availableMonths.map(DateUtils::formatYearMonthLabel)
        monthLabelMap = state.availableMonths.associateBy(DateUtils::formatYearMonthLabel)
        binding.autoMonthSelector.setAdapter(
            ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, labels)
        )
        val selectedLabel = DateUtils.formatYearMonthLabel(state.selectedMonth)
        if (binding.autoMonthSelector.text?.toString() != selectedLabel) {
            binding.autoMonthSelector.setText(selectedLabel, false)
        }
    }

    private fun renderOverview(state: StatsUiState) {
        binding.textIncomeValue.text = CurrencyUtils.format(state.monthIncome, state.currencySymbol)
        binding.textExpenseValue.text = CurrencyUtils.format(state.monthExpense, state.currencySymbol)
        binding.textBalanceValue.text = CurrencyUtils.format(state.balanceInCent, state.currencySymbol)
        binding.textTransactionCountValue.text = getString(R.string.stats_total_transactions_value, state.transactionCount)
        binding.textTopCategory.text = getString(R.string.stats_top_category, state.topExpenseCategory)
        binding.textMonthSummary.text = getString(
            R.string.stats_month_summary,
            CurrencyUtils.format(state.monthIncome, state.currencySymbol),
            CurrencyUtils.format(state.monthExpense, state.currencySymbol)
        )
        val balanceColor = if (state.balanceInCent >= 0L) R.color.income else R.color.expense
        binding.textBalanceValue.setTextColor(ContextCompat.getColor(requireContext(), balanceColor))
    }

    private fun navigateToDataManagement(month: String? = null, categoryId: Long? = null) {
        findNavController().navigate(
            R.id.dataManagementFragment,
            Bundle().apply {
                putString("selectedMonth", month)
                putLong("selectedCategoryId", categoryId ?: -1L)
            }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
