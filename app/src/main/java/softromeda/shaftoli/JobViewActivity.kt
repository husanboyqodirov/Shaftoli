package softromeda.shaftoli

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiException
import softromeda.shaftoli.api.ApplicationForm
import softromeda.shaftoli.api.Job
import softromeda.shaftoli.databinding.ActivityApplyBinding
import softromeda.shaftoli.databinding.ActivityJobViewBinding

/** Shows one vacancy and lets a job hunter apply for it. */
class JobViewActivity : AppCompatActivity() {
    private lateinit var binding: ActivityJobViewBinding
    private var vacancy: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityJobViewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        val jobId = intent.getLongExtra(EXTRA_JOB_ID, 0)
        if (jobId == 0L) {
            finish()
            return
        }

        // Recruiters open this screen to look at their own posts, so they get no Apply button.
        binding.btnApplyJob.isVisible = session.role == UserRole.JOB_HUNTER

        lifecycleScope.launch {
            attempt { api.job(jobId) }
                .onSuccess { job ->
                    vacancy = job
                    show(job)
                }
                .onFailure { error ->
                    binding.pbJobView.isVisible = false
                    if (error is ApiException && error.status == 404) {
                        binding.btnApplyJob.isVisible = false
                        Snackbar.make(binding.contextV, R.string.vacancy_removed, Snackbar.LENGTH_LONG).show()
                    } else {
                        Snackbar.make(binding.contextV, Account.errorMessage(this@JobViewActivity, error), Snackbar.LENGTH_LONG).show()
                    }
                }
        }

        binding.btnCallJobView.setOnClickListener {
            val phone = vacancy?.phone.orEmpty()
            if (phone.isNotBlank()) {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
            }
        }

        binding.btnEmailJobView.setOnClickListener {
            val email = vacancy?.email.orEmpty()
            if (email.isBlank()) return@setOnClickListener
            // ACTION_SENDTO with a mailto: address opens only email apps, with the address filled in.
            val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_EMAIL, arrayOf(email))
                .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.email_subject))
                .putExtra(Intent.EXTRA_TEXT, getString(R.string.email_body))
            runCatching { startActivity(Intent.createChooser(intent, getString(R.string.choose_email_app))) }
                .onFailure {
                    Snackbar.make(binding.contextV, R.string.no_email_app, Snackbar.LENGTH_LONG).show()
                }
        }

        binding.btnApplyJob.setOnClickListener { vacancy?.let { showApplyDialog(it) } }
    }

    private fun show(job: Job) = with(binding) {
        txtJobTitle.text = job.title
        txtJobRecruiter.text = job.company
        txtJobAddress.text = listOf(job.address, job.state, job.country)
            .filter { it.isNotBlank() }.joinToString(", ")
        txtJobSalary.text = job.salary?.let { "$" + Validation.formatSalary(it) }.orEmpty()
        txtJobTime.text = listOf(job.timeFrom, job.timeUntil)
            .filter { it.isNotBlank() }.joinToString(" ~ ")
        txtJobCategory.text = job.category
        txtJobDescription.text = job.description
        txtJobSkills.text = job.skills
        txtJobPhone.text = job.phone
        txtJobEmail.text = job.email
        txtJobEducation.text = job.education
        btnCallJobView.isEnabled = job.phone.isNotBlank()
        btnEmailJobView.isEnabled = job.email.isNotBlank()
        showApplied(job.applied)
        pbJobView.isVisible = false
        lyJobView.isVisible = true
    }

    private fun showApplied(applied: Boolean) {
        binding.btnApplyJob.isEnabled = !applied
        binding.btnApplyJob.setText(if (applied) R.string.already_applied_button else R.string.apply_for_this_vacancy)
    }

    private fun showApplyDialog(job: Job) {
        val form = ActivityApplyBinding.inflate(layoutInflater)

        // Fill the form from the job seeker's profile; they can change anything before sending.
        lifecycleScope.launch {
            attempt { api.me() }.onSuccess { me ->
                val profile = me.hunter ?: return@onSuccess
                form.editName.setText(profile.name)
                if (profile.gender == "Female") form.radioButton2.isChecked = true
                else form.radioButton1.isChecked = true
                form.editEducation.setText(profile.education)
                form.editSkills.setText(profile.skills)
                form.editEmail.setText(profile.email.ifBlank { me.user.email })
                form.editPhone.setText(profile.phone)
            }
        }

        form.chkExperience.setOnCheckedChangeListener { _, checked ->
            form.lyExperience.isVisible = checked
        }
        fun yearsText(years: Int) = resources.getQuantityString(R.plurals.years, years, years)
        form.txtYears.text = yearsText(form.slYears.value.toInt())
        form.slYears.addOnChangeListener { _, value, _ -> form.txtYears.text = yearsText(value.toInt()) }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.application)
            .setView(form.root)
            .setPositiveButton(R.string.yes_apply, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val name = form.editName.text.toString().trim()
                val email = form.editEmail.text.toString().trim()
                val phone = form.editPhone.text.toString().trim()
                form.editName.error = if (Validation.isValidName(name)) null else getString(R.string.error_name_empty)
                form.editEmail.error = if (Validation.isValidEmail(email)) null else getString(R.string.error_email_invalid)
                form.editPhone.error = if (Validation.isValidPhone(phone)) null else getString(R.string.error_phone_invalid)
                if (form.editName.error != null || form.editEmail.error != null || form.editPhone.error != null) {
                    return@setOnClickListener
                }
                val experience = if (form.chkExperience.isChecked) form.txtYears.text.toString()
                else getString(R.string.no_experience)
                val application = ApplicationForm(
                    applicantName = name,
                    gender = if (form.radioButton2.isChecked) "Female" else "Male",
                    education = form.editEducation.text.toString().trim().take(Validation.MAX_TEXT_LENGTH),
                    skills = form.editSkills.text.toString().trim().take(Validation.MAX_TEXT_LENGTH),
                    email = email,
                    phone = phone,
                    experience = experience
                )
                dialog.dismiss()
                apply(job.id, application)
            }
        }
        dialog.show()
    }

    /** The server allows one application per vacancy and person, so a double tap can't send two. */
    private fun apply(jobId: Long, application: ApplicationForm) {
        binding.btnApplyJob.isEnabled = false
        lifecycleScope.launch {
            attempt { api.apply(jobId, application) }
                .onSuccess {
                    showApplied(true)
                    Snackbar.make(binding.contextV, R.string.applied, Snackbar.LENGTH_LONG).show()
                }
                .onFailure { error ->
                    val message = when ((error as? ApiException)?.code) {
                        ApiException.ALREADY_APPLIED -> getString(R.string.already_applied)
                        ApiException.DEADLINE_PASSED -> getString(R.string.deadline_passed)
                        else -> Account.errorMessage(this@JobViewActivity, error)
                    }
                    showApplied((error as? ApiException)?.code == ApiException.ALREADY_APPLIED)
                    Snackbar.make(binding.contextV, message, Snackbar.LENGTH_LONG).show()
                }
        }
    }

    companion object {
        const val EXTRA_JOB_ID = "jobID"
    }
}
