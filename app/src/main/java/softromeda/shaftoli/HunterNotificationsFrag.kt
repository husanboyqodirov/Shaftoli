package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.FragmentHunterNotificationsBinding

/** The job hunter's own applications and where each one stands. */
class HunterNotificationsFrag : Fragment() {
    private var _binding: FragmentHunterNotificationsBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHunterNotificationsBinding.inflate(inflater, container, false)
        load()
        return binding.root
    }

    private fun load() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        binding.progress.isVisible = true
        binding.emptyLayout.isVisible = false
        // Only this user's applications are requested, so other people's never reach the phone.
        Firebase.firestore.collection("applications")
            .whereEqualTo("applicant_token", uid)
            .get()
            .addOnSuccessListener { result ->
                val b = _binding ?: return@addOnSuccessListener
                val items = result.documents
                    .sortedByDescending { (it.get("date") as? Timestamp)?.seconds ?: 0L }
                    .map { doc ->
                        HunterApplicationsModel(
                            title = doc.str("job_title"),
                            recName = doc.str("rec_name"),
                            date = (doc.get("date") as? Timestamp).toDisplayDate(),
                            status = doc.str("status")
                        )
                    }
                b.progress.isVisible = false
                b.recListView.adapter = HunterApplicationsAdapter(requireContext(), items)
                b.emptyLayout.isVisible = items.isEmpty()
            }
            .addOnFailureListener {
                val b = _binding ?: return@addOnFailureListener
                b.progress.isVisible = false
                Snackbar.make(b.root, R.string.error_loading, Snackbar.LENGTH_LONG)
                    .setAction(R.string.retry) { load() }
                    .show()
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
