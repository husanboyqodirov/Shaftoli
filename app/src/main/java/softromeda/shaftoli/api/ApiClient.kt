package softromeda.shaftoli.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Talks to the Shaftoli REST API. Every call is a suspend function that returns the parsed
 * answer, throws [ApiException] for an error answer, or IOException when the network fails.
 *
 * @param baseUrl  for example https://api.example.com/api/v1/
 * @param token    the signed-in session's token, or null
 * @param onSessionExpired  called when the server no longer accepts the token
 */
class ApiClient(
    baseUrl: String,
    private val http: OkHttpClient,
    private val token: () -> String?,
    private val onSessionExpired: () -> Unit = {}
) {
    private val base: HttpUrl = baseUrl.trimEnd('/').plus('/').toHttpUrl()

    // ---- Accounts ----

    suspend fun register(email: String, password: String, role: String, name: String, gender: String): RegisterResult =
        post("auth/register", RegisterRequest(email, password, role, name, gender), RegisterResult.serializer())

    suspend fun login(email: String, password: String): LoginResult {
        val json = post("auth/login", LoginRequest(email, password), JsonObject.serializer())
        val token = json["token"]?.jsonPrimitive?.contentOrNull ?: throw IOException("No token in the answer")
        return LoginResult(token, parseMe(json))
    }

    /** Ends the session on the server and stops push notifications to [fcmToken]. */
    suspend fun logout(fcmToken: String?) {
        send(request("auth/logout").post(jsonBody(buildJsonObject { fcmToken?.let { put("fcm_token", it) } })))
    }

    suspend fun resendVerification(email: String) {
        post("auth/resend-verification", EmailRequest(email), JsonObject.serializer())
    }

    suspend fun requestPasswordReset(email: String) {
        post("auth/password-reset", EmailRequest(email), JsonObject.serializer())
    }

    suspend fun me(): Me = parseMe(get("me", JsonObject.serializer()))

    /** Saves the given profile fields; fields left out stay as they are. */
    suspend fun updateProfile(fields: Map<String, String>): Me {
        val body = buildJsonObject { fields.forEach { (key, value) -> put(key, value) } }
        return parseMe(decode(send(request("me/profile").put(jsonBody(body))), JsonObject.serializer()))
    }

    suspend fun registerDevice(fcmToken: String) {
        send(request("me/devices").post(jsonBody(buildJsonObject {
            put("token", fcmToken)
            put("platform", "android")
        })))
    }

    // ---- Vacancies ----

    suspend fun jobs(filters: JobFilters = JobFilters()): List<Job> {
        val url = url("jobs").newBuilder().apply {
            mapOf(
                "q" to filters.query, "field" to filters.field, "education" to filters.education,
                "country" to filters.country, "state" to filters.state,
                "salary_min" to filters.salaryMin, "salary_max" to filters.salaryMax,
                "mine" to if (filters.mine) "1" else ""
            ).forEach { (key, value) -> if (value.isNotBlank()) addQueryParameter(key, value.trim()) }
            addQueryParameter("limit", "200")
        }.build()
        return field(send(Request.Builder().url(url).get()), "jobs", ListSerializer(Job.serializer()))
    }

    suspend fun job(id: Long): Job = field(send(request("jobs/$id").get()), "job", Job.serializer())

    suspend fun postJob(job: NewJob): Job =
        field(send(request("jobs").post(jsonBody(json.encodeToJsonElement(NewJob.serializer(), job)))), "job", Job.serializer())

    suspend fun favorites(): List<Job> = field(send(request("me/favorites").get()), "jobs", ListSerializer(Job.serializer()))

    suspend fun addFavorite(jobId: Long) {
        send(request("me/favorites/$jobId").put(EMPTY))
    }

    suspend fun removeFavorite(jobId: Long) {
        send(request("me/favorites/$jobId").delete())
    }

    // ---- Applications and their status steps ----

    suspend fun apply(jobId: Long, form: ApplicationForm): Application = field(
        send(request("jobs/$jobId/applications").post(jsonBody(json.encodeToJsonElement(ApplicationForm.serializer(), form)))),
        "application", Application.serializer()
    )

    /** A job seeker's own applications, or those sent to a recruiter's vacancies. */
    suspend fun applications(): List<Application> =
        field(send(request("applications").get()), "applications", ListSerializer(Application.serializer()))

    suspend fun application(id: Long): ApplicationDetail = get("applications/$id", ApplicationDetail.serializer())

    suspend fun setStatus(applicationId: Long, status: String): Application = field(
        send(request("applications/$applicationId").patch(jsonBody(buildJsonObject { put("status", status) }))),
        "application", Application.serializer()
    )

    // ---- Chat ----

    /** The latest messages, or only those newer than [afterId]. Reading marks them as read. */
    suspend fun messages(applicationId: Long, afterId: Long = 0): List<Message> {
        val url = url("applications/$applicationId/messages").newBuilder()
            .apply { if (afterId > 0) addQueryParameter("after_id", afterId.toString()) }
            .build()
        return field(send(Request.Builder().url(url).get()), "messages", ListSerializer(Message.serializer()))
    }

    suspend fun sendMessage(applicationId: Long, body: String): Message = field(
        send(request("applications/$applicationId/messages").post(jsonBody(buildJsonObject { put("body", body) }))),
        "message", Message.serializer()
    )

    // ---- Resume ----

    /** Uploads a PDF. [pdf] is the file's content; [fileName] is shown to recruiters. */
    suspend fun uploadResume(fileName: String, pdf: RequestBody): Resume {
        val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("resume", fileName, pdf)
            .build()
        return field(send(request("me/resume").post(body)), "resume", Resume.serializer())
    }

    suspend fun deleteResume() {
        send(request("me/resume").delete())
    }

    /** Saves a user's resume PDF into [target]. */
    suspend fun downloadResume(userId: Long, target: File): Unit = withContext(Dispatchers.IO) {
        execute(request("users/$userId/resume").get()).use {
            target.outputStream().use { out -> it.body.byteStream().copyTo(out) }
        }
    }

    // ---- Saved searches and job alerts ----

    suspend fun savedSearches(): List<SavedSearch> =
        field(send(request("me/saved-searches").get()), "saved_searches", ListSerializer(SavedSearch.serializer()))

    suspend fun saveSearch(search: NewSavedSearch): SavedSearch = field(
        send(request("me/saved-searches").post(jsonBody(json.encodeToJsonElement(NewSavedSearch.serializer(), search)))),
        "saved_search", SavedSearch.serializer()
    )

    suspend fun setAlerts(searchId: Long, notify: Boolean): SavedSearch = field(
        send(request("me/saved-searches/$searchId").patch(jsonBody(buildJsonObject { put("notify", notify) }))),
        "saved_search", SavedSearch.serializer()
    )

    suspend fun deleteSavedSearch(searchId: Long) {
        send(request("me/saved-searches/$searchId").delete())
    }

    // ---- Plumbing ----

    private fun url(path: String): HttpUrl = base.newBuilder().addPathSegments(path).build()

    private fun request(path: String): Request.Builder = Request.Builder().url(url(path))

    private fun jsonBody(element: JsonElement): RequestBody =
        json.encodeToString(JsonElement.serializer(), element).toRequestBody(JSON)

    private suspend fun <T> get(path: String, serializer: KSerializer<T>): T = decode(send(request(path).get()), serializer)

    private suspend fun <B, T> post(path: String, body: B, bodySerializer: KSerializer<B>, serializer: KSerializer<T>): T =
        decode(send(request(path).post(jsonBody(json.encodeToJsonElement(bodySerializer, body)))), serializer)

    private suspend inline fun <reified B, T> post(path: String, body: B, serializer: KSerializer<T>): T =
        post(path, body, kotlinx.serialization.serializer<B>(), serializer)

    private fun <T> decode(text: String, serializer: KSerializer<T>): T = json.decodeFromString(serializer, text)

    private fun <T> field(text: String, name: String, serializer: KSerializer<T>): T {
        val element = json.parseToJsonElement(text).jsonObject[name] ?: throw IOException("No \"$name\" in the answer")
        return json.decodeFromJsonElement(serializer, element)
    }

    private fun parseMe(obj: JsonObject): Me {
        val user = json.decodeFromJsonElement(User.serializer(), obj["user"] ?: throw IOException("No user in the answer"))
        val profile = obj["profile"]
        return if (user.role == Roles.JOB_HUNTER) {
            Me(user, hunter = profile?.let { json.decodeFromJsonElement(HunterProfile.serializer(), it) } ?: HunterProfile())
        } else {
            Me(user, recruiter = profile?.let { json.decodeFromJsonElement(RecruiterProfile.serializer(), it) } ?: RecruiterProfile())
        }
    }

    /**
     * Sends the request and returns the body text of a successful answer. Bodies are read on an
     * IO thread, because Android doesn't allow network reads on the main thread.
     */
    private suspend fun send(builder: Request.Builder): String =
        withContext(Dispatchers.IO) { execute(builder).use { it.body.string() } }

    /** Sends the request; the caller must close the response. Error answers become [ApiException]. */
    private suspend fun execute(builder: Request.Builder): Response {
        token()?.let { builder.header("Authorization", "Bearer $it") }
        builder.header("Accept", "application/json")
        val response = http.newCall(builder.build()).await()
        if (response.isSuccessful) return response
        val text = withContext(Dispatchers.IO) { response.use { it.body.string() } }
        val error = runCatching { json.decodeFromString(ErrorBody.serializer(), text).error }.getOrNull()
        val exception = ApiException(
            status = response.code,
            code = error?.code ?: "http_${response.code}",
            message = error?.message ?: "HTTP ${response.code}",
            fields = error?.fields.orEmpty()
        )
        if (response.code == 401 && token() != null) onSessionExpired()
        throw exception
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onResponse(call: Call, response: Response) = continuation.resume(response) { _, _, _ -> response.close() }
            override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)
        })
    }

    @Serializable
    private data class RegisterRequest(val email: String, val password: String, val role: String, val name: String, val gender: String)

    @Serializable
    private data class LoginRequest(val email: String, val password: String)

    @Serializable
    private data class EmailRequest(val email: String)

    @Serializable
    private data class ErrorBody(val error: ErrorDetail)

    @Serializable
    private data class ErrorDetail(val code: String, val message: String, val fields: Map<String, String> = emptyMap())

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()
        private val EMPTY = ByteArray(0).toRequestBody(null)

        val json = Json {
            ignoreUnknownKeys = true
            explicitNulls = false
            encodeDefaults = true
            coerceInputValues = true
        }
    }
}
