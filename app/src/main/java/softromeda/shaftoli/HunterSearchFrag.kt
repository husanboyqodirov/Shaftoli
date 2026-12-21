package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiException
import softromeda.shaftoli.api.JobFilters
import softromeda.shaftoli.api.NewSavedSearch
import softromeda.shaftoli.api.SavedSearch
import softromeda.shaftoli.databinding.FragmentHunterSearchBinding

/**
 * Search vacancies by keyword, category, city, degree and salary range. A search can be saved,
 * and with alerts on, the job seeker gets a notification for each new vacancy that matches it.
 */
class HunterSearchFrag : Fragment() {
    private var _binding: FragmentHunterSearchBinding? = null
    private val binding get() = _binding!!
    private lateinit var list: JobList
    private var searched = false

    private val pickSavedSearch = registerForActivityResult(SavedSearchesActivity.Pick()) { saved ->
        if (saved != null && _binding != null) apply(saved)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHunterSearchBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val context = requireContext()
        binding.txtChosenCategory.setAdapter(
            ArrayAdapter(context, R.layout.list_item, listOf(getString(R.string.any_category)) + context.readRawLines(R.raw.job_categories))
        )
        binding.txtChosenEdu.setAdapter(
            ArrayAdapter(context, R.layout.list_item, listOf(getString(R.string.any_degree)) + resources.getStringArray(R.array.education_levels))
        )

        list = JobList(
            binding.list,
            onRefresh = ::search,
            onClick = { Vacancies.open(requireContext(), it.id) },
            onLongClick = { Favorites.confirmAdd(this, binding.root, it.id) }
        )
        // Nothing is searched until the user asks.
        binding.list.progress.visibility = View.GONE
        binding.list.txtEmpty.setText(R.string.search_prompt)
        binding.list.txtEmpty.visibility = View.VISIBLE

        binding.btnSearch.setOnClickListener {
            it.hideKeyboard()
            search()
        }
        val searchOnEnter = TextView.OnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                v.hideKeyboard()
                search()
                true
            } else false
        }
        binding.txtSearchQuery.setOnEditorActionListener(searchOnEnter)
        binding.txtSearchState.setOnEditorActionListener(searchOnEnter)
        binding.btnClearFilters.setOnClickListener {
            binding.txtSearchQuery.text = null
            binding.txtSearchState.text = null
            binding.txtChosenCategory.setText("", false)
            binding.txtChosenEdu.setText("", false)
            binding.txtSalaryMin.text = null
            binding.txtSalaryMax.text = null
            if (searched) search()
        }
        binding.btnSaveSearch.setOnClickListener { askToSave() }
        binding.btnSavedSearches.setOnClickListener { pickSavedSearch.launch(Unit) }
    }

    /** The filters as they are filled in now. "Any" choices count as empty. */
    private fun filters(): JobFilters = JobFilters(
        query = binding.txtSearchQuery.text.toString().trim(),
        field = binding.txtChosenCategory.text.toString().takeUnless { it == getString(R.string.any_category) }.orEmpty(),
        education = binding.txtChosenEdu.text.toString().takeUnless { it == getString(R.string.any_degree) }.orEmpty(),
        state = binding.txtSearchState.text.toString().trim(),
        salaryMin = binding.txtSalaryMin.text.toString().trim(),
        salaryMax = binding.txtSalaryMax.text.toString().trim()
    )

    private fun search() {
        searched = true
        val filters = filters()
        list.showLoading()
        viewLifecycleOwner.lifecycleScope.launch {
            val result = attempt { Vacancies.load(requireContext(), filters) }
            if (_binding == null) return@launch
            result
                .onSuccess { list.show(it, R.string.empty_search) }
                .onFailure { list.showError(it) }
        }
    }

    /** Fills the form from a saved search and runs it. */
    private fun apply(saved: SavedSearch) {
        with(binding) {
            txtSearchQuery.setText(saved.query)
            txtSearchState.setText(saved.state)
            txtChosenCategory.setText(saved.field, false)
            txtChosenEdu.setText(saved.education, false)
            txtSalaryMin.setText(saved.salaryMin?.let { Validation.formatSalary(it) }.orEmpty())
            txtSalaryMax.setText(saved.salaryMax?.let { Validation.formatSalary(it) }.orEmpty())
        }
        search()
    }

    private fun askToSave() {
        val filters = filters()
        if (listOf(filters.query, filters.field, filters.education, filters.state, filters.salaryMin, filters.salaryMax)
                .all { it.isBlank() }
        ) {
            Snackbar.make(binding.root, R.string.save_search_empty, Snackbar.LENGTH_LONG).show()
            return
        }
        val nameView = layoutInflater.inflate(R.layout.dialog_save_search, null)
        val nameField = nameView.findViewById<TextInputEditText>(R.id.txtSearchName)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.save_search)
            .setMessage(R.string.save_search_message)
            .setView(nameView)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ -> save(filters, nameField.text.toString().trim()) }
            .show()
    }

    private fun save(filters: JobFilters, name: String) {
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt {
                context.api.saveSearch(
                    NewSavedSearch(
                        name = name,
                        query = filters.query,
                        field = filters.field,
                        education = filters.education,
                        state = filters.state,
                        salaryMin = filters.salaryMin,
                        salaryMax = filters.salaryMax,
                        notify = true
                    )
                )
            }
            val b = _binding ?: return@launch
            val message = result.fold(
                onSuccess = { context.getString(R.string.search_saved, it.name) },
                onFailure = { error ->
                    val apiError = error as? ApiException
                    apiError?.fields?.values?.firstOrNull()
                        ?: apiError?.takeIf { it.status == 409 }?.message
                        ?: Account.errorMessage(context, error)
                }
            )
            Snackbar.make(b.root, message, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
