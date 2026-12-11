package app.kaaj.android.data.net

import app.kaaj.android.data.model.ActionRequest
import app.kaaj.android.data.model.AccountDeletion
import app.kaaj.android.data.model.AdminAccount
import app.kaaj.android.data.model.AdminEmployer
import app.kaaj.android.data.model.Applicant
import app.kaaj.android.data.model.ApplicantDecision
import app.kaaj.android.data.model.ApplyRequest
import app.kaaj.android.data.model.ChatMessage
import app.kaaj.android.data.model.CursorPage
import app.kaaj.android.data.model.VoiceProfile
import app.kaaj.android.data.model.SendChatMessage
import app.kaaj.android.data.model.EmployerProfile
import app.kaaj.android.data.model.EmployerProfileInput
import app.kaaj.android.data.model.Job
import app.kaaj.android.data.model.JobHit
import app.kaaj.android.data.model.JobsForYouPage
import app.kaaj.android.data.model.JobInput
import app.kaaj.android.data.model.GoogleChallenge
import app.kaaj.android.data.model.GoogleTokenRequest
import app.kaaj.android.data.model.LoginRequest
import app.kaaj.android.data.model.Me
import app.kaaj.android.data.model.SeenNotifications
import app.kaaj.android.data.model.ApplicationUpdate
import app.kaaj.android.data.model.MyApplication
import app.kaaj.android.data.model.PushRegistration
import app.kaaj.android.data.model.RegisterRequest
import app.kaaj.android.data.model.VerifyEmailRequest
import app.kaaj.android.data.model.SeekerProfile
import app.kaaj.android.data.model.SeekerProfileInput
import app.kaaj.android.data.model.SkillCertificate
import app.kaaj.android.data.model.Term
import app.kaaj.android.data.model.VerificationDecision
import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url

/**
 * Every backend endpoint the app uses, under /api/v1 (the same ones the web app calls).
 * Paths are relative to [Network.PLACEHOLDER_BASE].
 */
interface KaajApi {

    @GET("me/voice-profile")
    suspend fun voiceProfile(): VoiceProfile

    @Multipart @POST("me/voice-profile")
    suspend fun saveVoice(@Part("preferences") preferences: RequestBody, @Part audio: MultipartBody.Part?): VoiceProfile

    @Multipart @POST("me/voice-profile/transcribe")
    suspend fun transcribe(@Part audio: MultipartBody.Part, @Part("language") language: RequestBody): VoiceProfile

    @POST("me/voice-profile/suggestions")
    suspend fun voiceSuggestions(@Body text: Map<String, String>): VoiceProfile

    @GET("applications/{id}/messages")
    suspend fun messages(@Path("id") application: String, @Query("cursor") cursor: String?,
                         @Query("size") size: Int): CursorPage<ChatMessage>

    @POST("applications/{id}/messages")
    suspend fun sendMessage(@Path("id") application: String, @Header("Idempotency-Key") key: String,
                            @Body message: SendChatMessage): ChatMessage

    @GET("me/certificates")
    suspend fun myCertificates(): List<SkillCertificate>

    @Multipart
    @POST("me/certificates")
    suspend fun submitCertificate(
        @Header("Idempotency-Key") key: String,
        @Part("skillId") skill: RequestBody,
        @Part file: MultipartBody.Part,
    ): SkillCertificate

    @GET("admin/certificates")
    suspend fun certificateQueue(): List<SkillCertificate>

    @POST("admin/certificates/{id}/review")
    suspend fun reviewCertificate(@Path("id") id: String, @Body review: VerificationDecision): SkillCertificate

    // ---------------------------------------------------------------- sign-in (everyone)

    @GET("auth/csrf")
    suspend fun csrf()

    @POST("auth/google/challenge")
    suspend fun googleChallenge(): GoogleChallenge

    @POST("auth/google/token")
    suspend fun googleSignIn(@Body body: GoogleTokenRequest): Me

    @POST("auth/login")
    suspend fun login(@Body body: LoginRequest): Me

    @POST("auth/register")
    suspend fun register(@Body body: RegisterRequest)

    @POST("auth/verify-email")
    suspend fun verifyEmail(@Body body: VerifyEmailRequest): Me

    @POST("auth/logout")
    suspend fun logout()

    @GET("me")
    suspend fun me(): Me

    // ---------------------------------------------------------------- taxonomy (search as you type)

    @GET("taxonomy/occupations")
    suspend fun occupations(@Query("q") q: String, @Query("limit") limit: Int = 12): List<Term>

    @GET("taxonomy/skills")
    suspend fun skills(@Query("q") q: String, @Query("limit") limit: Int = 12): List<Term>

    // ---------------------------------------------------------------- employer: profile and verification

    @GET("employer/profile")
    suspend fun employerProfile(): EmployerProfile

    @PUT("employer/profile")
    suspend fun saveEmployerProfile(@Body body: EmployerProfileInput): EmployerProfile

    @Multipart
    @POST("employer/profile/document")
    suspend fun uploadDocument(
        @Part file: MultipartBody.Part,
        @Part("documentType") documentType: RequestBody,
    ): EmployerProfile

    @POST("employer/profile/submit")
    suspend fun resubmit(): EmployerProfile

    // ---------------------------------------------------------------- employer: jobs

    @GET("employer/jobs")
    suspend fun myJobs(
        @Query("status") status: String?,
        @Query("q") q: String?,
        @Query("cursor") cursor: String?,
        @Query("size") size: Int,
    ): CursorPage<Job>

    @GET("employer/jobs/summary")
    suspend fun jobCounts(): Map<String, Long>

    @GET("employer/jobs/{id}")
    suspend fun myJob(@Path("id") id: String): Job

    @POST("employer/jobs")
    suspend fun createJob(
        @Body body: JobInput,
        @Query("submit") submit: Boolean,
        @Header("Idempotency-Key") idempotencyKey: String,
    ): Job

    @PUT("employer/jobs/{id}")
    suspend fun updateJob(@Path("id") id: String, @Body body: JobInput, @Query("submit") submit: Boolean): Job

    @PATCH("employer/jobs/{id}")
    suspend fun actOnJob(@Path("id") id: String, @Body body: ActionRequest): Job

    @DELETE("employer/jobs/{id}")
    suspend fun deleteJob(@Path("id") id: String)

    // ---------------------------------------------------------------- employer: applicants

    @GET("employer/jobs/{id}/applicants")
    suspend fun applicants(@Path("id") jobId: String): List<Applicant>

    @GET("employer/applications/{id}")
    suspend fun applicant(@Path("id") id: String): Applicant

    @POST("employer/applications/{id}/status")
    suspend fun decideApplicant(@Path("id") id: String, @Body body: ApplicantDecision): Applicant

    @GET("admin/accounts")
    suspend fun adminAccounts(@Query("q") query: String, @Query("cursor") cursor: String?, @Query("size") size: Int): CursorPage<AdminAccount>

    @POST("admin/accounts/{id}/delete")
    suspend fun deleteAccount(@Path("id") id: String, @Body body: AccountDeletion)

    // ---------------------------------------------------------------- admin: verification queue

    @GET("admin/employers")
    suspend fun adminQueue(
        @Query("status") status: String,
        @Query("cursor") cursor: String?,
        @Query("size") size: Int,
    ): CursorPage<AdminEmployer>

    @GET("admin/employers/counts")
    suspend fun adminCounts(): Map<String, Long>

    @GET("admin/employers/{id}")
    suspend fun adminEmployer(@Path("id") id: String): AdminEmployer

    @POST("admin/employers/{id}/verification")
    suspend fun decideEmployer(@Path("id") id: String, @Body body: VerificationDecision): AdminEmployer

    /** An uploaded file ("/api/v1/files/{key}"), downloaded with the session cookie. */
    @Streaming
    @GET
    suspend fun download(@Url url: String): ResponseBody

    // ---------------------------------------------------------------- job seeker: search, saved jobs

    @GET("jobs")
    suspend fun searchJobs(
        @Query("q") q: String?,
        @Query("occupation") occupation: String?,
        @Query("lat") lat: Double?,
        @Query("lng") lng: Double?,
        @Query("radiusKm") radiusKm: Double?,
        @Query("wageMin") wageMin: Int?,
        @Query("type") type: String?,
        @Query("shift") shift: String?,
        @Query("sort") sort: String,
        @Query("cursor") cursor: String?,
        @Query("size") size: Int,
    ): CursorPage<JobHit>

    @GET("jobs/{id}")
    suspend fun publicJob(@Path("id") id: String): Job

    @GET("me/jobs-for-you")
    suspend fun jobsForYou(@Query("cursor") cursor: String?): JobsForYouPage

    @GET("me/saved-jobs")
    suspend fun savedJobs(): List<JobHit>

    @PUT("me/saved-jobs/{id}")
    suspend fun saveJob(@Path("id") jobId: String)

    @DELETE("me/saved-jobs/{id}")
    suspend fun unsaveJob(@Path("id") jobId: String)

    // ---------------------------------------------------------------- job seeker: profile and applications

    @GET("me/profile")
    suspend fun seekerProfile(): SeekerProfile

    @PUT("me/profile")
    suspend fun saveSeekerProfile(@Body body: SeekerProfileInput): SeekerProfile

    @Multipart
    @POST("me/profile/photo")
    suspend fun uploadProfilePhoto(@Part file: MultipartBody.Part): SeekerProfile

    @Streaming
    @GET("files/{key}")
    suspend fun fileContent(@Path("key") key: String): ResponseBody

    @POST("jobs/{id}/applications")
    suspend fun apply(
        @Path("id") jobId: String,
        @Body body: ApplyRequest,
        @Header("Idempotency-Key") idempotencyKey: String,
    ): MyApplication

    @PUT("me/push-devices/{id}")
    suspend fun registerPush(@Path("id") id: String, @Body registration: PushRegistration)

    @DELETE("me/push-devices/{id}")
    suspend fun removePush(@Path("id") id: String)

    @GET("notifications")
    suspend fun notifications(@Query("cursor") cursor: String?, @Query("size") size: Int): CursorPage<ApplicationUpdate>

    @GET("notifications/unread")
    suspend fun hasUnreadNotifications(): Boolean

    @POST("notifications/seen")
    suspend fun seenNotifications(@Body body: SeenNotifications)

    @GET("me/application-updates")
    suspend fun applicationUpdates(@Query("cursor") cursor: String?, @Query("size") size: Int): CursorPage<ApplicationUpdate>

    @GET("me/applications")
    suspend fun myApplications(@Query("jobId") jobId: String? = null): List<MyApplication>

    @GET("me/applications/{id}")
    suspend fun myApplication(@Path("id") id: String): MyApplication

    @POST("me/applications/{id}/withdraw")
    suspend fun withdraw(@Path("id") id: String): MyApplication
}
