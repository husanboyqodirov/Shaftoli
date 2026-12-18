package softromeda.shaftoli

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import softromeda.shaftoli.databinding.LoginBinding

class LoginActivity : AppCompatActivity() {
    private lateinit var binding: LoginBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = LoginBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySystemBarPadding()

        binding.btnLogin.setOnClickListener {
            it.hideKeyboard()
            loginUser()
        }
        binding.etLoginPass.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                v.hideKeyboard()
                loginUser()
                true
            } else false
        }
        binding.tvForgotPassword.setOnClickListener { showPasswordReset() }
        binding.tvRegisterHere.setOnClickListener {
            startActivity(Intent(this, SignUpActivity::class.java))
            finish()
        }
    }

    private fun setLoading(loading: Boolean) {
        binding.prBarLogin.visibility = if (loading) View.VISIBLE else View.GONE
        binding.btnLogin.isEnabled = !loading
    }

    private fun loginUser() {
        val email = binding.etLoginEmail.text.toString().trim()
        val password = binding.etLoginPass.text.toString()
        binding.etLoginEmail.error = null
        binding.etLoginPass.error = null

        if (!Validation.isValidEmail(email)) {
            binding.etLoginEmail.error = getString(R.string.error_email_invalid)
            binding.etLoginEmail.requestFocus()
            return
        }
        if (password.isEmpty()) {
            binding.etLoginPass.error = getString(R.string.error_password_empty)
            binding.etLoginPass.requestFocus()
            return
        }

        setLoading(true)
        Firebase.auth.signInWithEmailAndPassword(email, password)
            .addOnSuccessListener { result ->
                val user = result.user
                if (user == null) {
                    setLoading(false)
                    showMessage(getString(R.string.error_generic))
                } else if (!user.isEmailVerified) {
                    setLoading(false)
                    showVerifyEmailDialog(user)
                } else {
                    openHome(user)
                }
            }
            .addOnFailureListener { error ->
                setLoading(false)
                showMessage(Account.errorMessage(this, error))
            }
    }

    private fun openHome(user: FirebaseUser) {
        Account.resolveRole(
            user.uid,
            onResult = { role, profile ->
                if (role == null || profile == null) {
                    setLoading(false)
                    Firebase.auth.signOut()
                    showMessage(getString(R.string.error_no_profile))
                } else {
                    Account.removeLegacyPassword(profile)
                    Account.remember(this, role, profile)
                    startActivity(Account.homeIntent(this, role))
                    finish()
                }
            },
            onError = {
                setLoading(false)
                Firebase.auth.signOut()
                showMessage(getString(R.string.error_network))
            }
        )
    }

    /** Unverified accounts can't sign in; offer to send the verification email again. */
    private fun showVerifyEmailDialog(user: FirebaseUser) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.verify_email_title)
            .setMessage(getString(R.string.verify_email_message, user.email.orEmpty()))
            .setPositiveButton(R.string.ok) { _, _ -> Firebase.auth.signOut() }
            .setNeutralButton(R.string.resend_email) { _, _ ->
                user.sendEmailVerification()
                    .addOnCompleteListener { task ->
                        Firebase.auth.signOut()
                        showMessage(
                            getString(
                                if (task.isSuccessful) R.string.verification_sent
                                else R.string.error_too_many_attempts
                            )
                        )
                    }
            }
            .setOnCancelListener { Firebase.auth.signOut() }
            .show()
    }

    private fun showPasswordReset() {
        val dialogView = layoutInflater.inflate(R.layout.dialog_reset_password, null)
        val emailField = dialogView.findViewById<TextInputEditText>(R.id.etResetEmail)
        emailField.setText(binding.etLoginEmail.text)

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.reset_password_title)
            .setMessage(R.string.reset_password_message)
            .setView(dialogView)
            .setPositiveButton(R.string.send, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val email = emailField.text.toString().trim()
                if (!Validation.isValidEmail(email)) {
                    emailField.error = getString(R.string.error_email_invalid)
                    return@setOnClickListener
                }
                // The same message is shown whether or not the address has an account,
                // so the form can't be used to find out who is registered.
                Firebase.auth.sendPasswordResetEmail(email)
                    .addOnCompleteListener {
                        dialog.dismiss()
                        showMessage(getString(R.string.reset_password_sent))
                    }
            }
        }
        dialog.show()
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}
