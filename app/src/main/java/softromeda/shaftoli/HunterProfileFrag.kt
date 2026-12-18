package softromeda.shaftoli

import android.content.Intent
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
import softromeda.shaftoli.databinding.FragmentHunterProfileBinding
import softromeda.shaftoli.databinding.HunterProfileEditBinding

class HunterProfileFrag : Fragment() {
    private var _binding: FragmentHunterProfileBinding? = null
    private val binding get() = _binding!!
    private var profile: DocumentSnapshot? = null

    private val profileRef
        get() = Firebase.auth.currentUser?.uid?.let {
            Firebase.firestore.collection(UserRole.JOB_HUNTER.collection).document(it)
        }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHunterProfileBinding.inflate(inflater, container, false)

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
            b.txtProGender.text = doc.str("gender")
            b.profileImage.setImageResource(
                if (doc.str("gender") == "Female") R.drawable.profile_female else R.drawable.profile_male
            )
            b.txtProAddress.text = doc.str("address")
            b.txtProEducation.text = doc.str("education")
            b.txtProSkills.text = doc.str("skills")
            b.txtProField.text = doc.str("field")
            b.txtProEmail.text = doc.str("email")
            b.txtProPhone.text = doc.str("phone")
            b.txtProWorkHistory.text = doc.str("work_history")
            b.txtProSelfIntro.text = doc.str("self_intro")
        }?.addOnFailureListener {
            _binding?.let { Snackbar.make(it.root, R.string.error_loading, Snackbar.LENGTH_LONG).show() }
        }
    }

    private fun showEditDialog(doc: DocumentSnapshot) {
        val form = HunterProfileEditBinding.inflate(layoutInflater)
        form.txtEditName.setText(doc.str("name"))
        if (doc.str("gender") == "Female") form.btnFemale.isChecked = true else form.btnMale.isChecked = true
        form.txtEditAddress.setText(doc.str("address"))
        form.txtEditField.setText(doc.str("field"), false)
        form.txtEditField.setSimpleItems(requireContext().readRawLines(R.raw.job_categories).toTypedArray())
        form.txtEditEducation.setText(doc.str("education"))
        form.txtEditSkills.setText(doc.str("skills"))
        form.txtEditEmail.setText(doc.str("email"))
        form.txtEditPhone.setText(doc.str("phone"))
        form.txtEditWorkHisotry.setText(doc.str("work_history"))
        form.txtEditSelfIntro.setText(doc.str("self_intro"))

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.edit_profile)
            .setIcon(R.drawable.ic_profile)
            .setView(form.root)
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .create()
        // The Save button checks the form first and keeps the dialog open if something is wrong.
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                fun EditText.value() = text.toString().trim()
                val name = form.txtEditName.value()
                val email = form.txtEditEmail.value()
                val phone = form.txtEditPhone.value()
                form.tilEditName.error = if (Validation.isValidName(name)) null else getString(R.string.error_name_empty)
                form.tilEditEmail.error = if (email.isBlank() || Validation.isValidEmail(email)) null
                else getString(R.string.error_email_invalid)
                form.tilEditPhone.error = if (Validation.isValidPhone(phone)) null else getString(R.string.error_phone_invalid)
                if (form.tilEditName.error != null || form.tilEditEmail.error != null || form.tilEditPhone.error != null) {
                    return@setOnClickListener
                }
                val field = form.txtEditField.value()
                val update = mapOf(
                    "name" to name,
                    "gender" to if (form.btnFemale.isChecked) "Female" else "Male",
                    "address" to form.txtEditAddress.value().take(Validation.MAX_TEXT_LENGTH),
                    "field" to field,
                    "education" to form.txtEditEducation.value().take(Validation.MAX_TEXT_LENGTH),
                    "skills" to form.txtEditSkills.value().take(Validation.MAX_TEXT_LENGTH),
                    "email" to email,
                    "phone" to phone,
                    "work_history" to form.txtEditWorkHisotry.value().take(Validation.MAX_TEXT_LENGTH),
                    "self_intro" to form.txtEditSelfIntro.value().take(Validation.MAX_TEXT_LENGTH)
                )
                dialog.dismiss()
                profileRef?.set(update, SetOptions.merge())
                    ?.addOnSuccessListener {
                        Prefs.of(requireContext()).edit().putString(Prefs.MY_FIELD, field).apply()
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
