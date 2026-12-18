package softromeda.shaftoli

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.ActivityApplicantViewBinding

/** A recruiter's view of one applicant, with Accept and Reject. */
class ApplicantView : AppCompatActivity() {
    private lateinit var binding: ActivityApplicantViewBinding
    private val db = Firebase.firestore

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityApplicantViewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        val applicantToken = intent.getStringExtra(EXTRA_APPLICANT)
        val documentId = intent.getStringExtra(EXTRA_DOCUMENT)
        if (applicantToken.isNullOrBlank() || documentId.isNullOrBlank()) {
            finish()
            return
        }
        showStatus(intent.getStringExtra(EXTRA_STATUS).orEmpty())

        binding.btnModify.setOnClickListener {
            binding.lyConfirmResult.isVisible = false
            binding.lyConfirm.isVisible = true
        }
        binding.btnAccept.setOnClickListener { setStatus(ApplicationStatus.ACCEPTED, documentId) }
        binding.btnReject.setOnClickListener { setStatus(ApplicationStatus.REJECTED, documentId) }

        db.collection("applications").document(documentId).get()
            .addOnSuccessListener { application ->
                db.collection(UserRole.JOB_HUNTER.collection).document(applicantToken).get()
                    .addOnSuccessListener { profile -> showProfile(profile, application) }
                    .addOnFailureListener { showError() }
            }
            .addOnFailureListener { showError() }
    }

    private fun showStatus(status: String) {
        val decided = status == ApplicationStatus.ACCEPTED || status == ApplicationStatus.REJECTED
        binding.lyConfirm.isVisible = !decided
        binding.lyConfirmResult.isVisible = decided
        if (decided) {
            binding.txtStatus.setText(
                if (status == ApplicationStatus.ACCEPTED) R.string.status_you_accepted
                else R.string.status_you_rejected
            )
        }
    }

    private fun setStatus(status: String, documentId: String) {
        binding.btnAccept.isEnabled = false
        binding.btnReject.isEnabled = false
        // update() changes only the status and fails if the application was deleted.
        db.collection("applications").document(documentId)
            .update("status", status)
            .addOnSuccessListener { showStatus(status) }
            .addOnFailureListener { showError() }
            .addOnCompleteListener {
                binding.btnAccept.isEnabled = true
                binding.btnReject.isEnabled = true
            }
    }

    /** Uses what the applicant sent with this application, and their profile for the rest. */
    private fun showProfile(profile: DocumentSnapshot, application: DocumentSnapshot) = with(binding) {
        fun pick(key: String) = application.str(key).ifBlank { profile.str(key) }
        val gender = pick("gender")
        txtProName.text = application.str("applicant_name").ifBlank { profile.str("name") }
        txtProGender.text = gender
        profileImage.setImageResource(
            if (gender == "Female") R.drawable.profile_female else R.drawable.profile_male
        )
        txtProAddress.text = profile.str("address")
        txtProEducation.text = pick("education")
        txtProSkills.text = pick("skills")
        txtProField.text = profile.str("field")
        txtProEmail.text = pick("email")
        txtProPhone.text = pick("phone")
        val experience = application.str("experience")
        txtProWorkHistory.text = listOf(
            if (experience.isBlank()) "" else getString(R.string.experience_value, experience),
            profile.str("work_history")
        ).filter { it.isNotBlank() }.joinToString("\n")
        txtProSelfIntro.text = profile.str("self_intro")
    }

    private fun showError() {
        Snackbar.make(binding.root, R.string.error_generic, Snackbar.LENGTH_LONG).show()
    }

    companion object {
        const val EXTRA_APPLICANT = "applicantToken"
        const val EXTRA_DOCUMENT = "documentID"
        const val EXTRA_STATUS = "status"
    }
}
