package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListPopupWindow
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import softromeda.shaftoli.databinding.FragmentHunterJobsBinding

/** The job hunter's feed of vacancies, with field filter and sorting. */
class HunterJobsFrag : Fragment() {
    private var _binding: FragmentHunterJobsBinding? = null
    private val binding get() = _binding!!
    private lateinit var list: JobList

    private var allJobs: List<JobItem> = emptyList()
    private var onlyMyField = false
    private var sortBySalary = false
    private var ascending = false

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHunterJobsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        list = JobList(
            binding.list,
            onRefresh = ::load,
            onClick = { Vacancies.open(requireContext(), it.id) },
            onLongClick = { Favorites.confirmAdd(this, binding.root, it.id) }
        )

        binding.btnSortJobType.setOnClickListener {
            showMenu(it, listOf(getString(R.string.all_fields), getString(R.string.my_speciality))) { chosen ->
                onlyMyField = chosen == 1
                binding.btnSortJobType.text = getString(if (onlyMyField) R.string.my_speciality else R.string.all_fields)
                render()
            }
        }
        binding.btnSort.setOnClickListener {
            showMenu(it, listOf(getString(R.string.sort_date), getString(R.string.sort_salary))) { chosen ->
                sortBySalary = chosen == 1
                binding.btnSort.text = getString(if (sortBySalary) R.string.sort_salary else R.string.sort_date)
                render()
            }
        }
        binding.btnSortReverse.setOnClickListener {
            ascending = !ascending
            binding.btnSortReverse.setIconResource(if (ascending) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down)
            binding.btnSortReverse.contentDescription =
                getString(if (ascending) R.string.sort_oldest_first else R.string.sort_newest_first)
            render()
        }

        load()
    }

    private fun showMenu(anchor: View, items: List<String>, onChosen: (Int) -> Unit) {
        val popup = ListPopupWindow(requireContext())
        popup.anchorView = anchor
        popup.setAdapter(ArrayAdapter(requireContext(), R.layout.popup_menu, items))
        popup.setOnItemClickListener { _, _, position, _ ->
            popup.dismiss()
            onChosen(position)
        }
        popup.show()
    }

    private fun load() {
        list.showLoading()
        viewLifecycleOwner.lifecycleScope.launch {
            val result = attempt { Vacancies.load(requireContext()) }
            if (_binding == null) return@launch
            result
                .onSuccess { jobs ->
                    allJobs = jobs
                    render()
                }
                .onFailure { list.showError(it) }
        }
    }

    private fun render() {
        val myField = requireContext().session.myField
        val filtered = if (onlyMyField) allJobs.filter { it.field.isNotBlank() && it.field == myField } else allJobs
        val sorted = if (sortBySalary) {
            filtered.sortedBy { it.salary ?: 0.0 }
        } else {
            filtered.sortedBy { it.created }
        }
        list.show(
            if (ascending) sorted else sorted.reversed(),
            if (onlyMyField && myField.isBlank()) R.string.empty_my_field else R.string.empty_jobs
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
