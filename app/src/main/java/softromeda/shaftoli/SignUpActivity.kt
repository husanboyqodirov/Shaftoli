package softromeda.shaftoli

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiException
import softromeda.shaftoli.databinding.SignupBinding

class SignUpActivity : AppCompatActivity() {
    private lateinit var binding: SignupBinding

    private val selectedRole: UserRole
        get() = if (binding.roleToggle.checkedButtonId == R.id.radioButton2) UserRole.RECRUITER
        else UserRole.JOB_HUNTER

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = SignupBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        binding.btnRegister.setOnClickListener {
            it.hideKeyboard()
            createUser()
        }
        binding.etRegConfPass.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                v.hideKeyboard()
                createUser()
                true
            } else false
        }
        binding.tvLoginHere.setOnClickListener { openLogin() }

        // Gender is only asked of job hunters.
        binding.roleToggle.addOnButtonCheckedListener { _, _, _ ->
            binding.rdGender.visibility =
                if (selectedRole == UserRole.JOB_HUNTER) View.VISIBLE else View.GONE
        }
    }

    private fun openLogin() {
        startActivity(Intent(this, LoginActivity::class.java))
        finish()
    }

    private fun setLoading(loading: Boolean) {
        binding.progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnRegister.isEnabled = !loading
    }

    /** Checks every field and shows the problem next to it. Returns true when all are valid. */
    private fun validate(): Boolean {
        val name = binding.etRegName.text.toString()
        val email = binding.etRegEmail.text.toString()
        val password = binding.etRegPass.text.toString()
        val confirm = binding.etRegConfPass.text.toString()

        binding.tilRegName.error = null
        binding.tilRegEmail.error = null
        binding.tilRegPass.error = null
        binding.tilRegConfPass.error = null

        var valid = true
        if (!Validation.isValidName(name)) {
            binding.tilRegName.error = getString(R.string.error_name_empty)
            valid = false
        }
        if (!Validation.isValidEmail(email)) {
            binding.tilRegEmail.error = getString(R.string.error_email_invalid)
            valid = false
        }
        if (!Validation.isStrongPassword(password)) {
            binding.tilRegPass.error = getString(R.string.password_rules)
            valid = false
        }
        if (password != confirm) {
            binding.tilRegConfPass.error = getString(R.string.error_password_mismatch)
            valid = false
        }
        if (selectedRole == UserRole.JOB_HUNTER &&
            !binding.btnMale.isChecked && !binding.btnFemale.isChecked
        ) {
            showMessage(getString(R.string.error_gender_empty))
            valid = false
        }
        return valid
    }

    private fun createUser() {
        if (!validate()) return

        val name = binding.etRegName.text.toString().trim()
        val email = binding.etRegEmail.text.toString().trim()
        val password = binding.etRegPass.text.toString()
        val role = selectedRole
        val gender = if (role == UserRole.JOB_HUNTER) {
            if (binding.btnMale.isChecked) "Male" else "Female"
        } else ""

        setLoading(true)
        lifecycleScope.launch {
            attempt { api.register(email, password, role.apiValue, name, gender) }
                .onSuccess { result ->
                    setLoading(false)
                    // New accounts sign in only after confirming their email address.
                    MaterialAlertDialogBuilder(this@SignUpActivity)
                        .setTitle(R.string.registered_title)
                        .setMessage(
                            if (result.verificationRequired) getString(R.string.registered_message, email)
                            else getString(R.string.registered_message_no_verification)
                        )
                        .setCancelable(false)
                        .setPositiveButton(R.string.go_to_login) { _, _ -> openLogin() }
                        .show()
                }
                .onFailure { error ->
                    setLoading(false)
                    if (error is ApiException && error.code == ApiException.EMAIL_IN_USE) {
                        binding.tilRegEmail.error = getString(R.string.error_email_in_use)
                    } else if (error is ApiException && error.fields.isNotEmpty()) {
                        // The server checks the same rules; show its message next to the field.
                        error.fields["email"]?.let { binding.tilRegEmail.error = it }
                        error.fields["password"]?.let { binding.tilRegPass.error = it }
                        error.fields["name"]?.let { binding.tilRegName.error = it }
                        error.fields["gender"]?.let { showMessage(getString(R.string.error_gender_empty)) }
                    } else {
                        showMessage(Account.errorMessage(this@SignUpActivity, error))
                    }
                }
        }
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}
