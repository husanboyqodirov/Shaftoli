package softromeda.shaftoli.push

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import softromeda.shaftoli.ApplicantView
import softromeda.shaftoli.ApplicationStatusActivity
import softromeda.shaftoli.ChatActivity
import softromeda.shaftoli.JobViewActivity
import softromeda.shaftoli.R
import softromeda.shaftoli.WelcomeActivity
import softromeda.shaftoli.app
import softromeda.shaftoli.attempt
import kotlin.coroutines.resume

/**
 * Push notifications. The backend sends data messages through Firebase Cloud Messaging with a
 * "type" and the ids the app needs; this object turns them into notifications and decides which
 * screen a tap opens.
 */
object Push {
    const val NEW_APPLICATION = "new_application"
    const val STATUS_CHANGED = "status_changed"
    const val NEW_MESSAGE = "new_message"
    const val JOB_ALERT = "job_alert"

    private const val EXTRA_TYPE = "push_type"
    private const val EXTRA_APPLICATION_ID = "push_application_id"
    private const val EXTRA_JOB_ID = "push_job_id"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(
                    context.getString(R.string.channel_applications_id),
                    context.getString(R.string.channel_applications),
                    NotificationManager.IMPORTANCE_DEFAULT
                ),
                NotificationChannel(
                    context.getString(R.string.channel_messages_id),
                    context.getString(R.string.channel_messages),
                    NotificationManager.IMPORTANCE_HIGH
                ),
                NotificationChannel(
                    context.getString(R.string.channel_job_alerts_id),
                    context.getString(R.string.channel_job_alerts),
                    NotificationManager.IMPORTANCE_DEFAULT
                )
            )
        )
    }

    /** This phone's push token, or null when Firebase isn't set up or can't be reached. */
    suspend fun currentToken(): String? = suspendCancellableCoroutine { continuation ->
        try {
            FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                continuation.resume(if (task.isSuccessful) task.result else null)
            }
        } catch (e: IllegalStateException) {
            // No google-services.json in this build.
            continuation.resume(null)
        }
    }

    /** Tells the backend where to send this account's notifications. Safe to call often. */
    fun registerWithBackend(context: Context) {
        val app = context.app
        if (!app.session.isSignedIn) return
        app.appScope.launch {
            val token = currentToken() ?: return@launch
            if (app.session.isSignedIn) attempt { app.api.registerDevice(token) }
        }
    }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Shows the notification for one push. */
    fun show(context: Context, data: Map<String, String>) {
        val type = data["type"] ?: return
        val title = data["title"].orEmpty()
        val body = data["body"].orEmpty()
        val applicationId = data["application_id"]?.toLongOrNull() ?: 0L
        val jobId = data["job_id"]?.toLongOrNull() ?: 0L

        // Don't ring for a message in the conversation that is open on screen right now.
        if (type == NEW_MESSAGE && applicationId != 0L && ChatActivity.visibleApplicationId == applicationId) return
        if (!canNotify(context)) return

        val channel = context.getString(
            when (type) {
                NEW_MESSAGE -> R.string.channel_messages_id
                JOB_ALERT -> R.string.channel_job_alerts_id
                else -> R.string.channel_applications_id
            }
        )
        // Messages and status changes of one application replace each other instead of piling up.
        val notificationId = when (type) {
            JOB_ALERT -> ("job$jobId").hashCode()
            else -> ("$type$applicationId").hashCode()
        }
        val open = Intent(context, WelcomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_TYPE, type)
            .putExtra(EXTRA_APPLICATION_ID, applicationId)
            .putExtra(EXTRA_JOB_ID, jobId)
        val pending = PendingIntent.getActivity(
            context, notificationId, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pending)
            .setCategory(if (type == NEW_MESSAGE) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_STATUS)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        } catch (e: SecurityException) {
            // Permission was taken away between the check and now.
        }
    }

    /** Copies the notification's target from [from] to [to], so the home screen can open it. */
    fun forwardTarget(from: Intent?, to: Intent): Intent {
        if (from?.hasExtra(EXTRA_TYPE) == true) {
            to.putExtra(EXTRA_TYPE, from.getStringExtra(EXTRA_TYPE))
                .putExtra(EXTRA_APPLICATION_ID, from.getLongExtra(EXTRA_APPLICATION_ID, 0))
                .putExtra(EXTRA_JOB_ID, from.getLongExtra(EXTRA_JOB_ID, 0))
        }
        return to
    }

    /** Opens the screen a tapped notification points to, on top of the home screen. */
    fun openTarget(activity: Activity, intent: Intent?) {
        val type = intent?.getStringExtra(EXTRA_TYPE) ?: return
        val applicationId = intent.getLongExtra(EXTRA_APPLICATION_ID, 0)
        val jobId = intent.getLongExtra(EXTRA_JOB_ID, 0)
        // Open it once, not again after the screen is rotated.
        intent.removeExtra(EXTRA_TYPE)
        val target = when {
            type == NEW_MESSAGE && applicationId != 0L -> ChatActivity.intent(activity, applicationId)
            type == STATUS_CHANGED && applicationId != 0L -> ApplicationStatusActivity.intent(activity, applicationId)
            type == NEW_APPLICATION && applicationId != 0L -> ApplicantView.intent(activity, applicationId)
            type == JOB_ALERT && jobId != 0L ->
                Intent(activity, JobViewActivity::class.java).putExtra(JobViewActivity.EXTRA_JOB_ID, jobId)
            else -> null
        }
        target?.let { activity.startActivity(it) }
    }
}
