package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiClient
import softromeda.shaftoli.api.SavedSearch
import softromeda.shaftoli.databinding.ActivitySavedSearchesBinding
import softromeda.shaftoli.databinding.ItemSavedSearchBinding

/**
 * A job seeker's saved searches. The switch turns job alerts on or off; tapping a search runs it
 * on the Search tab.
 */
class SavedSearchesActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySavedSearchesBinding
    private val adapter = Adapter(
        onOpen = ::pick,
        onAlerts = ::setAlerts,
        onDelete = ::confirmDelete
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySavedSearchesBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()
        binding.recycler.adapter = adapter
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            attempt { api.savedSearches() }
                .onSuccess { show(it) }
                .onFailure { showError(it) }
            binding.progress.isVisible = false
        }
    }

    private fun show(items: List<SavedSearch>) {
        adapter.submitList(items)
        binding.txtEmpty.isVisible = items.isEmpty()
    }

    private fun pick(search: SavedSearch) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_SEARCH, ApiClient.json.encodeToString(SavedSearch.serializer(), search)))
        finish()
    }

    private fun setAlerts(search: SavedSearch, on: Boolean) {
        lifecycleScope.launch {
            attempt { api.setAlerts(search.id, on) }
                .onSuccess { updated ->
                    show(adapter.currentList.map { if (it.id == updated.id) updated else it })
                    Snackbar.make(binding.root, if (on) R.string.alerts_on else R.string.alerts_off, Snackbar.LENGTH_SHORT).show()
                }
                .onFailure {
                    // Put the switch back the way it was.
                    show(adapter.currentList.toList())
                    adapter.notifyDataSetChanged()
                    showError(it)
                }
        }
    }

    private fun confirmDelete(search: SavedSearch) {
        MaterialAlertDialogBuilder(this)
            .setMessage(getString(R.string.delete_saved_search_question, search.name))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove) { _, _ ->
                lifecycleScope.launch {
                    attempt { api.deleteSavedSearch(search.id) }
                        .onSuccess { show(adapter.currentList.filter { it.id != search.id }) }
                        .onFailure { showError(it) }
                }
            }
            .show()
    }

    private fun showError(error: Throwable) {
        Snackbar.make(binding.root, Account.errorMessage(this, error), Snackbar.LENGTH_LONG).show()
    }

    private class Adapter(
        private val onOpen: (SavedSearch) -> Unit,
        private val onAlerts: (SavedSearch, Boolean) -> Unit,
        private val onDelete: (SavedSearch) -> Unit
    ) : ListAdapter<SavedSearch, Adapter.Holder>(Diff) {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemSavedSearchBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val search = getItem(position)
            val row = holder.row
            row.txtName.text = search.name
            row.txtSummary.text = summary(row.root.context, search)
            // Clear the listener first so binding a recycled row doesn't fire it.
            row.switchAlerts.setOnCheckedChangeListener(null)
            row.switchAlerts.isChecked = search.notify
            row.switchAlerts.setOnCheckedChangeListener { _, checked -> onAlerts(search, checked) }
            row.root.setOnClickListener { onOpen(search) }
            row.btnDelete.setOnClickListener { onDelete(search) }
        }

        private fun summary(context: Context, search: SavedSearch): String = listOfNotNull(
            search.query.takeIf { it.isNotBlank() }?.let { "“$it”" },
            search.field.takeIf { it.isNotBlank() },
            search.state.takeIf { it.isNotBlank() },
            search.education.takeIf { it.isNotBlank() },
            search.salaryMin?.let { context.getString(R.string.salary_from, Validation.formatSalary(it)) },
            search.salaryMax?.let { context.getString(R.string.salary_up_to, Validation.formatSalary(it)) }
        ).joinToString(" · ")

        class Holder(val row: ItemSavedSearchBinding) : RecyclerView.ViewHolder(row.root)

        private object Diff : DiffUtil.ItemCallback<SavedSearch>() {
            override fun areItemsTheSame(oldItem: SavedSearch, newItem: SavedSearch) = oldItem.id == newItem.id
            override fun areContentsTheSame(oldItem: SavedSearch, newItem: SavedSearch) = oldItem == newItem
        }
    }

    /** Opens the list and returns the search the user tapped, or null. */
    class Pick : ActivityResultContract<Unit, SavedSearch?>() {
        override fun createIntent(context: Context, input: Unit) = Intent(context, SavedSearchesActivity::class.java)

        override fun parseResult(resultCode: Int, intent: Intent?): SavedSearch? {
            if (resultCode != Activity.RESULT_OK) return null
            val json = intent?.getStringExtra(EXTRA_SEARCH) ?: return null
            return runCatching { ApiClient.json.decodeFromString(SavedSearch.serializer(), json) }.getOrNull()
        }
    }

    companion object {
        private const val EXTRA_SEARCH = "savedSearch"
    }
}
