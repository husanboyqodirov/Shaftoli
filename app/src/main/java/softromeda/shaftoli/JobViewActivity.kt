package softromeda.shaftoli

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.ActivityApplyBinding
import softromeda.shaftoli.databinding.ActivityJobViewBinding

/** Shows one vacancy and lets a job hunter apply for it. */
class JobViewActivity : AppCompatActivity() {
    private lateinit var binding: ActivityJobViewBinding
    private val db = Firebase.firestore
    private var vacancy: DocumentSnapshot? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityJobViewBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        val jobId = intent.getStringExtra(EXTRA_JOB_ID)
        if (jobId.isNullOrBlank()) {
            finish()
            return
        }

        // Recruiters open this screen to look at their own posts, so they get no Apply button.
        binding.btnApplyJob.isVisible =
            UserRole.fromPref(Prefs.of(this).getString(Prefs.USER_TYPE, null)) == UserRole.JOB_HUNTER

        db.collection(Vacancies.COLLECTION).document(jobId).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    Snackbar.make(binding.contextV, R.string.vacancy_removed, Snackbar.LENGTH_LONG).show()
                    binding.pbJobView.isVisible = false
                    binding.btnApplyJob.isVisible = false
                    return@addOnSuccessListener
                }
                vacancy = doc
                show(doc)
            }
            .addOnFailureListener {
                binding.pbJobView.isVisible = false
                Snackbar.make(binding.contextV, R.string.error_loading, Snackbar.LENGTH_LONG).show()
            }

        binding.btnCallJobView.setOnClickListener {
            val phone = vacancy?.str("phone").orEmpty()
            if (phone.isNotBlank()) {
                startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)))
            }
        }

        binding.btnEmailJobView.setOnClickListener {
            val email = vacancy?.str("email").orEmpty()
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

    private fun show(doc: DocumentSnapshot) = with(binding) {
        txtJobTitle.text = doc.str("title")
        txtJobRecruiter.text = doc.str("recruiter")
        txtJobAddress.text = listOf(doc.str("address"), doc.str("state"), doc.str("country"))
            .filter { it.isNotBlank() }.joinToString(", ")
        txtJobSalary.text = doc.str("salary").let { if (it.isBlank()) "" else "$$it" }
        txtJobTime.text = listOf(doc.str("timeFrom"), doc.str("timeUntil"))
            .filter { it.isNotBlank() }.joinToString(" ~ ")
        txtJobCategory.text = doc.str("category")
        txtJobDescription.text = doc.str("description")
        txtJobSkills.text = doc.str("skills")
        txtJobPhone.text = doc.str("phone")
        txtJobEmail.text = doc.str("email")
        txtJobEducation.text = doc.str("education")
        btnCallJobView.isEnabled = doc.str("phone").isNotBlank()
        btnEmailJobView.isEnabled = doc.str("email").isNotBlank()
        pbJobView.isVisible = false
        lyJobView.isVisible = true
    }

    private fun showApplyDialog(job: DocumentSnapshot) {
        val user = Firebase.auth.currentUser ?: return
        val form = ActivityApplyBinding.inflate(layoutInflater)

        db.collection(UserRole.JOB_HUNTER.collection).document(user.uid).get()
            .addOnSuccessListener { me ->
                form.editName.setText(me.str("name"))
                if (me.str("gender") == "Female") form.radioButton2.isChecked = true
                else form.radioButton1.isChecked = true
                form.editEducation.setText(me.str("education"))
                form.editSkills.setText(me.str("skills"))
                form.editEmail.setText(me.str("email").ifBlank { user.email.orEmpty() })
                form.editPhone.setText(me.str("phone"))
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
                val application = hashMapOf(
                    "job_id" to job.id,
                    "recruiter" to job.str("rec_token"),
                    "rec_name" to job.str("recruiter"),
                    "applicant_token" to user.uid,
                    "applicant_name" to name,
                    "gender" to if (form.radioButton2.isChecked) "Female" else "Male",
                    "job_title" to job.str("title"),
                    "education" to form.editEducation.text.toString().trim().take(Validation.MAX_TEXT_LENGTH),
                    "skills" to form.editSkills.text.toString().trim().take(Validation.MAX_TEXT_LENGTH),
                    "email" to email,
                    "phone" to phone,
                    "experience" to experience,
                    "status" to ApplicationStatus.WAITING,
                    "date" to FieldValue.serverTimestamp()
                )
                dialog.dismiss()
                apply(job.id, user.uid, application)
            }
        }
        dialog.show()
    }

    /**
     * Saves the application and marks the vacancy in one transaction, so two quick taps
     * can't send the same application twice. The application id is fixed per job and user
     * for the same reason.
     */
    private fun apply(jobId: String, uid: String, application: Map<String, Any>) {
        binding.btnApplyJob.isEnabled = false
        val vacancyRef = db.collection(Vacancies.COLLECTION).document(jobId)
        val applicationRef = db.collection("applications").document("${jobId}_$uid")
        db.runTransaction { tx ->
            val current = tx.get(vacancyRef)
            val applicants = current.str("applicants")
            if (applicants.contains(uid) || tx.get(applicationRef).exists()) {
                false
            } else {
                tx.set(
                    vacancyRef,
                    mapOf("applicants" to "$uid$applicants", "new_applicant" to "true"),
                    SetOptions.merge()
                )
                tx.set(applicationRef, application)
                true
            }
        }.addOnSuccessListener { applied ->
            binding.btnApplyJob.isEnabled = true
            Snackbar.make(
                binding.contextV,
                if (applied) R.string.applied else R.string.already_applied,
                Snackbar.LENGTH_LONG
            ).show()
        }.addOnFailureListener {
            binding.btnApplyJob.isEnabled = true
            Snackbar.make(binding.contextV, R.string.error_generic, Snackbar.LENGTH_LONG).show()
        }
    }

    companion object {
        const val EXTRA_JOB_ID = "jobID"
    }
}
