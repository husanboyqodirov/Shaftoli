package softromeda.shaftoli

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApplicationDetail
import softromeda.shaftoli.api.Status
import softromeda.shaftoli.databinding.ActivityApplicationStatusBinding

/** A job seeker's view of one of their applications: its steps so far, and a chat with the recruiter. */
class ApplicationStatusActivity : AppCompatActivity() {
    private lateinit var binding: ActivityApplicationStatusBinding
    private var applicationId = 0L
    private var detail: ApplicationDetail? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityApplicationStatusBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        applicationId = intent.getLongExtra(EXTRA_APPLICATION, 0)
        if (applicationId == 0L) {
            finish()
            return
        }
        binding.btnChat.setOnClickListener { startActivity(ChatActivity.intent(this, applicationId)) }
        binding.btnViewJob.setOnClickListener { detail?.let { Vacancies.open(this, it.application.jobId) } }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            attempt { api.application(applicationId) }
                .onSuccess { show(it) }
                .onFailure {
                    binding.progress.isVisible = false
                    Snackbar.make(binding.root, Account.errorMessage(this@ApplicationStatusActivity, it), Snackbar.LENGTH_LONG).show()
                }
        }
    }

    private fun show(detail: ApplicationDetail) = with(binding) {
        this@ApplicationStatusActivity.detail = detail
        val application = detail.application
        progress.isVisible = false
        txtJobTitle.text = application.jobTitle
        txtCompany.text = application.company
        txtAppliedOn.text = getString(R.string.applied_on, Dates.date(application.createdAt))
        StatusSteps.bind(statusSteps, application.status, detail.history)
        txtNextStep.setText(
            when (application.status) {
                Status.REVIEWED -> R.string.next_step_reviewed
                Status.INTERVIEW -> R.string.next_step_interview
                Status.OFFER -> R.string.next_step_offer
                Status.REJECTED -> R.string.next_step_rejected
                else -> R.string.next_step_applied
            }
        )
        btnChat.text = if (application.unreadCount > 0) getString(R.string.message_recruiter_unread, application.unreadCount)
        else getString(R.string.message_recruiter)
    }

    companion object {
        private const val EXTRA_APPLICATION = "applicationId"

        fun intent(context: Context, applicationId: Long): Intent =
            Intent(context, ApplicationStatusActivity::class.java).putExtra(EXTRA_APPLICATION, applicationId)
    }
}
