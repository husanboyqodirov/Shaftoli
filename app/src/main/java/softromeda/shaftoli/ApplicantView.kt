package softromeda.shaftoli

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApplicationDetail
import softromeda.shaftoli.api.Status
import softromeda.shaftoli.databinding.ActivityApplicantViewBinding

/**
 * A recruiter's view of one application: the applicant's details and resume, where the application
 * stands, a button to move it to its next step, and a chat with the applicant.
 */
class ApplicantView : AppCompatActivity() {
    private lateinit var binding: ActivityApplicantViewBinding
    private var detail: ApplicationDetail? = null
    private var applicationId = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityApplicantViewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        applicationId = intent.getLongExtra(EXTRA_APPLICATION, 0)
        if (applicationId == 0L) {
            finish()
            return
        }

        binding.btnChangeStatus.setOnClickListener { detail?.let { chooseStatus(it) } }
        binding.btnChat.setOnClickListener { startActivity(ChatActivity.intent(this, applicationId)) }
        binding.btnResume.setOnClickListener { openResume() }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            attempt { api.application(applicationId) }
                .onSuccess { show(it) }
                .onFailure { showError(it) }
        }
    }

    /** Uses what the applicant sent with this application, and their profile for the rest. */
    private fun show(detail: ApplicationDetail) = with(binding) {
        this@ApplicantView.detail = detail
        val application = detail.application
        val profile = detail.applicantProfile
        fun pick(sent: String, fromProfile: String?) = sent.ifBlank { fromProfile.orEmpty() }

        val gender = pick(application.gender, profile?.gender)
        txtProName.text = pick(application.applicantName, profile?.name)
        txtProGender.text = gender
        profileImage.setImageResource(if (gender == "Female") R.drawable.profile_female else R.drawable.profile_male)
        txtProAddress.text = profile?.address.orEmpty()
        txtProEducation.text = pick(application.education, profile?.education)
        txtProSkills.text = pick(application.skills, profile?.skills)
        txtProField.text = profile?.field.orEmpty()
        txtProEmail.text = pick(application.email, profile?.email)
        txtProPhone.text = pick(application.phone, profile?.phone)
        txtProWorkHistory.text = listOf(
            if (application.experience.isBlank()) "" else getString(R.string.experience_value, application.experience),
            profile?.workHistory.orEmpty()
        ).filter { it.isNotBlank() }.joinToString("\n")
        txtProSelfIntro.text = profile?.selfIntro.orEmpty()

        txtAppliedFor.text = getString(R.string.applied_for, application.jobTitle, Dates.date(application.createdAt))
        StatusSteps.bind(statusSteps, application.status, detail.history)
        btnChangeStatus.isEnabled = !Status.isFinal(application.status)
        btnResume.isVisible = profile?.resume != null
        btnChat.text = if (application.unreadCount > 0) getString(R.string.message_applicant_unread, application.unreadCount)
        else getString(R.string.message_applicant)
    }

    /** Offers the steps the application can move to, then confirms before sending. */
    private fun chooseStatus(detail: ApplicationDetail) {
        val options = Status.nextOptions(detail.application.status)
        if (options.isEmpty()) return
        val labels = options.map { getString(StatusUi.label(it)) }.toTypedArray()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.update_status)
            .setItems(labels) { _, which ->
                val status = options[which]
                MaterialAlertDialogBuilder(this)
                    .setMessage(getString(R.string.confirm_status_change, labels[which], detail.application.applicantName))
                    .setNegativeButton(R.string.cancel, null)
                    .setPositiveButton(R.string.ok) { _, _ -> setStatus(status) }
                    .show()
            }
            .show()
    }

    private fun setStatus(status: String) {
        binding.btnChangeStatus.isEnabled = false
        lifecycleScope.launch {
            attempt { api.setStatus(applicationId, status) }
                .onSuccess {
                    Snackbar.make(binding.root, R.string.status_updated, Snackbar.LENGTH_SHORT).show()
                    load()
                }
                .onFailure {
                    binding.btnChangeStatus.isEnabled = true
                    showError(it)
                }
        }
    }

    private fun openResume() {
        val detail = detail ?: return
        val resume = detail.applicantProfile?.resume ?: return
        binding.btnResume.isEnabled = false
        lifecycleScope.launch {
            attempt { ResumeFiles.open(this@ApplicantView, detail.application.applicantId, resume.fileName) }
                .onFailure {
                    Snackbar.make(binding.root, ResumeFiles.errorMessage(this@ApplicantView, it), Snackbar.LENGTH_LONG).show()
                }
            binding.btnResume.isEnabled = true
        }
    }

    private fun showError(error: Throwable) {
        Snackbar.make(binding.root, Account.errorMessage(this, error), Snackbar.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_APPLICATION = "applicationId"

        fun intent(context: Context, applicationId: Long): Intent =
            Intent(context, ApplicantView::class.java).putExtra(EXTRA_APPLICATION, applicationId)
    }
}
