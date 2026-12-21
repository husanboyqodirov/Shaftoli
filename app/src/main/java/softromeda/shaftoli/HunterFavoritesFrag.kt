package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.databinding.FragmentHunterFavsBinding

/** Vacancies the job hunter saved. Long-press removes one. */
class HunterFavoritesFrag : Fragment() {
    private var _binding: FragmentHunterFavsBinding? = null
    private val binding get() = _binding!!
    private lateinit var list: JobList

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHunterFavsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        list = JobList(
            binding.list,
            onRefresh = ::load,
            onClick = { Vacancies.open(requireContext(), it.id) },
            onLongClick = ::confirmRemove
        )
        load()
    }

    private fun load() {
        list.showLoading()
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt { context.api.favorites().map { JobItem.from(context, it, viewId = "favs") } }
            if (_binding == null) return@launch
            result
                .onSuccess { list.show(it, R.string.empty_favorites) }
                .onFailure { list.showError(it) }
        }
    }

    private fun confirmRemove(item: JobItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.remove_from_favorites_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val context = requireContext()
                    val result = attempt { context.api.removeFavorite(item.id) }
                    val b = _binding ?: return@launch
                    Snackbar.make(
                        b.root,
                        if (result.isSuccess) context.getString(R.string.removed_from_favorites)
                        else Account.errorMessage(context, result.exceptionOrNull()),
                        Snackbar.LENGTH_SHORT
                    ).show()
                    if (result.isSuccess) load()
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
