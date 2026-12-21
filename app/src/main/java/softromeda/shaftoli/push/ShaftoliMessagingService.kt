package softromeda.shaftoli.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.launch
import softromeda.shaftoli.app
import softromeda.shaftoli.attempt

/** Receives pushes from Firebase Cloud Messaging, and keeps the backend's copy of the token current. */
class ShaftoliMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        val app = applicationContext.app
        if (!app.session.isSignedIn) return
        app.appScope.launch { attempt { app.api.registerDevice(token) } }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        // A push meant for an account that signed out on this phone is dropped.
        if (!applicationContext.app.session.isSignedIn) return
        Push.show(this, message.data)
    }
}
