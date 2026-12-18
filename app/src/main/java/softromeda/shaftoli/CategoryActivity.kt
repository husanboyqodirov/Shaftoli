package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContract
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.chip.Chip
import com.google.android.material.snackbar.Snackbar
import softromeda.shaftoli.databinding.ActivityCategoryBinding

/**
 * Lets a recruiter pick a job field and the sub-categories that fit a vacancy.
 * The choice goes back to the caller as an activity result.
 */
class CategoryActivity : AppCompatActivity() {
    private lateinit var binding: ActivityCategoryBinding
    private var field = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityCategoryBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        val fields = readRawLines(R.raw.job_categories)
        binding.txtChosenCategory.setSimpleItems(fields.toTypedArray())
        // Look the field up by its text: the click position counts only the items left after typing.
        binding.txtChosenCategory.setOnItemClickListener { parent, _, position, _ ->
            field = parent.getItemAtPosition(position).toString()
            showSubCategories(field)
        }

        binding.btnCatDone.setOnClickListener {
            val chosen = binding.chipGroup.checkedChipIds
                .mapNotNull { id -> binding.chipGroup.findViewById<Chip>(id)?.text?.toString() }
            if (field.isBlank() || chosen.isEmpty()) {
                Snackbar.make(binding.root, R.string.choose_category_first, Snackbar.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            setResult(
                RESULT_OK,
                Intent()
                    .putExtra(EXTRA_FIELD, field)
                    .putExtra(EXTRA_CATEGORIES, chosen.joinToString(", "))
            )
            finish()
        }
    }

    private fun showSubCategories(field: String) {
        val subList = SUB_CATEGORIES[field]?.let { readRawLines(it) }?.takeIf { it.isNotEmpty() }
            // Fields without their own list offer the parts of their name.
            ?: field.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        binding.chipGroup.removeAllViews()
        subList.forEach { label ->
            binding.chipGroup.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isCheckedIconVisible = true
            })
        }
        binding.catGIF.isVisible = false
        binding.lyChipGroup.isVisible = true
    }

    /** Opens the picker and returns (field, comma-separated categories), or null if cancelled. */
    class Pick : ActivityResultContract<Unit, Pair<String, String>?>() {
        override fun createIntent(context: Context, input: Unit) =
            Intent(context, CategoryActivity::class.java)

        override fun parseResult(resultCode: Int, intent: Intent?): Pair<String, String>? {
            if (resultCode != Activity.RESULT_OK || intent == null) return null
            val field = intent.getStringExtra(EXTRA_FIELD).orEmpty()
            val categories = intent.getStringExtra(EXTRA_CATEGORIES).orEmpty()
            return if (categories.isBlank()) null else field to categories
        }
    }

    companion object {
        private const val EXTRA_FIELD = "field"
        private const val EXTRA_CATEGORIES = "categories"

        private val SUB_CATEGORIES = mapOf(
            "IT, Computers, Internet" to R.raw.it_computers_internet,
            "Accounting, Audit" to R.raw.accounting_audit,
            "Design, Photo" to R.raw.design_photo,
            "Engineering, Technology" to R.raw.engineering_technology,
            "Personnel, Human Resources, HR" to R.raw.human_resources,
            "Culture, Arts, Entertainment, Show business" to R.raw.culture_arts,
            "Logistics, Customs, Warehouse, Foreign Economic Activity" to R.raw.logistics_customs,
            "Marketing, Advertising, PR" to R.raw.marketing_advertising,
            "Medicine, Pharmaceuticals, Healthcare" to R.raw.medicine_pharmaceuticals,
            "Jurisprudence, Notary" to R.raw.jurisprudence_notary
        )
    }
}
