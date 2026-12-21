package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.JobFilters
import softromeda.shaftoli.databinding.FragmentRecJobPostBinding

/** Vacancies posted by the signed-in recruiter. */
class RecJobPostFrag : Fragment() {
    private var _binding: FragmentRecJobPostBinding? = null
    private val binding get() = _binding!!
    private lateinit var list: JobList

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentRecJobPostBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        list = JobList(
            binding.list,
            onRefresh = ::load,
            onClick = { Vacancies.open(requireContext(), it.id) }
        )
        load()
    }

    private fun load() {
        list.showLoading()
        viewLifecycleOwner.lifecycleScope.launch {
            // Only this recruiter's own vacancies, newest first.
            val result = attempt { Vacancies.load(requireContext(), JobFilters(mine = true)) }
            if (_binding == null) return@launch
            result
                .onSuccess { list.show(it, R.string.empty_posted) }
                .onFailure { list.showError(it) }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
