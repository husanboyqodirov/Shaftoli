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
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.firestore
import softromeda.shaftoli.databinding.FragmentRecProfileBinding
import softromeda.shaftoli.databinding.RecProfileEditBinding

class RecProfileFrag : Fragment() {
    private var _binding: FragmentRecProfileBinding? = null
    private val binding get() = _binding!!
    private var profile: DocumentSnapshot? = null

    private val profileRef
        get() = Firebase.auth.currentUser?.uid?.let {
            Firebase.firestore.collection(UserRole.RECRUITER.collection).document(it)
        }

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
        profileRef?.get()?.addOnSuccessListener { doc ->
            val b = _binding ?: return@addOnSuccessListener
            profile = doc
            b.txtProName.text = doc.str("name")
            b.txtProAddress.text = doc.str("address")
            b.txtProField.text = doc.str("field")
            b.txtProEmail.text = doc.str("email")
            b.txtProPhone.text = doc.str("phone")
            b.txtProWebsite.text = doc.str("website")
            b.txtProEmployees.text = doc.str("employees")
            b.txtProSelfIntro.text = doc.str("self_intro")
        }?.addOnFailureListener {
            _binding?.let { Snackbar.make(it.root, R.string.error_loading, Snackbar.LENGTH_LONG).show() }
        }
    }

    /** Opens the company site in a browser, only for an http or https address. */
    private fun openWebsite(raw: String) {
        val site = raw.trim()
        if (site.isBlank() || !Validation.isValidWebsite(site)) return
        val uri = Uri.parse(if (site.startsWith("http://") || site.startsWith("https://")) site else "https://$site")
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    private fun showEditDialog(doc: DocumentSnapshot) {
        val form = RecProfileEditBinding.inflate(layoutInflater)
        form.txtEditName.setText(doc.str("name"))
        form.txtEditAddress.setText(doc.str("address"))
        form.txtEditField.setText(doc.str("field"), false)
        form.txtEditField.setSimpleItems(requireContext().readRawLines(R.raw.job_categories).toTypedArray())
        form.txtEditEmail.setText(doc.str("email"))
        form.txtEditPhone.setText(doc.str("phone"))
        form.txtEditWebsite.setText(doc.str("website"))
        form.txtEditEmployees.setText(doc.str("employees"))
        form.txtEditSelfIntro.setText(doc.str("self_intro"))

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
                    "employees" to form.txtEditEmployees.value().take(9),
                    "self_intro" to form.txtEditSelfIntro.value().take(Validation.MAX_TEXT_LENGTH)
                )
                dialog.dismiss()
                profileRef?.set(update, SetOptions.merge())
                    ?.addOnSuccessListener {
                        _binding?.let { Snackbar.make(it.root, R.string.profile_updated, Snackbar.LENGTH_SHORT).show() }
                        loadProfile()
                    }
                    ?.addOnFailureListener {
                        _binding?.let { Snackbar.make(it.root, R.string.error_generic, Snackbar.LENGTH_LONG).show() }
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
