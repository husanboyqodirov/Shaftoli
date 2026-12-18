package softromeda.shaftoli

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.ViewJobListBinding

/** One vacancy in a list, with the raw values used for sorting and filtering. */
data class JobItem(
    val id: String,
    val model: Model,
    val salary: Double?,
    val created: Timestamp?,
    val field: String,
    val education: String,
    val searchText: String
) {
    companion object {
        fun from(context: Context, doc: DocumentSnapshot, viewId: String = ""): JobItem =
            JobItem(
                id = doc.id,
                model = doc.toJobModel(context, viewId),
                salary = Validation.parseSalary(doc.str("salary")),
                created = doc.getTimestamp("created"),
                field = doc.str("field"),
                education = doc.str("education"),
                searchText = listOf("title", "recruiter", "description", "skills", "category", "address", "state", "country")
                    .joinToString(" ") { doc.str(it) }
                    .lowercase()
            )
    }
}

object Vacancies {
    const val COLLECTION = "vacancies"

    /** Loads every vacancy. Lists are small, so sorting and filtering happen on the device. */
    fun loadAll(context: Context, onResult: (List<JobItem>) -> Unit, onError: (Exception) -> Unit) {
        Firebase.firestore.collection(COLLECTION).get()
            .addOnSuccessListener { result -> onResult(result.documents.map { JobItem.from(context, it) }) }
            .addOnFailureListener(onError)
    }

    fun open(context: Context, jobId: String) {
        context.startActivity(Intent(context, JobViewActivity::class.java).putExtra(JobViewActivity.EXTRA_JOB_ID, jobId))
    }
}

/**
 * A job hunter's saved vacancies. They are kept, as before, in the profile's "favorites" text
 * field as vacancy ids written one after another, so existing saved lists keep working.
 */
object Favorites {
    private const val ID_LENGTH = 20

    fun parse(value: String): List<String> = value.chunked(ID_LENGTH).filter { it.length == ID_LENGTH }

    private fun update(change: (List<String>) -> List<String>, onDone: (Boolean) -> Unit) {
        val uid = Firebase.auth.currentUser?.uid ?: return onDone(false)
        val db = Firebase.firestore
        val ref = db.collection(UserRole.JOB_HUNTER.collection).document(uid)
        // A transaction stops two quick taps from overwriting each other's changes.
        db.runTransaction { tx ->
            val current = parse(tx.get(ref).str("favorites"))
            tx.update(ref, "favorites", change(current).joinToString(""))
        }
            .addOnSuccessListener { onDone(true) }
            .addOnFailureListener { onDone(false) }
    }

    fun add(jobId: String, onDone: (Boolean) -> Unit) =
        update({ ids -> if (jobId in ids) ids else listOf(jobId) + ids }, onDone)

    fun remove(jobId: String, onDone: (Boolean) -> Unit) =
        update({ ids -> ids - jobId }, onDone)

    /** Asks before saving a vacancy, then confirms with a short message on [anchor]. */
    fun confirmAdd(context: Context, anchor: View, jobId: String) {
        MaterialAlertDialogBuilder(context)
            .setMessage(R.string.save_to_favorites_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                add(jobId) { ok ->
                    Snackbar.make(
                        anchor,
                        if (ok) R.string.saved_to_favorites else R.string.error_generic,
                        Snackbar.LENGTH_SHORT
                    ).show()
                }
            }
            .show()
    }
}

/** Wires a [ViewJobListBinding] (list, pull to refresh, loading and empty states) to an adapter. */
class JobList(
    private val ui: ViewJobListBinding,
    onRefresh: () -> Unit,
    onClick: (JobItem) -> Unit,
    onLongClick: ((JobItem) -> Unit)? = null
) {
    private val adapter = JobPostsAdapter(onClick, onLongClick)

    init {
        ui.recycler.adapter = adapter
        ui.swipeRefresh.setOnRefreshListener(onRefresh)
        // The list sits inside a FrameLayout, so tell the refresh layout when the list can still scroll up.
        ui.swipeRefresh.setOnChildScrollUpCallback { _, _ -> ui.recycler.canScrollVertically(-1) }
    }

    fun showLoading() {
        ui.txtEmpty.visibility = View.GONE
        // Pull to refresh already shows a spinner; only show ours on the first load.
        ui.progress.visibility = if (ui.swipeRefresh.isRefreshing || adapter.itemCount > 0) View.GONE else View.VISIBLE
    }

    fun show(items: List<JobItem>, @StringRes emptyText: Int) {
        ui.progress.visibility = View.GONE
        ui.swipeRefresh.isRefreshing = false
        adapter.submit(items)
        ui.txtEmpty.setText(emptyText)
        ui.txtEmpty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
    }

    fun showError() {
        ui.progress.visibility = View.GONE
        ui.swipeRefresh.isRefreshing = false
        if (adapter.itemCount == 0) {
            ui.txtEmpty.setText(R.string.error_loading)
            ui.txtEmpty.visibility = View.VISIBLE
        } else {
            Snackbar.make(ui.root, R.string.error_loading, Snackbar.LENGTH_LONG).show()
        }
    }
}
