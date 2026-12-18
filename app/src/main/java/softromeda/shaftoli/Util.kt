package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.annotation.RawRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import java.text.DateFormat

/** Keys and values kept in the app's private SharedPreferences. */
object Prefs {
    const val FILE = "shaftoli"
    const val USER_TYPE = "userType"
    const val MY_FIELD = "myField"
    const val APP_START = "APP_START"
    const val CHOSEN_CATS = "chosenCats"
    const val JOB_FIELD = "jobField"

    fun of(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Removes everything tied to the signed-in account but keeps the onboarding flag. */
    fun clearSession(context: Context) {
        of(context).edit()
            .remove(USER_TYPE)
            .remove(MY_FIELD)
            .remove(CHOSEN_CATS)
            .remove(JOB_FIELD)
            .apply()
    }
}

/** The two kinds of account, and the Firestore collection that holds each one's profile. */
enum class UserRole(val prefValue: String, val collection: String) {
    JOB_HUNTER("job_hunter", "job_hunters"),
    RECRUITER("recruiter", "recruiters");

    companion object {
        fun fromPref(value: String?): UserRole? = entries.firstOrNull { it.prefValue == value }
    }
}

/** Application status values stored in the "applications" collection. */
object ApplicationStatus {
    const val WAITING = "Waiting..."
    const val ACCEPTED = "Accepted!"
    const val REJECTED = "Rejected."
}

/** Reads a field as text without crashing when it is missing or has another type. */
fun DocumentSnapshot.str(key: String): String = get(key)?.toString().orEmpty()

/** Builds the list item for a vacancy document. */
fun DocumentSnapshot.toJobModel(context: Context, viewId: String = ""): Model {
    val place = listOf(str("address"), str("state"), str("country"))
        .filter { it.isNotBlank() }
        .joinToString(", ")
    val time = listOf(str("timeFrom"), str("timeUntil"))
        .filter { it.isNotBlank() }
        .joinToString(" ~ ")
    val deadline = str("deadline")
    return Model(
        jobsTitle = str("title"),
        jobsCompany = str("recruiter"),
        jobsLocation = place,
        jobsSalary = str("salary"),
        jobsTime = time,
        jobsEducation = str("education"),
        jobCategories = str("category"),
        jobCreated = if (deadline.isBlank()) "" else context.getString(R.string.deadline_value, deadline),
        viewID = viewId
    )
}

/** Formats a Firestore timestamp in the user's own locale, e.g. "Dec 18, 2026". */
fun Timestamp?.toDisplayDate(): String =
    this?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(it.toDate()) }.orEmpty()

/** Reads a raw text resource line by line, skipping blank lines. */
fun Context.readRawLines(@RawRes resId: Int): List<String> =
    runCatching {
        resources.openRawResource(resId).bufferedReader().useLines { lines ->
            lines.map { it.trim() }.filter { it.isNotEmpty() }.toList()
        }
    }.getOrDefault(emptyList())

fun View.hideKeyboard() {
    val inputManager = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
    inputManager.hideSoftInputFromWindow(windowToken, 0)
}

/**
 * Pads [view] so its content stays clear of the status bar, navigation bar,
 * display cutout and keyboard now that the app draws edge to edge.
 */
fun View.applySystemBarPadding(top: Boolean = true, bottom: Boolean = true) {
    val start = paddingLeft
    val topPad = paddingTop
    val end = paddingRight
    val bottomPad = paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or
                WindowInsetsCompat.Type.displayCutout() or
                WindowInsetsCompat.Type.ime()
        )
        v.updatePadding(
            left = start + bars.left,
            top = topPad + if (top) bars.top else 0,
            right = end + bars.right,
            bottom = bottomPad + if (bottom) bars.bottom else 0
        )
        insets
    }
    ViewCompat.requestApplyInsets(this)
}

/** Content root of an activity, for edge-to-edge padding. */
val Activity.contentRoot: View
    get() = (findViewById<ViewGroup>(android.R.id.content)).getChildAt(0)
