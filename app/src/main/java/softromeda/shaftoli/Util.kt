package softromeda.shaftoli

import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import androidx.annotation.ColorRes
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import kotlinx.coroutines.CancellationException
import softromeda.shaftoli.api.Job
import softromeda.shaftoli.api.Roles
import softromeda.shaftoli.api.Status
import java.text.DateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Date
import java.util.TimeZone

/** Keys and values kept in the app's private SharedPreferences. */
object Prefs {
    const val FILE = "shaftoli"
    const val AUTH_TOKEN = "authToken"
    const val USER_ID = "userId"
    const val USER_TYPE = "userType"
    const val MY_FIELD = "myField"
    const val APP_START = "APP_START"

    fun of(context: Context): SharedPreferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Removes everything tied to the signed-in account but keeps the onboarding flag. */
    fun clearSession(prefs: SharedPreferences) {
        prefs.edit()
            .remove(AUTH_TOKEN)
            .remove(USER_ID)
            .remove(USER_TYPE)
            .remove(MY_FIELD)
            // Left over from the Firebase version of the app.
            .remove("chosenCats")
            .remove("jobField")
            .apply()
    }
}

/** The two kinds of account. [apiValue] is the role name the backend uses. */
enum class UserRole(val prefValue: String, val apiValue: String) {
    JOB_HUNTER("job_hunter", Roles.JOB_HUNTER),
    RECRUITER("recruiter", Roles.RECRUITER);

    companion object {
        fun fromPref(value: String?): UserRole? = entries.firstOrNull { it.prefValue == value }
        fun fromApi(value: String?): UserRole? = entries.firstOrNull { it.apiValue == value }
    }
}

/** How each application status reads and looks. */
object StatusUi {
    @StringRes
    fun label(status: String): Int = when (status) {
        Status.REVIEWED -> R.string.status_reviewed
        Status.INTERVIEW -> R.string.status_interview
        Status.OFFER -> R.string.status_offer
        Status.REJECTED -> R.string.status_rejected
        else -> R.string.status_applied
    }

    @ColorRes
    fun color(status: String): Int = when (status) {
        Status.OFFER -> R.color.status_accepted
        Status.REJECTED -> R.color.status_rejected
        Status.INTERVIEW, Status.REVIEWED -> R.color.status_progress
        else -> R.color.status_waiting
    }
}

/**
 * Runs an API call and returns its result, or the error as a failed Result.
 * Cancellation (for example when the screen closes) is passed on, never swallowed.
 */
inline fun <T> attempt(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

/** Builds the list item for a vacancy. */
fun Job.toModel(context: Context, viewId: String = ""): Model {
    val place = listOf(address, state, country).filter { it.isNotBlank() }.joinToString(", ")
    val time = listOf(timeFrom, timeUntil).filter { it.isNotBlank() }.joinToString(" ~ ")
    val deadlineText = Dates.day(deadline)
    return Model(
        jobsTitle = title,
        jobsCompany = company,
        jobsLocation = place,
        jobsSalary = salary?.let { Validation.formatSalary(it) }.orEmpty(),
        jobsTime = time,
        jobsEducation = education,
        jobCategories = category,
        jobCreated = if (deadlineText.isBlank()) "" else context.getString(R.string.deadline_value, deadlineText),
        viewID = viewId
    )
}

/** Dates from the API, shown in the user's own locale. */
object Dates {
    /** "2026-12-21T09:30:00Z" as "Dec 21, 2026" in the phone's time zone. */
    fun date(iso: String?): String =
        parse(iso)?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }.orEmpty()

    /** The time of day, such as "09:30", or the date and time when it isn't today. */
    fun short(iso: String?): String {
        val millis = parse(iso) ?: return ""
        val day = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
        val format = if (day == LocalDate.now()) DateFormat.getTimeInstance(DateFormat.SHORT)
        else DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
        return format.format(Date(millis))
    }

    /** A calendar day such as "2026-12-31" as "Dec 31, 2026". The day is the same in every time zone. */
    fun day(value: String?): String {
        if (value.isNullOrBlank()) return ""
        val millis = runCatching { LocalDate.parse(value).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli() }
            .getOrNull() ?: return value
        val format = DateFormat.getDateInstance(DateFormat.MEDIUM)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date(millis))
    }

    fun parse(iso: String?): Long? =
        if (iso.isNullOrBlank()) null else runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
}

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
