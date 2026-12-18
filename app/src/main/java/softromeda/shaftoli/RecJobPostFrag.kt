package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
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
        val uid = Firebase.auth.currentUser?.uid ?: return
        list.showLoading()
        // Ask only for this recruiter's own vacancies instead of downloading everyone's.
        Firebase.firestore.collection(Vacancies.COLLECTION)
            .whereEqualTo("rec_token", uid)
            .get()
            .addOnSuccessListener { result ->
                val b = _binding ?: return@addOnSuccessListener
                val items = result.documents
                    .map { JobItem.from(b.root.context, it) }
                    .sortedByDescending { it.created?.seconds ?: 0L }
                list.show(items, R.string.empty_posted)
            }
            .addOnFailureListener { if (_binding != null) list.showError() }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
