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
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiException
import softromeda.shaftoli.databinding.LoginBinding
import softromeda.shaftoli.push.Push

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
        lifecycleScope.launch {
            attempt { api.login(email, password) }
                .onSuccess { result ->
                    val role = UserRole.fromApi(result.me.user.role)
                    if (role == null) {
                        setLoading(false)
                        showMessage(getString(R.string.error_no_profile))
                        return@onSuccess
                    }
                    session.save(result.token, result.me)
                    Push.registerWithBackend(this@LoginActivity)
                    startActivity(Account.homeIntent(this@LoginActivity, role))
                    finish()
                }
                .onFailure { error ->
                    setLoading(false)
                    if (error is ApiException && error.code == ApiException.EMAIL_NOT_VERIFIED) {
                        showVerifyEmailDialog(email)
                    } else {
                        showMessage(Account.errorMessage(this@LoginActivity, error))
                    }
                }
        }
    }

    /** Unconfirmed accounts can't sign in; offer to send the confirmation email again. */
    private fun showVerifyEmailDialog(email: String) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.verify_email_title)
            .setMessage(getString(R.string.verify_email_message, email))
            .setPositiveButton(R.string.ok, null)
            .setNeutralButton(R.string.resend_email) { _, _ ->
                lifecycleScope.launch {
                    val result = attempt { api.resendVerification(email) }
                    showMessage(
                        if (result.isSuccess) getString(R.string.verification_sent)
                        else Account.errorMessage(this@LoginActivity, result.exceptionOrNull())
                    )
                }
            }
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
                lifecycleScope.launch {
                    // The server answers the same whether or not the address has an account,
                    // so the form can't be used to find out who is registered.
                    val result = attempt { api.requestPasswordReset(email) }
                    dialog.dismiss()
                    showMessage(
                        if (result.isSuccess) getString(R.string.reset_password_sent)
                        else Account.errorMessage(this@LoginActivity, result.exceptionOrNull())
                    )
                }
            }
        }
        dialog.show()
    }

    private fun showMessage(message: String) {
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }
}
