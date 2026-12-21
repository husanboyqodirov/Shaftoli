package softromeda.shaftoli.api

import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Checks the requests the app sends and how it reads the answers, against a fake server. */
class ApiClientTest {
    private val server = MockWebServer()
    private var token: String? = "secret-token"
    private var expired = false
    private lateinit var api: ApiClient

    @Before
    fun setUp() {
        server.start()
        api = ApiClient(server.url("/api/v1").toString(), OkHttpClient(), { token }, { expired = true })
    }

    @After
    fun tearDown() = server.close()

    private fun answer(code: Int, body: String = "") =
        server.enqueue(MockResponse.Builder().code(code).body(body).addHeader("Content-Type", "application/json").build())

    @Test
    fun loginReadsTokenAndTheProfileForTheRole() = runBlocking {
        token = null
        answer(200, """{"token":"t1","user":{"id":7,"email":"u@x.uz","role":"job_hunter","email_verified":true},
            "profile":{"user_id":7,"name":"Umida","gender":"Female","resume":{"file_name":"cv.pdf","size":10},"extra":1}}""")

        val result = api.login("u@x.uz", "secret123")

        assertEquals("t1", result.token)
        assertEquals(Roles.JOB_HUNTER, result.me.user.role)
        assertEquals("Umida", result.me.hunter?.name)
        assertEquals("cv.pdf", result.me.hunter?.resume?.fileName)
        assertNull(result.me.recruiter)

        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/v1/auth/login", request.url.encodedPath)
        assertNull(request.headers["Authorization"])
        assertEquals("""{"email":"u@x.uz","password":"secret123"}""", request.body?.utf8())
    }

    @Test
    fun errorAnswersBecomeApiExceptions() = runBlocking {
        answer(422, """{"error":{"code":"validation_failed","message":"Some fields are not valid.","fields":{"email":"Bad"}}}""")
        try {
            api.register("x", "y", Roles.RECRUITER, "", "")
            fail("Expected an ApiException")
        } catch (e: ApiException) {
            assertEquals(422, e.status)
            assertEquals(ApiException.VALIDATION_FAILED, e.code)
            assertEquals(mapOf("email" to "Bad"), e.fields)
        }
        assertFalse(expired)
    }

    @Test
    fun anExpiredSessionIsReported() = runBlocking {
        answer(401, """{"error":{"code":"unauthorized","message":"Please sign in."}}""")
        try {
            api.me()
            fail("Expected an ApiException")
        } catch (e: ApiException) {
            assertEquals(401, e.status)
        }
        assertTrue(expired)
        assertEquals("Bearer secret-token", server.takeRequest().headers["Authorization"])
    }

    @Test
    fun searchSendsOnlyTheFiltersThatAreSet() = runBlocking {
        answer(200, """{"jobs":[{"id":3,"title":"Nurse","salary":900.5,"deadline":"2026-12-31","favorite":true}]}""")

        val jobs = api.jobs(JobFilters(query = " nurse ", state = "Samarkand", salaryMin = "500"))

        assertEquals(1, jobs.size)
        assertEquals(900.5, jobs[0].salary!!, 0.0)
        assertTrue(jobs[0].favorite)
        assertNull(jobs[0].applicantCount)
        val url = server.takeRequest().url
        assertEquals("nurse", url.queryParameter("q"))
        assertEquals("Samarkand", url.queryParameter("state"))
        assertEquals("500", url.queryParameter("salary_min"))
        assertNull(url.queryParameter("field"))
        assertNull(url.queryParameter("mine"))
    }

    @Test
    fun statusChangeAndChat() = runBlocking {
        answer(200, """{"application":{"id":5,"job_id":2,"status":"interview"}}""")
        assertEquals(Status.INTERVIEW, api.setStatus(5, Status.INTERVIEW).status)
        val patch = server.takeRequest()
        assertEquals("PATCH", patch.method)
        assertEquals("/api/v1/applications/5", patch.url.encodedPath)
        assertEquals("""{"status":"interview"}""", patch.body?.utf8())

        answer(200, """{"messages":[{"id":9,"application_id":5,"sender_id":1,"mine":true,"body":"Hi"}]}""")
        assertEquals(listOf("Hi"), api.messages(5, afterId = 8).map { it.body })
        assertEquals("8", server.takeRequest().url.queryParameter("after_id"))
    }

    @Test
    fun nextStatusOptions() {
        assertEquals(listOf(Status.REVIEWED, Status.INTERVIEW, Status.OFFER, Status.REJECTED), Status.nextOptions(Status.APPLIED))
        assertEquals(listOf(Status.OFFER, Status.REJECTED), Status.nextOptions(Status.INTERVIEW))
        assertEquals(emptyList<String>(), Status.nextOptions(Status.OFFER))
        assertEquals(emptyList<String>(), Status.nextOptions(Status.REJECTED))
    }
}
