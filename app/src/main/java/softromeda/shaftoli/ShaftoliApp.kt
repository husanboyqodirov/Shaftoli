package softromeda.shaftoli

import android.app.Application
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import softromeda.shaftoli.api.ApiClient
import softromeda.shaftoli.push.Push
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Holds the one API client and the signed-in session for the whole app. */
class ShaftoliApp : Application() {

    lateinit var session: Session
        private set
    lateinit var api: ApiClient
        private set

    /** For work that should finish even after the screen that started it closes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val leavingExpiredSession = AtomicBoolean(false)
    private lateinit var http: OkHttpClient

    override fun onCreate() {
        super.onCreate()
        session = Session(this)
        http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
        api = ApiClient(BuildConfig.API_BASE_URL, http, { session.token }, ::onSessionExpired)
        Push.createChannels(this)
    }

    /** A client that sends [token] after the session was cleared, to end that session on the server. */
    fun signedOutApi(token: String) = ApiClient(BuildConfig.API_BASE_URL, http, { token })

    /** The server no longer accepts the saved token: forget it and show the login screen once. */
    private fun onSessionExpired() {
        if (!session.isSignedIn || !leavingExpiredSession.compareAndSet(false, true)) return
        session.clear()
        startActivity(
            Intent(this, LoginActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        )
        leavingExpiredSession.set(false)
    }
}

val Context.app: ShaftoliApp get() = applicationContext as ShaftoliApp
val Context.api: ApiClient get() = app.api
val Context.session: Session get() = app.session
