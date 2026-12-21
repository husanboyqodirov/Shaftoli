package softromeda.shaftoli

import android.content.Context
import androidx.core.content.edit
import softromeda.shaftoli.api.Me

/**
 * The signed-in account, kept in the app's private preferences: the API token, the user's id and
 * role, and their job field (for the "my speciality" filter). Backups exclude these preferences.
 */
class Session(context: Context) {
    private val prefs = Prefs.of(context)

    val token: String? get() = prefs.getString(Prefs.AUTH_TOKEN, null)
    val userId: Long get() = prefs.getLong(Prefs.USER_ID, 0)
    val role: UserRole? get() = UserRole.fromPref(prefs.getString(Prefs.USER_TYPE, null))
    val myField: String get() = prefs.getString(Prefs.MY_FIELD, "").orEmpty()
    val isSignedIn: Boolean get() = token != null && role != null

    fun save(token: String, me: Me) = prefs.edit {
        putString(Prefs.AUTH_TOKEN, token)
        remember(me)
    }

    /** Refreshes the cached role and field from a fresh profile. */
    fun update(me: Me) = prefs.edit { remember(me) }

    private fun android.content.SharedPreferences.Editor.remember(me: Me) {
        putLong(Prefs.USER_ID, me.user.id)
        putString(Prefs.USER_TYPE, UserRole.fromApi(me.user.role)?.prefValue)
        putString(Prefs.MY_FIELD, me.hunter?.field.orEmpty())
    }

    fun clear() = Prefs.clearSession(prefs)
}
