package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.google.android.gms.tasks.Tasks
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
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
        val uid = Firebase.auth.currentUser?.uid ?: return
        val db = Firebase.firestore
        list.showLoading()
        db.collection(UserRole.JOB_HUNTER.collection).document(uid).get()
            .continueWithTask { task ->
                val ids = Favorites.parse(task.result.str("favorites"))
                Tasks.whenAllSuccess<DocumentSnapshot>(
                    ids.map { db.collection(Vacancies.COLLECTION).document(it).get() }
                )
            }
            .addOnSuccessListener { docs ->
                val b = _binding ?: return@addOnSuccessListener
                val context = b.root.context
                // Vacancies deleted since they were saved are skipped.
                val items = docs.filter { it.exists() }.map { JobItem.from(context, it, viewId = "favs") }
                list.show(items, R.string.empty_favorites)
            }
            .addOnFailureListener { if (_binding != null) list.showError() }
    }

    private fun confirmRemove(item: JobItem) {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.remove_from_favorites_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove) { _, _ ->
                Favorites.remove(item.id) { ok ->
                    val b = _binding ?: return@remove
                    Snackbar.make(
                        b.root,
                        if (ok) R.string.removed_from_favorites else R.string.error_generic,
                        Snackbar.LENGTH_SHORT
                    ).show()
                    if (ok) load()
                }
            }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
