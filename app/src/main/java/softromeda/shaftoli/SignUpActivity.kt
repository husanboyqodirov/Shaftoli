package softromeda.shaftoli

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import com.google.firebase.firestore.firestore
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
        val gender = if (binding.btnMale.isChecked) "Male" else "Female"

        setLoading(true)
        Firebase.auth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    setLoading(false)
                    showMessage(getString(R.string.error_generic))
                    return@addOnSuccessListener
                }
                user.updateProfile(userProfileChangeRequest { displayName = name })
                saveProfile(user, role, name, email, gender)
            }
            .addOnFailureListener { error ->
                setLoading(false)
                showMessage(Account.errorMessage(this, error))
            }
    }

    private fun saveProfile(
        user: FirebaseUser,
        role: UserRole,
        name: String,
        email: String,
        gender: String
    ) {
        // The password is never stored here: Firebase Authentication keeps it securely.
        val profile: Map<String, String> = when (role) {
            UserRole.JOB_HUNTER -> mapOf(
                "name" to name,
                "gender" to gender,
                "address" to "",
                "education" to "",
                "email" to email,
                "favorites" to "",
                "phone" to "",
                "skills" to "",
                "field" to "",
                "self_intro" to "",
                "work_history" to "",
                "token" to user.uid
            )
            UserRole.RECRUITER -> mapOf(
                "name" to name,
                "address" to "",
                "email" to email,
                "employees" to "",
                "phone" to "",
                "field" to "",
                "self_intro" to "",
                "website" to "",
                "token" to user.uid
            )
        }

        Firebase.firestore.collection(role.collection).document(user.uid)
            .set(profile)
            .addOnSuccessListener {
                user.sendEmailVerification().addOnCompleteListener {
                    // New accounts sign in only after confirming their email address.
                    Firebase.auth.signOut()
                    setLoading(false)
                    MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.registered_title)
                        .setMessage(getString(R.string.registered_message, email))
                        .setCancelable(false)
                        .setPositiveButton(R.string.go_to_login) { _, _ -> openLogin() }
                        .show()
                }
            }
            .addOnFailureListener {
                // Don't leave an account behind that has no profile.
                user.delete()
                setLoading(false)
                showMessage(getString(R.string.error_registration))
            }
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}
