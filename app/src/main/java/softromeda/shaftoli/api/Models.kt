package softromeda.shaftoli.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The JSON shapes of the Shaftoli REST API (backend/README.md lists every endpoint).
 * This package has no Android classes in it, so it can be tested on a plain JVM.
 */

object Roles {
    const val JOB_HUNTER = "job_hunter"
    const val RECRUITER = "recruiter"
}

@Serializable
data class User(
    val id: Long,
    val email: String,
    val role: String,
    @SerialName("email_verified") val emailVerified: Boolean = false
)

@Serializable
data class Resume(
    @SerialName("file_name") val fileName: String,
    val size: Long = 0,
    @SerialName("uploaded_at") val uploadedAt: String? = null
)

@Serializable
data class HunterProfile(
    @SerialName("user_id") val userId: Long = 0,
    val name: String = "",
    val gender: String = "",
    val address: String = "",
    val education: String = "",
    val email: String = "",
    val phone: String = "",
    val skills: String = "",
    val field: String = "",
    @SerialName("self_intro") val selfIntro: String = "",
    @SerialName("work_history") val workHistory: String = "",
    val resume: Resume? = null
)

@Serializable
data class RecruiterProfile(
    @SerialName("user_id") val userId: Long = 0,
    val name: String = "",
    val address: String = "",
    val email: String = "",
    val phone: String = "",
    val field: String = "",
    @SerialName("self_intro") val selfIntro: String = "",
    val website: String = "",
    val employees: String = ""
)

/** The signed-in user. Exactly one of the two profiles is set, matching [User.role]. */
data class Me(
    val user: User,
    val hunter: HunterProfile? = null,
    val recruiter: RecruiterProfile? = null
)

data class LoginResult(val token: String, val me: Me)

@Serializable
data class RegisterResult(
    val user: User,
    @SerialName("verification_required") val verificationRequired: Boolean = true
)

@Serializable
data class Job(
    val id: Long,
    @SerialName("recruiter_id") val recruiterId: Long = 0,
    val title: String = "",
    val company: String = "",
    val address: String = "",
    val state: String = "",
    val country: String = "",
    val salary: Double? = null,
    val education: String = "",
    @SerialName("time_from") val timeFrom: String = "",
    @SerialName("time_until") val timeUntil: String = "",
    val phone: String = "",
    val email: String = "",
    val description: String = "",
    val skills: String = "",
    val field: String = "",
    val category: String = "",
    /** A day such as 2026-12-31, or null. */
    val deadline: String? = null,
    /** ISO 8601 in UTC, such as 2026-12-21T09:30:00Z. */
    @SerialName("created_at") val createdAt: String? = null,
    /** Only for job seekers. */
    val favorite: Boolean = false,
    val applied: Boolean = false,
    /** Only for the recruiter who posted it. */
    @SerialName("applicant_count") val applicantCount: Int? = null
)

/** What a recruiter sends to post a vacancy. */
@Serializable
data class NewJob(
    val title: String,
    val company: String,
    val address: String = "",
    val state: String = "",
    val country: String = "",
    val salary: String = "",
    val education: String = "",
    @SerialName("time_from") val timeFrom: String = "",
    @SerialName("time_until") val timeUntil: String = "",
    val phone: String = "",
    val email: String = "",
    val description: String = "",
    val skills: String = "",
    val field: String = "",
    val category: String = "",
    val deadline: String = ""
)

/** Filters for the vacancy list. Empty values are left out of the request. */
data class JobFilters(
    val query: String = "",
    val field: String = "",
    val education: String = "",
    val country: String = "",
    val state: String = "",
    val salaryMin: String = "",
    val salaryMax: String = "",
    val mine: Boolean = false
)

@Serializable
data class ApplicationForm(
    @SerialName("applicant_name") val applicantName: String,
    val gender: String = "",
    val education: String = "",
    val skills: String = "",
    val email: String,
    val phone: String = "",
    val experience: String = ""
)

/** The steps an application goes through. */
object Status {
    const val APPLIED = "applied"
    const val REVIEWED = "reviewed"
    const val INTERVIEW = "interview"
    const val OFFER = "offer"
    const val REJECTED = "rejected"

    val STEPS = listOf(APPLIED, REVIEWED, INTERVIEW, OFFER)

    fun isFinal(status: String) = status == OFFER || status == REJECTED

    /** The statuses a recruiter can move an application to from [current]. */
    fun nextOptions(current: String): List<String> {
        if (isFinal(current)) return emptyList()
        val index = STEPS.indexOf(current)
        if (index < 0) return emptyList()
        return STEPS.drop(index + 1) + REJECTED
    }
}

@Serializable
data class Application(
    val id: Long,
    @SerialName("job_id") val jobId: Long,
    @SerialName("job_title") val jobTitle: String = "",
    val company: String = "",
    @SerialName("applicant_id") val applicantId: Long = 0,
    @SerialName("recruiter_id") val recruiterId: Long = 0,
    @SerialName("applicant_name") val applicantName: String = "",
    val gender: String = "",
    val education: String = "",
    val skills: String = "",
    val email: String = "",
    val phone: String = "",
    val experience: String = "",
    val status: String = Status.APPLIED,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("unread_count") val unreadCount: Int = 0
)

@Serializable
data class StatusEvent(
    val status: String,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class ApplicationDetail(
    val application: Application,
    val history: List<StatusEvent> = emptyList(),
    @SerialName("applicant_profile") val applicantProfile: HunterProfile? = null,
    @SerialName("recruiter_profile") val recruiterProfile: RecruiterProfile? = null
)

@Serializable
data class Message(
    val id: Long,
    @SerialName("application_id") val applicationId: Long,
    @SerialName("sender_id") val senderId: Long,
    val mine: Boolean = false,
    val body: String,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class SavedSearch(
    val id: Long,
    val name: String = "",
    val query: String = "",
    val field: String = "",
    val education: String = "",
    val country: String = "",
    val state: String = "",
    @SerialName("salary_min") val salaryMin: Double? = null,
    @SerialName("salary_max") val salaryMax: Double? = null,
    val notify: Boolean = true,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class NewSavedSearch(
    val name: String = "",
    val query: String = "",
    val field: String = "",
    val education: String = "",
    val country: String = "",
    val state: String = "",
    @SerialName("salary_min") val salaryMin: String = "",
    @SerialName("salary_max") val salaryMax: String = "",
    val notify: Boolean = true
)

/** An error answer from the API: the HTTP status, a stable code and a message for people. */
class ApiException(
    val status: Int,
    val code: String,
    message: String,
    val fields: Map<String, String> = emptyMap()
) : Exception(message) {
    companion object {
        const val EMAIL_NOT_VERIFIED = "email_not_verified"
        const val INVALID_CREDENTIALS = "invalid_credentials"
        const val EMAIL_IN_USE = "email_in_use"
        const val TOO_MANY_ATTEMPTS = "too_many_attempts"
        const val ALREADY_APPLIED = "already_applied"
        const val DEADLINE_PASSED = "deadline_passed"
        const val VALIDATION_FAILED = "validation_failed"
        const val NOT_A_PDF = "not_a_pdf"
        const val FILE_TOO_LARGE = "file_too_large"
        const val UNAUTHORIZED = "unauthorized"
        const val NOT_FOUND = "not_found"
    }
}
