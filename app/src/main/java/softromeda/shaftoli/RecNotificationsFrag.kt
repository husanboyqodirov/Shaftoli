package softromeda.shaftoli

import android.content.Intent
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

    // Reload when coming back from an applicant, so an accepted or rejected status shows at once.
    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        binding.progress.isVisible = true
        binding.emptyLayout.isVisible = false
        Firebase.firestore.collection("applications")
            .whereEqualTo("recruiter", uid)
            .get()
            .addOnSuccessListener { result ->
                val b = _binding ?: return@addOnSuccessListener
                val items = result.documents
                    .sortedByDescending { (it.get("date") as? Timestamp)?.seconds ?: 0L }
                    .map { doc ->
                        RecNotifyModel(
                            title = doc.str("job_title"),
                            applicantName = doc.str("applicant_name"),
                            applicantToken = doc.str("applicant_token"),
                            applicantGender = doc.str("gender"),
                            date = (doc.get("date") as? Timestamp).toDisplayDate(),
                            documentId = doc.id,
                            status = doc.str("status")
                        )
                    }
                b.progress.isVisible = false
                b.recListView.adapter = RecNotifyAdapter(requireContext(), items)
                // Each row opens its own application (the old code always opened the last one).
                b.recListView.setOnItemClickListener { _, _, position, _ ->
                    val item = items[position]
                    startActivity(
                        Intent(requireContext(), ApplicantView::class.java)
                            .putExtra(ApplicantView.EXTRA_APPLICANT, item.applicantToken)
                            .putExtra(ApplicantView.EXTRA_DOCUMENT, item.documentId)
                            .putExtra(ApplicantView.EXTRA_STATUS, item.status)
                    )
                }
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
