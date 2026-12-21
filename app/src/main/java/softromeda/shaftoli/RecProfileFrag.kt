package softromeda.shaftoli

import android.content.Intent
import android.graphics.Paint
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.RecruiterProfile
import softromeda.shaftoli.databinding.FragmentRecProfileBinding
import softromeda.shaftoli.databinding.RecProfileEditBinding

class RecProfileFrag : Fragment() {
    private var _binding: FragmentRecProfileBinding? = null
    private val binding get() = _binding!!
    private var profile: RecruiterProfile? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentRecProfileBinding.inflate(inflater, container, false)

        binding.txtProWebsite.paintFlags = binding.txtProWebsite.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        binding.txtProWebsite.setOnClickListener { openWebsite(binding.txtProWebsite.text.toString()) }
        binding.txtLogOut.setOnClickListener { confirmLogOut() }
        binding.btnAboutHunter.setOnClickListener {
            startActivity(Intent(requireContext(), AboutActivity::class.java))
        }
        binding.btnProfileEdit.setOnClickListener { profile?.let { showEditDialog(it) } }

        loadProfile()
        return binding.root
    }

    private fun loadProfile() {
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt { context.api.me() }
            if (_binding == null) return@launch
            result
                .onSuccess { me -> me.recruiter?.let { show(it) } }
                .onFailure { Snackbar.make(binding.root, Account.errorMessage(context, it), Snackbar.LENGTH_LONG).show() }
        }
    }

    private fun show(doc: RecruiterProfile) {
        val b = _binding ?: return
        profile = doc
        b.txtProName.text = doc.name
        b.txtProAddress.text = doc.address
        b.txtProField.text = doc.field
        b.txtProEmail.text = doc.email
        b.txtProPhone.text = doc.phone
        b.txtProWebsite.text = doc.website
        b.txtProEmployees.text = doc.employees
        b.txtProSelfIntro.text = doc.selfIntro
    }

    /** Opens the company site in a browser, only for an http or https address. */
    private fun openWebsite(raw: String) {
        val site = raw.trim()
        if (site.isBlank() || !Validation.isValidWebsite(site)) return
        val uri = Uri.parse(if (site.startsWith("http://") || site.startsWith("https://")) site else "https://$site")
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    private fun showEditDialog(doc: RecruiterProfile) {
        val form = RecProfileEditBinding.inflate(layoutInflater)
        form.txtEditName.setText(doc.name)
        form.txtEditAddress.setText(doc.address)
        form.txtEditField.setText(doc.field, false)
        form.txtEditField.setSimpleItems(requireContext().readRawLines(R.raw.job_categories).toTypedArray())
        form.txtEditEmail.setText(doc.email)
        form.txtEditPhone.setText(doc.phone)
        form.txtEditWebsite.setText(doc.website)
        form.txtEditEmployees.setText(doc.employees)
        form.txtEditSelfIntro.setText(doc.selfIntro)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_profile)
            .setIcon(R.drawable.ic_profile)
            .setView(form.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                fun EditText.value() = text.toString().trim()
                val name = form.txtEditName.value()
                val email = form.txtEditEmail.value()
                val phone = form.txtEditPhone.value()
                val website = form.txtEditWebsite.value()
                form.tilEditName.error = if (Validation.isValidName(name)) null else getString(R.string.error_name_empty)
                form.tilEditEmail.error = if (email.isBlank() || Validation.isValidEmail(email)) null
                else getString(R.string.error_email_invalid)
                form.tilEditPhone.error = if (Validation.isValidPhone(phone)) null else getString(R.string.error_phone_invalid)
                form.tilEditWebsite.error = if (Validation.isValidWebsite(website)) null
                else getString(R.string.error_website_invalid)
                if (listOf(form.tilEditName, form.tilEditEmail, form.tilEditPhone, form.tilEditWebsite)
                        .any { it.error != null }
                ) return@setOnClickListener

                val update = mapOf(
                    "name" to name,
                    "address" to form.txtEditAddress.value().take(Validation.MAX_TEXT_LENGTH),
                    "field" to form.txtEditField.value(),
                    "email" to email,
                    "phone" to phone,
                    "website" to website,
                    "employees" to form.txtEditEmployees.value().filter { it.isDigit() }.take(9),
                    "self_intro" to form.txtEditSelfIntro.value().take(Validation.MAX_TEXT_LENGTH)
                )
                dialog.dismiss()
                viewLifecycleOwner.lifecycleScope.launch {
                    val context = requireContext()
                    val result = attempt { context.api.updateProfile(update) }
                    val b = _binding ?: return@launch
                    result
                        .onSuccess { me ->
                            me.recruiter?.let { show(it) }
                            Snackbar.make(b.root, R.string.profile_updated, Snackbar.LENGTH_SHORT).show()
                        }
                        .onFailure { Snackbar.make(b.root, Account.errorMessage(context, it), Snackbar.LENGTH_LONG).show() }
                }
            }
        }
        dialog.show()
    }

    private fun confirmLogOut() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.log_out_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.log_out) { _, _ -> Account.signOut(requireActivity()) }
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
