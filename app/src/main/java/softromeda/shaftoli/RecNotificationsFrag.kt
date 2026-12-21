package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.databinding.FragmentRecNotificationsBinding

/** Applications sent to the recruiter's vacancies. */
class RecNotificationsFrag : Fragment() {
    private var _binding: FragmentRecNotificationsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecNotificationsBinding.inflate(inflater, container, false)
        return binding.root
    }

    // Reload when coming back from an applicant, so a new status or read messages show at once.
    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        binding.progress.isVisible = true
        binding.emptyLayout.isVisible = false
        viewLifecycleOwner.lifecycleScope.launch {
            val result = attempt { requireContext().api.applications() }
            val b = _binding ?: return@launch
            b.progress.isVisible = false
            result.onSuccess { items ->
                b.recListView.adapter = RecNotifyAdapter(requireContext(), items)
                b.recListView.setOnItemClickListener { _, _, position, _ ->
                    startActivity(ApplicantView.intent(requireContext(), items[position].id))
                }
                b.emptyLayout.isVisible = items.isEmpty()
            }.onFailure { error ->
                Snackbar.make(b.root, Account.errorMessage(requireContext(), error), Snackbar.LENGTH_LONG)
                    .setAction(R.string.retry) { load() }
                    .show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
