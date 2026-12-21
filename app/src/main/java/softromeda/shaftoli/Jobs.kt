package softromeda.shaftoli

import android.content.Context
import android.content.Intent
import android.view.View
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.Job
import softromeda.shaftoli.api.JobFilters
import softromeda.shaftoli.databinding.ViewJobListBinding

/** One vacancy in a list, with the raw values used for sorting and filtering. */
data class JobItem(
    val id: Long,
    val model: Model,
    val salary: Double?,
    val created: Long,
    val field: String
) {
    companion object {
        fun from(context: Context, job: Job, viewId: String = ""): JobItem =
            JobItem(
                id = job.id,
                model = job.toModel(context, viewId),
                salary = job.salary,
                created = Dates.parse(job.createdAt) ?: 0L,
                field = job.field
            )
    }
}

object Vacancies {
    /** Loads vacancies from the backend, newest first. */
    suspend fun load(context: Context, filters: JobFilters = JobFilters()): List<JobItem> =
        context.api.jobs(filters).map { JobItem.from(context, it) }

    fun open(context: Context, jobId: Long) {
        context.startActivity(Intent(context, JobViewActivity::class.java).putExtra(JobViewActivity.EXTRA_JOB_ID, jobId))
    }
}

/** A job seeker's saved vacancies. */
object Favorites {
    /** Asks before saving a vacancy, then confirms with a short message on [anchor]. */
    fun confirmAdd(fragment: Fragment, anchor: View, jobId: Long) {
        val context = fragment.requireContext()
        MaterialAlertDialogBuilder(context)
            .setMessage(R.string.save_to_favorites_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                fragment.viewLifecycleOwner.lifecycleScope.launch {
                    val result = attempt { context.api.addFavorite(jobId) }
                    Snackbar.make(
                        anchor,
                        if (result.isSuccess) context.getString(R.string.saved_to_favorites)
                        else Account.errorMessage(context, result.exceptionOrNull()),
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

    fun showError(error: Throwable? = null) {
        ui.progress.visibility = View.GONE
        ui.swipeRefresh.isRefreshing = false
        val message = if (error == null) ui.root.context.getString(R.string.error_loading)
        else Account.errorMessage(ui.root.context, error)
        if (adapter.itemCount == 0) {
            ui.txtEmpty.text = message
            ui.txtEmpty.visibility = View.VISIBLE
        } else {
            Snackbar.make(ui.root, message, Snackbar.LENGTH_LONG).show()
        }
    }
}
