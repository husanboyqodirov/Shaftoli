package softromeda.shaftoli

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.Formatter
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.HunterProfile
import softromeda.shaftoli.api.Me
import softromeda.shaftoli.databinding.FragmentHunterProfileBinding
import softromeda.shaftoli.databinding.HunterProfileEditBinding

class HunterProfileFrag : Fragment() {
    private var _binding: FragmentHunterProfileBinding? = null
    private val binding get() = _binding!!
    private var me: Me? = null

    private val pickResume = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) uploadResume(uri)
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
        binding.btnProfileEdit.setOnClickListener { me?.hunter?.let { showEditDialog(it) } }
        binding.btnResumeUpload.setOnClickListener { pickResume.launch(arrayOf("application/pdf")) }
        binding.btnResumeOpen.setOnClickListener { openResume() }
        binding.btnResumeRemove.setOnClickListener { confirmRemoveResume() }

        loadProfile()
        return binding.root
    }

    private fun loadProfile() {
        viewLifecycleOwner.lifecycleScope.launch {
            val result = attempt { requireContext().api.me() }
            val b = _binding ?: return@launch
            result
                .onSuccess { show(it) }
                .onFailure { Snackbar.make(b.root, Account.errorMessage(requireContext(), it), Snackbar.LENGTH_LONG).show() }
        }
    }

    private fun show(me: Me) {
        val b = _binding ?: return
        this.me = me
        requireContext().session.update(me)
        val profile = me.hunter ?: return
        b.txtProName.text = profile.name
        b.txtProGender.text = profile.gender
        b.profileImage.setImageResource(
            if (profile.gender == "Female") R.drawable.profile_female else R.drawable.profile_male
        )
        b.txtProAddress.text = profile.address
        b.txtProEducation.text = profile.education
        b.txtProSkills.text = profile.skills
        b.txtProField.text = profile.field
        b.txtProEmail.text = profile.email
        b.txtProPhone.text = profile.phone
        b.txtProWorkHistory.text = profile.workHistory
        b.txtProSelfIntro.text = profile.selfIntro

        val resume = profile.resume
        b.txtResumeName.text = if (resume == null) getString(R.string.no_resume)
        else getString(R.string.resume_file, resume.fileName, Formatter.formatShortFileSize(requireContext(), resume.size))
        b.btnResumeUpload.setText(if (resume == null) R.string.upload_resume else R.string.replace_resume)
        b.btnResumeOpen.isVisible = resume != null
        b.btnResumeRemove.isVisible = resume != null
    }

    private fun setResumeBusy(busy: Boolean) {
        val b = _binding ?: return
        b.btnResumeUpload.isEnabled = !busy
        b.btnResumeOpen.isEnabled = !busy
        b.btnResumeRemove.isEnabled = !busy
    }

    private fun uploadResume(uri: Uri) {
        setResumeBusy(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt { ResumeFiles.upload(context, uri) }
            setResumeBusy(false)
            val b = _binding ?: return@launch
            result
                .onSuccess {
                    Snackbar.make(b.root, R.string.resume_uploaded, Snackbar.LENGTH_SHORT).show()
                    loadProfile()
                }
                .onFailure { Snackbar.make(b.root, ResumeFiles.errorMessage(context, it), Snackbar.LENGTH_LONG).show() }
        }
    }

    private fun openResume() {
        val me = me ?: return
        val resume = me.hunter?.resume ?: return
        setResumeBusy(true)
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt { ResumeFiles.open(context, me.user.id, resume.fileName) }
            setResumeBusy(false)
            result.onFailure { error ->
                _binding?.let { Snackbar.make(it.root, ResumeFiles.errorMessage(context, error), Snackbar.LENGTH_LONG).show() }
            }
        }
    }

    private fun confirmRemoveResume() {
        MaterialAlertDialogBuilder(requireContext())
            .setMessage(R.string.remove_resume_question)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.remove) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val context = requireContext()
                    val result = attempt { context.api.deleteResume() }
                    val b = _binding ?: return@launch
                    result
                        .onSuccess { loadProfile() }
                        .onFailure { Snackbar.make(b.root, Account.errorMessage(context, it), Snackbar.LENGTH_LONG).show() }
                }
            }
            .show()
    }

    private fun showEditDialog(profile: HunterProfile) {
        val form = HunterProfileEditBinding.inflate(layoutInflater)
        form.txtEditName.setText(profile.name)
        if (profile.gender == "Female") form.btnFemale.isChecked = true else form.btnMale.isChecked = true
        form.txtEditAddress.setText(profile.address)
        form.txtEditField.setText(profile.field, false)
        form.txtEditField.setSimpleItems(requireContext().readRawLines(R.raw.job_categories).toTypedArray())
        form.txtEditEducation.setText(profile.education)
        form.txtEditSkills.setText(profile.skills)
        form.txtEditEmail.setText(profile.email)
        form.txtEditPhone.setText(profile.phone)
        form.txtEditWorkHisotry.setText(profile.workHistory)
        form.txtEditSelfIntro.setText(profile.selfIntro)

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
                val update = mapOf(
                    "name" to name,
                    "gender" to if (form.btnFemale.isChecked) "Female" else "Male",
                    "address" to form.txtEditAddress.value().take(Validation.MAX_TEXT_LENGTH),
                    "field" to form.txtEditField.value(),
                    "education" to form.txtEditEducation.value().take(Validation.MAX_TEXT_LENGTH),
                    "skills" to form.txtEditSkills.value().take(Validation.MAX_TEXT_LENGTH),
                    "email" to email,
                    "phone" to phone,
                    "work_history" to form.txtEditWorkHisotry.value().take(Validation.MAX_TEXT_LENGTH),
                    "self_intro" to form.txtEditSelfIntro.value().take(Validation.MAX_TEXT_LENGTH)
                )
                dialog.dismiss()
                save(update)
            }
        }
        dialog.show()
    }

    private fun save(update: Map<String, String>) {
        viewLifecycleOwner.lifecycleScope.launch {
            val context = requireContext()
            val result = attempt { context.api.updateProfile(update) }
            val b = _binding ?: return@launch
            result
                .onSuccess {
                    show(it)
                    Snackbar.make(b.root, R.string.profile_updated, Snackbar.LENGTH_SHORT).show()
                }
                .onFailure { Snackbar.make(b.root, Account.errorMessage(context, it), Snackbar.LENGTH_LONG).show() }
        }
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
