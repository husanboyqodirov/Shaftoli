package softromeda.shaftoli

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.fragment.app.Fragment
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.FragmentRecVacancyBinding
import java.text.DateFormat
import java.util.Locale
import java.util.TimeZone

/** Form for a recruiter to post a new vacancy. */
class RecVacancyFrag : Fragment() {
    private var _binding: FragmentRecVacancyBinding? = null
    private val binding get() = _binding!!

    private var timeFrom = ""
    private var timeUntil = ""
    private var deadline = ""
    private var field = ""
    private var categories = ""

    private val pickCategory = registerForActivityResult(CategoryActivity.Pick()) { result ->
        if (result != null) {
            field = result.first
            categories = result.second
            _binding?.btnChooseCategory?.text = field
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecVacancyBinding.inflate(inflater, container, false)

        binding.txtCountryText.setSimpleItems(R.array.countries)
        binding.txtDegreeLevel.setSimpleItems(R.array.education_levels)

        binding.btnChooseCategory.setOnClickListener { pickCategory.launch(Unit) }
        binding.txtTimeFrom.setOnClickListener { pickTime(isStart = true) }
        binding.txtTimeUntil.setOnClickListener { pickTime(isStart = false) }
        binding.btnDeadline.setOnClickListener { pickDeadline() }
        binding.btnAnnounce.setOnClickListener {
            it.hideKeyboard()
            if (validate()) confirmAndPost()
        }

        fillFromProfile()
        return binding.root
    }

    private fun pickTime(isStart: Boolean) {
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(if (isStart) 9 else 18)
            .setMinute(0)
            .setTitleText(if (isStart) R.string.time_from else R.string.time_until)
            .build()
        picker.addOnPositiveButtonClickListener {
            // Zero-padded, so 9:05 is stored as "09:05" and not "9:5".
            val time = String.format(Locale.ROOT, "%02d:%02d", picker.hour, picker.minute)
            if (isStart) {
                timeFrom = time
                binding.txtTimeFrom.text = time
            } else {
                timeUntil = time
                binding.txtTimeUntil.text = time
            }
        }
        picker.show(childFragmentManager, "time")
    }

    private fun pickDeadline() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.select_deadline)
            .setCalendarConstraints(
                CalendarConstraints.Builder()
                    .setValidator(DateValidatorPointForward.now())
                    .build()
            )
            .build()
        picker.addOnPositiveButtonClickListener { millis ->
            // The picker returns midnight UTC for the chosen day, so format it in UTC too.
            val format = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.US)
            format.timeZone = TimeZone.getTimeZone("UTC")
            deadline = format.format(millis)
            binding.btnDeadline.text = deadline
        }
        picker.show(childFragmentManager, "deadline")
    }

    private fun EditText.value() = text.toString().trim()

    private fun validate(): Boolean = with(binding) {
        txtVacancyName.error = if (txtVacancyName.value().isBlank()) getString(R.string.error_required) else null
        txtRecruiter.error = if (txtRecruiter.value().isBlank()) getString(R.string.error_required) else null
        val salary = txtSalary.value()
        txtSalary.error = if (salary.isNotBlank() && Validation.parseSalary(salary) == null)
            getString(R.string.error_salary_invalid) else null
        txtPhone.error = if (Validation.isValidPhone(txtPhone.value())) null else getString(R.string.error_phone_invalid)
        val email = txtEmail.value()
        txtEmail.error = if (email.isBlank() || Validation.isValidEmail(email)) null else getString(R.string.error_email_invalid)

        val firstError = listOf(txtVacancyName, txtRecruiter, txtSalary, txtPhone, txtEmail)
            .firstOrNull { it.error != null }
        if (firstError != null) {
            firstError.requestFocus()
            return false
        }
        if (categories.isBlank()) {
            Snackbar.make(snackViewPost, R.string.choose_category_first, Snackbar.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun confirmAndPost() {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.confirm_post_title)
            .setMessage(R.string.confirm_post_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.post) { _, _ -> post() }
            .show()
    }

    private fun post() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        val vacancy = with(binding) {
            mapOf(
                "title" to txtVacancyName.value().take(Validation.MAX_NAME_LENGTH),
                "recruiter" to txtRecruiter.value().take(Validation.MAX_NAME_LENGTH),
                "address" to txtAddress.value().take(Validation.MAX_TEXT_LENGTH),
                "applicants" to "",
                "field" to field,
                "state" to txtState.value().take(Validation.MAX_NAME_LENGTH),
                "country" to txtCountryText.value(),
                "salary" to (Validation.parseSalary(txtSalary.value())?.let { Validation.formatSalary(it) } ?: ""),
                "education" to txtDegreeLevel.value(),
                "timeFrom" to timeFrom,
                "timeUntil" to timeUntil,
                "phone" to txtPhone.value(),
                "email" to txtEmail.value(),
                "description" to txtDescription.value().take(Validation.MAX_TEXT_LENGTH),
                "skills" to txtSkills.value().take(Validation.MAX_TEXT_LENGTH),
                "category" to categories,
                "deadline" to deadline,
                "rec_token" to uid,
                "created" to FieldValue.serverTimestamp()
            )
        }
        binding.btnAnnounce.isEnabled = false
        Firebase.firestore.collection(Vacancies.COLLECTION).add(vacancy)
            .addOnSuccessListener {
                val b = _binding ?: return@addOnSuccessListener
                b.btnAnnounce.isEnabled = true
                clearForm()
                Snackbar.make(b.snackViewPost, R.string.vacancy_posted, Snackbar.LENGTH_LONG).show()
            }
            .addOnFailureListener {
                val b = _binding ?: return@addOnFailureListener
                b.btnAnnounce.isEnabled = true
                Snackbar.make(b.snackViewPost, R.string.error_generic, Snackbar.LENGTH_LONG).show()
            }
    }

    /** Empties the vacancy-specific fields but keeps the recruiter's own contact details. */
    private fun clearForm() = with(binding) {
        listOf(txtVacancyName, txtAddress, txtState, txtSalary, txtDescription, txtSkills)
            .forEach { it.text = null }
        txtCountryText.setText("", false)
        txtDegreeLevel.setText("", false)
        timeFrom = ""; timeUntil = ""; deadline = ""; field = ""; categories = ""
        txtTimeFrom.setText(R.string.time_from)
        txtTimeUntil.setText(R.string.time_until)
        btnDeadline.setText(R.string.deadline)
        btnChooseCategory.setText(R.string.category)
    }

    private fun fillFromProfile() {
        val uid = Firebase.auth.currentUser?.uid ?: return
        Firebase.firestore.collection(UserRole.RECRUITER.collection).document(uid).get()
            .addOnSuccessListener { doc ->
                val b = _binding ?: return@addOnSuccessListener
                if (b.txtRecruiter.value().isBlank()) b.txtRecruiter.setText(doc.str("name"))
                if (b.txtEmail.value().isBlank()) b.txtEmail.setText(doc.str("email"))
                if (b.txtPhone.value().isBlank()) b.txtPhone.setText(doc.str("phone"))
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
