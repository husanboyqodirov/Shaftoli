package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.firestore

/** Looks up which kind of account a signed-in user has, and routes them to the right home screen. */
object Account {

    /**
     * Finds the user's profile document, first among job hunters, then among recruiters.
     * Calls [onResult] with the role and profile, or with nulls when no profile exists.
     */
    fun resolveRole(
        uid: String,
        onResult: (UserRole?, DocumentSnapshot?) -> Unit,
        onError: (Exception) -> Unit
    ) {
        val db = Firebase.firestore
        db.collection(UserRole.JOB_HUNTER.collection).document(uid).get()
            .addOnSuccessListener { hunter ->
                if (hunter.exists()) {
                    onResult(UserRole.JOB_HUNTER, hunter)
                    return@addOnSuccessListener
                }
                db.collection(UserRole.RECRUITER.collection).document(uid).get()
                    .addOnSuccessListener { recruiter ->
                        if (recruiter.exists()) onResult(UserRole.RECRUITER, recruiter)
                        else onResult(null, null)
                    }
                    .addOnFailureListener(onError)
            }
            .addOnFailureListener(onError)
    }

    /**
     * Older versions of the app copied each user's password into their Firestore profile in
     * plain text. Firebase Authentication already keeps the password safely, so remove that copy
     * the next time the user signs in.
     */
    fun removeLegacyPassword(profile: DocumentSnapshot) {
        if (profile.contains("password")) {
            profile.reference.update("password", FieldValue.delete())
        }
    }

    /** Saves the role locally so the next app start can open the right screen straight away. */
    fun remember(context: Context, role: UserRole, profile: DocumentSnapshot?) {
        val editor = Prefs.of(context).edit().putString(Prefs.USER_TYPE, role.prefValue)
        if (role == UserRole.JOB_HUNTER) editor.putString(Prefs.MY_FIELD, profile?.str("field").orEmpty())
        editor.apply()
    }

    fun homeIntent(context: Context, role: UserRole): Intent {
        val target = when (role) {
            UserRole.JOB_HUNTER -> JobHunterActivity::class.java
            UserRole.RECRUITER -> RecruiterActivity::class.java
        }
        return Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    /** Signs out, forgets the cached role and returns to the login screen. */
    fun signOut(activity: Activity) {
        Firebase.auth.signOut()
        Prefs.clearSession(activity)
        activity.startActivity(
            Intent(activity, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        activity.finish()
    }

    /** A short, user-friendly message for a Firebase Authentication error. */
    fun errorMessage(context: Context, error: Exception?): String = context.getString(
        when (error) {
            is FirebaseAuthWeakPasswordException -> R.string.error_weak_password
            is FirebaseAuthUserCollisionException -> R.string.error_email_in_use
            is FirebaseAuthInvalidUserException,
            is FirebaseAuthInvalidCredentialsException -> R.string.error_wrong_credentials
            is FirebaseTooManyRequestsException -> R.string.error_too_many_attempts
            is FirebaseNetworkException -> R.string.error_network
            else -> R.string.error_generic
        }
    )
}
