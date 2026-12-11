package app.kaaj.android.data.net

import app.kaaj.android.data.AdminRepository
import app.kaaj.android.data.AuthRepository
import app.kaaj.android.data.CertificateRepository
import app.kaaj.android.data.ChatRepository
import app.kaaj.android.data.PickedFile
import app.kaaj.android.data.SeekerRepository
import app.kaaj.android.data.model.CertificateStatus
import app.kaaj.android.data.model.Decision
import app.kaaj.android.data.EmployerRepository
import app.kaaj.android.data.JobRepository
import app.kaaj.android.data.NotificationRepository
import app.kaaj.android.data.model.JobStatus
import app.kaaj.android.data.model.Role
import app.kaaj.android.data.model.RegisterRequest
import app.kaaj.android.data.model.GoogleTokenRequest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The HTTP layer against a fake backend (MockWebServer): CSRF, cookies, errors and session expiry. */
class NetworkTest {

    private val server = MockWebServer()
    private val cookies = KaajCookieJar(MemoryCookieStorage())
    private var expired = 0
    private lateinit var api: KaajApi

    private val meJson = """{"id":"u-1","email":"karim@demo.kaaj","role":"EMPLOYER","locale":"bn"}"""

    @Before
    fun setUp() {
        server.start()
        val address = server.url("/").toString().trimEnd('/')
        api = Network.api(
            Network.client(cookies, serverUrl = { address }, language = { "bn" }, onSessionExpired = { expired++ }, debug = false),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun answer(block: (RecordedRequest) -> MockResponse) {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) = block(request)
        }
    }

    @Test
    fun `admin can find a profileless account and send its deletion reason`() = runTest {
        val admin = AdminRepository(api)
        server.enqueue(json("""{"items":[{"id":"u1","email":"test@example.org","role":"SEEKER"}]}"""))
        val account = admin.accounts("test@", "page2", 20).items.single()
        val search = server.takeRequest()
        assertEquals("/api/v1/admin/accounts", search.requestUrl?.encodedPath)
        assertEquals("test@", search.requestUrl?.queryParameter("q"))
        assertEquals("page2", search.requestUrl?.queryParameter("cursor"))
        assertNull(account.name)
        server.enqueue(MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=token; Path=/"))
        server.enqueue(MockResponse().setResponseCode(204))
        admin.deleteAccount(account.id, "ডুপ্লিকেট অ্যাকাউন্ট")
        assertEquals("/api/v1/auth/csrf", server.takeRequest().path)
        val post = server.takeRequest()
        assertEquals("/api/v1/admin/accounts/u1/delete", post.path)
        assertEquals("POST", post.method)
        assertEquals("token", post.getHeader("X-XSRF-TOKEN"))
        assertEquals("ডুপ্লিকেট অ্যাকাউন্ট", Json.parseToJsonElement(post.body.readUtf8()).jsonObject["reason"]?.jsonPrimitive?.content)
    }

    @Test
    fun `chat posts the retry key and reads the same message in history`() = runTest {
        val message = """{"id":"m1","senderId":"s1","text":"কখন?","sentAt":"2026-12-09T15:00:00Z"}"""
        server.enqueue(MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=token; Path=/"))
        server.enqueue(json(message))
        server.enqueue(json("""{"items":[$message]}"""))
        val chat = ChatRepository(api)
        val sent = chat.send("a1", "retry-1", "কখন?")
        assertEquals("/api/v1/auth/csrf", server.takeRequest().path)
        val post = server.takeRequest()
        assertEquals("/api/v1/applications/a1/messages", post.path)
        assertEquals("POST", post.method)
        assertEquals("retry-1", post.getHeader("Idempotency-Key"))
        assertEquals("token", post.getHeader("X-XSRF-TOKEN"))
        assertEquals("কখন?", Json.parseToJsonElement(post.body.readUtf8()).jsonObject["text"]?.jsonPrimitive?.content)
        assertEquals(sent, chat.messages("a1", "older+page=", 30).items.single())
        assertEquals("older+page=", server.takeRequest().requestUrl?.queryParameter("cursor"))
    }

    @Test
    fun `profile bell reads unread state and acknowledges the displayed event ids`() = runTest {
        val repo = NotificationRepository(api)
        val event = """{"id":"notice1","applicationId":"application1","status":"APPLIED","at":"2026-12-11T10:00:00Z",
            "titleEn":"Driver","applicantName":"Test Seeker"}"""
        server.enqueue(json("true"))
        server.enqueue(json("""{"items":[$event]}"""))
        server.enqueue(MockResponse().setResponseCode(204))
        server.enqueue(MockResponse().setResponseCode(204))
        assertTrue(repo.hasUnread())
        assertEquals("/api/v1/notifications/unread", server.takeRequest().path)
        val entry = repo.page(null, 20).items.single()
        assertEquals("/api/v1/notifications", server.takeRequest().requestUrl?.encodedPath)
        assertEquals("Test Seeker", entry.applicantName)
        assertEquals("application1", entry.applicationId)
        repo.seen(listOf(entry.id))
        assertEquals("/api/v1/auth/csrf", server.takeRequest().path)
        val ack = server.takeRequest()
        assertEquals("/api/v1/notifications/seen", ack.path)
        assertEquals("POST", ack.method)
        assertEquals("""{"ids":["notice1"]}""", ack.body.readUtf8())
    }

    @Test
    fun `application updates keep the decision and application link through pagination`() = runTest {
        val event = """{"id":"e1","applicationId":"a1","status":"INTERVIEW","at":"2026-12-09T10:15:00Z",
            "titleBn":"চালক","titleEn":"Driver","employerName":"Test Transport"}"""
        server.enqueue(json("""{"items":[$event],"nextCursor":"page+2="}"""))
        server.enqueue(json("""{"items":[]}"""))
        val seeker = SeekerRepository(api)
        val page = seeker.applicationUpdates(null, 20)
        val request = server.takeRequest().requestUrl!!
        assertEquals("/api/v1/me/application-updates", request.encodedPath)
        assertEquals("20", request.queryParameter("size"))
        assertNull(request.queryParameter("cursor"))
        val update = page.items.single()
        assertEquals("a1", update.applicationId)
        assertEquals("INTERVIEW", update.status.name)
        assertEquals("চালক", update.titleBn)
        assertEquals("Driver", update.titleEn)
        assertTrue(seeker.applicationUpdates(page.nextCursor, 20).items.isEmpty())
        assertEquals("page+2=", server.takeRequest().requestUrl?.queryParameter("cursor"))
    }

    @Test
    fun `jobs for you reads a matched occupation and follows the server cursor`() = runTest {
        val occupation = """{"id":"o1","nameBn":"চালক","nameEn":"Driver"}"""
        val hit = """{"job":{"id":"j1","occupation":$occupation},"saved":true}"""
        server.enqueue(json("""{"items":[$hit],"nextCursor":"a+b=","needsOccupations":false}"""))
        server.enqueue(json("""{"items":[],"needsOccupations":false}"""))
        val seeker = SeekerRepository(api)
        val first = seeker.jobsForYou()
        assertEquals("/api/v1/me/jobs-for-you", server.takeRequest().path)
        assertEquals("Driver", first.items.single().job.occupation?.nameEn)
        assertEquals("চালক", first.items.single().job.occupation?.nameBn)
        assertTrue(first.items.single().saved)
        val last = seeker.jobsForYou(first.nextCursor)
        assertEquals("a+b=", server.takeRequest().requestUrl?.queryParameter("cursor"))
        assertNull(last.nextCursor)
        assertFalse(last.needsOccupations)
    }

    @Test
    fun `jobs for you distinguishes a missing preference from no vacancies`() = runTest {
        server.enqueue(json("""{"items":[],"needsOccupations":true}"""))
        server.enqueue(json("""{"items":[],"needsOccupations":false}"""))
        val seeker = SeekerRepository(api)
        assertTrue(seeker.jobsForYou().needsOccupations)
        assertFalse(seeker.jobsForYou().needsOccupations)
    }

    @Test
    fun `Google challenge and exchange share cookies and start a Kaaj session`() = runTest {
        answer { req ->
            when (req.path) {
                "/api/v1/auth/csrf" -> MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=t1; Path=/")
                "/api/v1/auth/google/challenge" -> json("""{"clientId":"web-id","nonce":"test-nonce"}""")
                    .addHeader("Set-Cookie", "JSESSIONID=challenge; Path=/; HttpOnly")
                "/api/v1/auth/google/token" -> json(meJson).addHeader("Set-Cookie", "JSESSIONID=signed-in; Path=/; HttpOnly")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val auth = AuthRepository(api, cookies)
        assertEquals("test-nonce", auth.googleChallenge().nonce)
        assertEquals(Role.EMPLOYER, auth.googleSignIn(GoogleTokenRequest("sample", Role.EMPLOYER)).role)
        server.takeRequest()
        server.takeRequest()
        val exchange = server.takeRequest()
        assertTrue(exchange.getHeader("Cookie").orEmpty().contains("JSESSIONID=challenge"))
        assertEquals("t1", exchange.getHeader("X-XSRF-TOKEN"))
        assertEquals("sample", Json.parseToJsonElement(exchange.body.readUtf8()).jsonObject["idToken"]?.jsonPrimitive?.content)
        assertTrue(cookies.loadForRequest(server.url("/")).any { it.name == "JSESSIONID" && it.value == "signed-in" })
    }

    @Test
    fun `certificate upload carries its skill and retry key and review reads the final decision`() = runTest {
        val pending = """{"id":"c1","seekerName":"Test Driver","skill":{"id":"s1","nameBn":"গাড়ি চালনা","nameEn":"Driving"},"status":"PENDING","submittedAt":"2026-12-09T10:00:00Z"}"""
        answer { request ->
            when (request.path) {
                "/api/v1/auth/csrf" -> MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=t1; Path=/")
                "/api/v1/me/certificates" -> json(pending, 201)
                "/api/v1/admin/certificates/c1/review" -> json(pending.replace("PENDING", "APPROVED"))
                else -> MockResponse().setResponseCode(404)
            }
        }
        val certs = CertificateRepository(api)
        val submitted = certs.submit("s1", PickedFile("licence.jpg", "image/jpeg", byteArrayOf(1, 2)), "retry-key")
        assertEquals(CertificateStatus.PENDING, submitted.status)
        server.takeRequest()
        val upload = server.takeRequest()
        assertEquals("retry-key", upload.getHeader("Idempotency-Key"))
        val form = upload.body.readUtf8()
        assertTrue(form.contains("name=\"skillId\"") && form.contains("s1"))
        assertTrue(form.contains("name=\"file\"; filename=\"licence.jpg\""))
        assertEquals(CertificateStatus.APPROVED, certs.decide("c1", Decision.APPROVE, null).status)
    }

    private fun json(body: String, code: Int = 200) =
        MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    @Test
    fun `requesting a registration code accepts an empty response and verification signs in`() = runTest {
        answer { request ->
            when (request.path) {
                "/api/v1/auth/csrf" -> MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=t1; Path=/")
                "/api/v1/auth/register" -> MockResponse().setResponseCode(202)
                "/api/v1/auth/verify-email" -> json(meJson).addHeader("Set-Cookie", "JSESSIONID=s1; Path=/; HttpOnly")
                else -> MockResponse().setResponseCode(404)
            }
        }
        val auth = AuthRepository(api, cookies)
        val registration = RegisterRequest("karim@demo.kaaj", "Secret@123", Role.EMPLOYER)
        auth.requestCode(registration)
        assertFalse(cookies.loadForRequest(server.url("/")).any { it.name == "JSESSIONID" })
        assertEquals(Role.EMPLOYER, auth.verify(registration, "012345").role)
        server.takeRequest() // CSRF
        assertEquals("/api/v1/auth/register", server.takeRequest().path)
        val verify = server.takeRequest()
        assertEquals("/api/v1/auth/verify-email", verify.path)
        val body = Json.parseToJsonElement(verify.body.readUtf8()).jsonObject
        assertEquals("012345", body.getValue("code").jsonPrimitive.content)
        assertEquals(registration.email, body.getValue("registration").jsonObject.getValue("email").jsonPrimitive.content)
        assertTrue(cookies.loadForRequest(server.url("/")).any { it.name == "JSESSIONID" })
    }

    @Test
    fun `a change fetches the CSRF token first and sends it back in a header`() = runTest {
        answer { request ->
            when (request.path) {
                "/api/v1/auth/csrf" -> MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=t1; Path=/")
                "/api/v1/auth/login" ->
                    if (request.getHeader("X-XSRF-TOKEN") == "t1") {
                        json(meJson).addHeader("Set-Cookie", "JSESSIONID=s1; Path=/; HttpOnly")
                    } else {
                        MockResponse().setResponseCode(403)
                    }
                else -> MockResponse().setResponseCode(404)
            }
        }

        val me = AuthRepository(api, cookies).signIn("karim@demo.kaaj", "Kaaj@12345")

        assertEquals(Role.EMPLOYER, me.role)
        assertEquals("/api/v1/auth/csrf", server.takeRequest().path)
        val login = server.takeRequest()
        assertEquals("t1", login.getHeader("X-XSRF-TOKEN"))
        assertEquals("bn", login.getHeader("Accept-Language"))
        // The session cookie is kept and sent with the next request.
        assertTrue(cookies.loadForRequest(server.url("/api/v1/me")).any { it.name == "JSESSIONID" && it.value == "s1" })
    }

    @Test
    fun `an old token gets a 403, then one retry with a fresh token`() = runTest {
        cookies.saveFromResponse(server.url("/"), listOf(Cookie.parse(server.url("/"), "XSRF-TOKEN=old; Path=/")!!))
        answer { request ->
            when {
                request.path == "/api/v1/auth/csrf" -> MockResponse().setResponseCode(204).addHeader("Set-Cookie", "XSRF-TOKEN=new; Path=/")
                request.getHeader("X-XSRF-TOKEN") == "new" -> MockResponse().setResponseCode(204)
                else -> MockResponse().setResponseCode(403)
            }
        }

        AuthRepository(api, cookies).signOut()

        assertEquals("old", server.takeRequest().getHeader("X-XSRF-TOKEN"))
        assertEquals("/api/v1/auth/csrf", server.takeRequest().path)
        assertEquals("new", server.takeRequest().getHeader("X-XSRF-TOKEN"))
        assertEquals(3, server.requestCount)
    }

    @Test
    fun `a ProblemDetail answer becomes an ApiException with the field errors`() = runTest {
        answer {
            MockResponse().setResponseCode(400)
                .setHeader("Content-Type", "application/problem+json")
                .setBody("""{"status":400,"code":"error.validation","detail":"ফর্মটি ঠিক করুন","errors":{"titleBn":"শিরোনাম দিন"}}""")
        }
        try {
            JobRepository(api).get("job-1")
            fail("expected an ApiException")
        } catch (e: ApiException) {
            assertEquals(400, e.status)
            assertEquals("error.validation", e.code)
            assertEquals("ফর্মটি ঠিক করুন", e.message)
            assertEquals("শিরোনাম দিন", e.fieldErrors["titleBn"])
            assertFalse(e.isNetwork)
        }
    }

    @Test
    fun `no business profile yet is null, not an error`() = runTest {
        answer { MockResponse().setResponseCode(404).setHeader("Content-Type", "application/problem+json").setBody("""{"code":"employer.profile.missing"}""") }
        assertNull(EmployerRepository(api).profile())
    }

    @Test
    fun `job counts keep only the statuses this app knows`() = runTest {
        answer { json("""{"PUBLISHED":4,"DRAFT":1,"SOMETHING_NEW":9}""") }
        val counts = JobRepository(api).counts()
        assertEquals(4L, counts[JobStatus.PUBLISHED])
        assertEquals(2, counts.size)
    }

    @Test
    fun `a 401 ends the session, except when asking who is signed in`() = runTest {
        answer { json("""{"code":"auth.required"}""", code = 401) }

        assertNull(AuthRepository(api, cookies).currentUser())
        assertEquals(0, expired)

        try {
            JobRepository(api).get("job-1")
            fail("expected an ApiException")
        } catch (e: ApiException) {
            assertEquals(401, e.status)
        }
        assertEquals(1, expired)
    }

    @Test
    fun `a server that can't be reached is a network error`() = runTest {
        server.shutdown()
        try {
            JobRepository(api).get("job-1")
            fail("expected an ApiException")
        } catch (e: ApiException) {
            assertTrue(e.isNetwork)
        }
    }
}
