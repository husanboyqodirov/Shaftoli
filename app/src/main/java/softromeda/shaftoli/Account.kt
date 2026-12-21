package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.launch
import softromeda.shaftoli.api.ApiException
import softromeda.shaftoli.push.Push
import java.io.IOException

/** Signing out, and routing a signed-in user to the right home screen. */
object Account {

    fun homeIntent(context: Context, role: UserRole): Intent {
        val target = when (role) {
            UserRole.JOB_HUNTER -> JobHunterActivity::class.java
            UserRole.RECRUITER -> RecruiterActivity::class.java
        }
        return Intent(context, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
    }

    /**
     * Signs out on the server (which also stops push notifications to this phone), forgets the
     * session and returns to the login screen. The screen changes right away; the server call
     * finishes in the background with the token it read before the session was cleared.
     */
    fun signOut(activity: Activity) {
        val app = activity.app
        val token = app.session.token
        app.session.clear()
        if (token != null) {
            app.appScope.launch {
                val pushToken = Push.currentToken()
                attempt { app.signedOutApi(token).logout(pushToken) }
            }
        }
        activity.startActivity(
            Intent(activity, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        activity.finish()
    }

    /** A short, user-friendly message for a failed API call. */
    fun errorMessage(context: Context, error: Throwable?): String = context.getString(
        when {
            error is IOException -> R.string.error_network
            error !is ApiException -> R.string.error_generic
            error.code == ApiException.INVALID_CREDENTIALS -> R.string.error_wrong_credentials
            error.code == ApiException.EMAIL_IN_USE -> R.string.error_email_in_use
            error.code == ApiException.TOO_MANY_ATTEMPTS -> R.string.error_too_many_attempts
            error.code == ApiException.NOT_FOUND -> R.string.error_not_found
            else -> R.string.error_generic
        }
    )
}
