package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import androidx.fragment.app.Fragment
import softromeda.shaftoli.databinding.FragmentHunterSearchBinding

/** Search vacancies by keyword, category, degree and salary range. */
class HunterSearchFrag : Fragment() {
    private var _binding: FragmentHunterSearchBinding? = null
    private val binding get() = _binding!!
    private lateinit var list: JobList
    private var searched = false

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
            onLongClick = { Favorites.confirmAdd(requireContext(), binding.root, it.id) }
        )
        // Nothing is searched until the user asks.
        binding.list.progress.visibility = View.GONE
        binding.list.txtEmpty.setText(R.string.search_prompt)
        binding.list.txtEmpty.visibility = View.VISIBLE

        binding.btnSearch.setOnClickListener {
            it.hideKeyboard()
            search()
        }
        binding.txtSearchQuery.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                v.hideKeyboard()
                search()
                true
            } else false
        }
        binding.btnClearFilters.setOnClickListener {
            binding.txtSearchQuery.text = null
            binding.txtChosenCategory.setText("", false)
            binding.txtChosenEdu.setText("", false)
            binding.txtSalaryMin.text = null
            binding.txtSalaryMax.text = null
            if (searched) search()
        }
    }

    private fun search() {
        searched = true
        val query = binding.txtSearchQuery.text.toString().trim().lowercase()
        val category = binding.txtChosenCategory.text.toString().takeUnless { it == getString(R.string.any_category) }.orEmpty()
        val education = binding.txtChosenEdu.text.toString().takeUnless { it == getString(R.string.any_degree) }.orEmpty()
        val minSalary = Validation.parseSalary(binding.txtSalaryMin.text.toString())
        val maxSalary = Validation.parseSalary(binding.txtSalaryMax.text.toString())

        list.showLoading()
        Vacancies.loadAll(
            requireContext(),
            onResult = { jobs ->
                if (_binding == null) return@loadAll
                val results = jobs.filter { job ->
                    (query.isEmpty() || query.split(" ").filter { it.isNotBlank() }.all { it in job.searchText }) &&
                        (category.isEmpty() || job.field.equals(category, ignoreCase = true)) &&
                        (education.isEmpty() || job.education.equals(education, ignoreCase = true)) &&
                        (minSalary == null || (job.salary ?: 0.0) >= minSalary) &&
                        (maxSalary == null || (job.salary ?: Double.MAX_VALUE) <= maxSalary)
                }.sortedByDescending { it.created?.seconds ?: 0L }
                list.show(results, R.string.empty_search)
            },
            onError = { if (_binding != null) list.showError() }
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
