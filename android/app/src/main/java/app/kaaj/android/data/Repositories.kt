package app.kaaj.android.data

import app.kaaj.android.data.model.ActionRequest
import app.kaaj.android.data.model.AccountDeletion
import app.kaaj.android.data.model.AdminAccount
import app.kaaj.android.data.model.AdminEmployer
import app.kaaj.android.data.model.Applicant
import app.kaaj.android.data.model.ApplicantDecision
import app.kaaj.android.data.model.ApplicationStatus
import app.kaaj.android.data.model.ApplyRequest
import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.model.Decision
import app.kaaj.android.data.model.DocumentType
import app.kaaj.android.data.model.EmployerProfile
import app.kaaj.android.data.model.EmployerProfileInput
import app.kaaj.android.data.model.Job
import app.kaaj.android.data.model.JobAction
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.model.JobsForYouPage
import app.kaaj.android.data.model.JobInput
import app.kaaj.android.data.model.JobStatus
import app.kaaj.android.data.model.JobType
import app.kaaj.android.data.model.GoogleChallenge
import app.kaaj.android.data.model.GoogleTokenRequest
import app.kaaj.android.data.model.LoginRequest
import app.kaaj.android.data.model.Me
import app.kaaj.android.data.model.ApplicationUpdate
import app.kaaj.android.data.model.SendChatMessage
import app.kaaj.android.data.model.MyApplication
import app.kaaj.android.data.model.RegisterRequest
import app.kaaj.android.data.model.VerifyEmailRequest
import app.kaaj.android.data.model.SearchSort
import app.kaaj.android.data.model.SeekerProfile
import app.kaaj.android.data.model.SeekerProfileInput
import app.kaaj.android.data.model.Shift
import app.kaaj.android.data.model.Term
import app.kaaj.android.data.model.VerificationDecision
import app.kaaj.android.data.model.VerificationStatus
import app.kaaj.android.data.net.ApiException
import app.kaaj.android.data.net.KaajApi
import app.kaaj.android.data.net.KaajCookieJar
import app.kaaj.android.data.net.apiCall
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

// One class per backend area. Every method is a suspend function that either returns the answer or
// throws an ApiException (see data/net/Network.kt), which the ViewModels show to the user.

/** Null instead of an error when the server answers 404 ("nothing yet", for example no profile). */
private suspend fun <T> orNullIfMissing(block: suspend () -> T): T? = try {
    apiCall(block)
} catch (e: ApiException) {
    if (e.status == 404) null else throw e
}

/** "PUBLISHED" → JobStatus.PUBLISHED; values this app version doesn't know are skipped. */
private inline fun <reified E : Enum<E>> Map<String, Long>.byEnum(): Map<E, Long> =
    mapNotNull { (key, count) -> enumValues<E>().firstOrNull { it.name == key }?.let { it to count } }.toMap()

/** Sign in, create an account, who am I, sign out. */
class AuthRepository(private val api: KaajApi, private val cookies: KaajCookieJar,
                     private val clearGoogleSession: suspend () -> Unit = {}) {
    suspend fun googleChallenge(): GoogleChallenge = apiCall { api.googleChallenge() }

    suspend fun googleSignIn(body: GoogleTokenRequest): Me = apiCall { api.googleSignIn(body) }


    /** The signed-in user, or null when there is no valid session. */
    suspend fun currentUser(): Me? = try {
        apiCall { api.me() }
    } catch (e: ApiException) {
        if (e.status == 401 || e.status == 403) null else throw e
    }

    suspend fun signIn(email: String, password: String): Me =
        apiCall { api.login(LoginRequest(email.trim(), password)) }

    suspend fun requestCode(registration: RegisterRequest) = apiCall { api.register(registration) }

    suspend fun verify(registration: RegisterRequest, code: String): Me =
        apiCall { api.verifyEmail(VerifyEmailRequest(registration, code)) }

    /** Settings → "Test connection": succeeds when the backend answers. */
    suspend fun ping() = apiCall { api.csrf() }

    /** Ends the session on the server (if it can be reached) and forgets the cookies on the phone. */
    suspend fun signOut() {
        try {
            apiCall { api.logout() }
        } catch (_: ApiException) {
            // Signing out on the phone must work even when the server can't be reached.
        } finally {
            cookies.clear()
            clearGoogleSession()
        }
    }
}

class CertificateRepository(private val api: KaajApi) {
    suspend fun mine() = apiCall { api.myCertificates() }
    suspend fun pending() = apiCall { api.certificateQueue() }

    suspend fun submit(skillId: String, file: PickedFile, key: String) = apiCall {
        val image = MultipartBody.Part.createFormData("file", file.name, file.bytes.toRequestBody(file.mimeType.toMediaTypeOrNull()))
        api.submitCertificate(key, skillId.toRequestBody("text/plain".toMediaTypeOrNull()), image)
    }

    suspend fun decide(id: String, decision: Decision, reason: String?) = apiCall {
        api.reviewCertificate(id, VerificationDecision(decision, reason))
    }
}

/** Occupations and skills, searched in Bangla, Banglish or English. */
class TaxonomyRepository(private val api: KaajApi) {
    suspend fun occupations(query: String): List<Term> = apiCall { api.occupations(query.trim()) }
    suspend fun skills(query: String): List<Term> = apiCall { api.skills(query.trim()) }
}

/** The employer's business profile and verification document. */
class EmployerRepository(private val api: KaajApi) {

    /** Null until the employer saves a profile for the first time. */
    suspend fun profile(): EmployerProfile? = orNullIfMissing { api.employerProfile() }

    suspend fun save(input: EmployerProfileInput): EmployerProfile = apiCall { api.saveEmployerProfile(input) }

    /** Sends a trade licence or NID (photo or PDF, ≤ 3 MB): the profile goes to "Under review". */
    suspend fun uploadDocument(file: PickedFile, type: DocumentType): EmployerProfile = apiCall {
        val body = file.bytes.toRequestBody(file.mimeType.toMediaTypeOrNull())
        api.uploadDocument(
            MultipartBody.Part.createFormData("file", file.name, body),
            type.name.toRequestBody("text/plain".toMediaTypeOrNull()),
        )
    }

    /** Sends a rejected profile for review again. */
    suspend fun resubmit(): EmployerProfile = apiCall { api.resubmit() }
}

/** The employer's job posts. */
class JobRepository(private val api: KaajApi) {

    suspend fun list(status: JobStatus?, query: String?, cursor: String?, size: Int = 20): CursorPage<Job> =
        apiCall { api.myJobs(status?.name, query?.trim()?.ifEmpty { null }, cursor, size) }

    /** How many posts are in each status (the dashboard and the filter chips). */
    suspend fun counts(): Map<JobStatus, Long> = apiCall { api.jobCounts() }.byEnum()

    suspend fun get(id: String): Job = apiCall { api.myJob(id) }

    /** [idempotencyKey] stays the same for one form, so pressing Publish twice creates one post. */
    suspend fun create(input: JobInput, submit: Boolean, idempotencyKey: String): Job =
        apiCall { api.createJob(input, submit, idempotencyKey) }

    suspend fun update(id: String, input: JobInput, submit: Boolean): Job = apiCall { api.updateJob(id, input, submit) }

    /** Submit, pause, resume, close or repost. Repost answers with the new draft. */
    suspend fun act(id: String, action: JobAction): Job = apiCall { api.actOnJob(id, ActionRequest(action)) }

    suspend fun deleteDraft(id: String) = apiCall { api.deleteJob(id) }
}

class ChatRepository(private val api: KaajApi) {
    suspend fun messages(application: String, cursor: String?, size: Int) =
        apiCall { api.messages(application, cursor, size) }

    suspend fun send(application: String, key: String, text: String) =
        apiCall { api.sendMessage(application, key, SendChatMessage(text)) }
}

/** The employer's applicants, ranked by match score. */
class ApplicantRepository(private val api: KaajApi) {

    suspend fun forJob(jobId: String): List<Applicant> = apiCall { api.applicants(jobId) }

    /** Opening an applicant marks a new application "Viewed". */
    suspend fun open(id: String): Applicant = apiCall { api.applicant(id) }

    suspend fun decide(
        id: String,
        status: ApplicationStatus,
        note: String,
        interviewAt: String?,
        interviewPlace: String?,
    ): Applicant = apiCall {
        api.decideApplicant(
            id,
            ApplicantDecision(
                status = status,
                note = note.trim().ifEmpty { null },
                interviewAt = interviewAt,
                interviewPlace = interviewPlace?.trim()?.ifEmpty { null },
            ),
        )
    }
}

/** A file downloaded from the backend (the admin's document preview). */
class DownloadedFile(val bytes: ByteArray, val mimeType: String)

class AdminRepository(private val api: KaajApi) {
    suspend fun accounts(query: String, cursor: String?, size: Int): CursorPage<AdminAccount> =
        apiCall { api.adminAccounts(query, cursor, size) }

    suspend fun deleteAccount(id: String, reason: String) = apiCall { api.deleteAccount(id, AccountDeletion(reason)) }

    suspend fun queue(status: VerificationStatus, cursor: String?, size: Int = 20): CursorPage<AdminEmployer> =
        apiCall { api.adminQueue(status.name, cursor, size) }

    suspend fun counts(): Map<VerificationStatus, Long> = apiCall { api.adminCounts() }.byEnum()

    suspend fun employer(id: String): AdminEmployer = apiCall { api.adminEmployer(id) }

    /** APPROVE, or REJECT with a reason the employer will see. */
    suspend fun decide(id: String, decision: Decision, reason: String): AdminEmployer =
        apiCall { api.decideEmployer(id, VerificationDecision(decision, reason.trim().ifEmpty { null })) }

    /** Downloads with the same client as every other call, so the session cookie goes along. */
    suspend fun download(url: String): DownloadedFile = apiCall {
        val body = api.download(url)
        val mimeType = body.contentType()?.toString() ?: "application/octet-stream"
        val bytes = withContext(Dispatchers.IO) { body.use { it.bytes() } }
        DownloadedFile(bytes, mimeType)
    }
}

/** What the job seeker searches for. Every filter is optional. */
data class JobQuery(
    val text: String = "",
    val occupationId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val radiusKm: Double? = null,
    val monthlyWageMin: Int? = null,
    val type: JobType? = null,
    val shift: Shift? = null,
    val sort: SearchSort = SearchSort.NEWEST,
)

/** The job seeker's side: search, saved jobs, profile and applications. */
class SeekerRepository(private val api: KaajApi) {

    suspend fun search(query: JobQuery, cursor: String?, size: Int = 20): CursorPage<JobHit> {
        val hasPoint = query.latitude != null && query.longitude != null
        // "Nearest first" needs a point; without one the server would refuse it.
        val sort = if (query.sort == SearchSort.NEAREST && !hasPoint) SearchSort.NEWEST else query.sort
        return apiCall {
            api.searchJobs(
                q = query.text.trim().ifEmpty { null },
                occupation = query.occupationId,
                lat = if (hasPoint) query.latitude else null,
                lng = if (hasPoint) query.longitude else null,
                radiusKm = if (hasPoint) query.radiusKm else null,
                wageMin = query.monthlyWageMin,
                type = query.type?.name,
                shift = query.shift?.name,
                sort = sort.name,
                cursor = cursor,
                size = size,
            )
        }
    }

    suspend fun job(id: String): Job = apiCall { api.publicJob(id) }

    suspend fun jobsForYou(cursor: String? = null): JobsForYouPage = apiCall { api.jobsForYou(cursor) }

    suspend fun savedJobs(): List<JobHit> = apiCall { api.savedJobs() }

    suspend fun setSaved(jobId: String, saved: Boolean) = apiCall {
        if (saved) api.saveJob(jobId) else api.unsaveJob(jobId)
    }

    /** Null until the job seeker saves a profile for the first time. */
    suspend fun profile(): SeekerProfile? = orNullIfMissing { api.seekerProfile() }

    suspend fun save(input: SeekerProfileInput): SeekerProfile = apiCall { api.saveSeekerProfile(input) }

    suspend fun uploadPhoto(file: PickedFile): SeekerProfile = apiCall {
        val body = file.bytes.toRequestBody(file.mimeType.toMediaTypeOrNull())
        api.uploadProfilePhoto(MultipartBody.Part.createFormData("file", file.name, body))
    }

    suspend fun photo(key: String): ByteArray = apiCall {
        withContext(Dispatchers.IO) { api.fileContent(key).use { it.bytes() } }
    }

    /** One-tap apply. [idempotencyKey] makes a retry after a dropped connection safe. */
    suspend fun apply(jobId: String, message: String, idempotencyKey: String): MyApplication =
        apiCall { api.apply(jobId, ApplyRequest(message.trim().ifEmpty { null }), idempotencyKey) }

    suspend fun applicationUpdates(cursor: String?, size: Int): CursorPage<ApplicationUpdate> =
        apiCall { api.applicationUpdates(cursor, size) }

    suspend fun applications(): List<MyApplication> = apiCall { api.myApplications() }

    /** The job seeker's application for this post, if any (shows "Applied" on the job page). */
    suspend fun applicationFor(jobId: String): MyApplication? = apiCall { api.myApplications(jobId) }.firstOrNull()

    suspend fun application(id: String): MyApplication = apiCall { api.myApplication(id) }

    suspend fun withdraw(id: String): MyApplication = apiCall { api.withdraw(id) }
}
