package app.kaaj.android.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// The JSON the Spring Boot API sends and receives (the backend's records, and web/src/lib/types.ts).
// IDs are UUID strings and times are ISO-8601 instants kept as text; domain/Format.kt shows them.
// Every field the server may leave out has a default, so an older app keeps working when the API adds fields.

// ---------------------------------------------------------------- shared

@Serializable
enum class Role { SEEKER, EMPLOYER, ADMIN }

/** GET /api/v1/me: who is signed in. */
@Serializable
data class Me(
    val id: String,
    val email: String,
    val role: Role,
    val locale: String? = null,
)

/** An occupation or a skill from the taxonomy, in both languages. */
@Serializable
data class Term(
    val id: String,
    val nameBn: String,
    val nameEn: String,
)

@Serializable
data class VoiceProfile(val audioKey: String? = null, val transcript: String = "", val occupation: Term? = null,
                        val shift: Shift? = null, val monthlyMinimum: Int? = null)

@Serializable
data class VoicePreferences(val transcript: String, val occupationId: String?, val shift: Shift?, val monthlyMinimum: Int?)

@Serializable
data class ChatMessage(val id: String, val senderId: String, val text: String, val sentAt: String)

@Serializable
data class SendChatMessage(val text: String)

/** One page of a list. [nextCursor] is null on the last page. */
@Serializable
data class CursorPage<T>(
    val items: List<T> = emptyList(),
    val nextCursor: String? = null,
)

@Serializable
data class LoginRequest(val email: String, val password: String)

@Serializable
data class PushRegistration(val seekerId: String, val token: String)

@Serializable
data class RegisterRequest(val email: String, val password: String, val role: Role)

@Serializable
data class GoogleChallenge(val clientId: String, val nonce: String)

@Serializable
data class GoogleTokenRequest(val idToken: String, val role: Role? = null)

@Serializable
data class VerifyEmailRequest(val registration: RegisterRequest, val code: String)

// ---------------------------------------------------------------- employer profile and verification

@Serializable
enum class EmployerKind { HOUSEHOLD, SME, COMPANY, AGENCY, NGO }

@Serializable
enum class VerificationStatus { UNVERIFIED, PENDING, VERIFIED, REJECTED }

@Serializable
enum class DocumentType { TRADE_LICENCE, NATIONAL_ID }

/** PUT /api/v1/employer/profile */
@Serializable
data class EmployerProfileInput(
    val name: String,
    val kind: EmployerKind,
    val address: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val contactPerson: String,
    val contactPhone: String,
    val contactEmail: String? = null,
)

/** GET /api/v1/employer/profile: the business, its document and where verification stands. */
@Serializable
data class EmployerProfile(
    val id: String,
    val name: String,
    val kind: EmployerKind = EmployerKind.SME,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val contactPerson: String? = null,
    val contactPhone: String? = null,
    val contactEmail: String? = null,
    val hasDocument: Boolean = false,
    val documentName: String? = null,
    val documentType: DocumentType? = null,
    val status: VerificationStatus = VerificationStatus.UNVERIFIED,
    val verificationNote: String? = null,
    val submittedAt: String? = null,
    val verifiedAt: String? = null,
    val createdAt: String? = null,
    val canPublishJobs: Boolean = false,
    /** What is still needed before review: "name", "address", "document"… */
    val missing: List<String> = emptyList(),
)

@Serializable
data class AdminAccount(val id: String, val email: String, val role: Role, val name: String? = null)

@Serializable
data class AccountDeletion(val reason: String)

/** One employer as the admin sees it in the verification queue. */
@Serializable
data class AdminEmployer(
    val id: String,
    val name: String,
    val kind: EmployerKind = EmployerKind.SME,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val contactPerson: String? = null,
    val contactPhone: String? = null,
    val contactEmail: String? = null,
    val ownerEmail: String? = null,
    val documentName: String? = null,
    val documentType: DocumentType? = null,
    /** "/api/v1/files/{key}": downloaded with the signed-in session. */
    val documentUrl: String? = null,
    val status: VerificationStatus = VerificationStatus.PENDING,
    val verificationNote: String? = null,
    val submittedAt: String? = null,
    val verifiedAt: String? = null,
    val createdAt: String? = null,
)

/** The admin's decision on a business. */
@Serializable
enum class Decision { APPROVE, REJECT }

@Serializable
data class VerificationDecision(val decision: Decision, val reason: String? = null)

// ---------------------------------------------------------------- jobs

@Serializable
enum class JobStatus { DRAFT, IN_REVIEW, PUBLISHED, PAUSED, CLOSED, BLOCKED }

@Serializable
enum class JobType { FULL_TIME, PART_TIME, DAILY }

@Serializable
enum class Shift { DAY, NIGHT, ROTATING, FLEXIBLE }

@Serializable
enum class WagePeriod { HOUR, DAY, WEEK, MONTH, PIECE }

/** The status changes sent with PATCH /api/v1/employer/jobs/{id}. */
@Serializable
enum class JobAction { SUBMIT, PAUSE, RESUME, CLOSE, REPOST }

/** What the server allows for a post right now: the "⋮" menu. */
@Serializable
enum class AllowedAction { EDIT, SUBMIT, PAUSE, RESUME, CLOSE, REPOST, DELETE }

@Serializable
data class ActionRequest(val action: JobAction)

/** POST and PUT /api/v1/employer/jobs: the 4-step form, as the server reads it. */
@Serializable
data class JobInput(
    val titleBn: String? = null,
    val titleEn: String? = null,
    val descriptionBn: String? = null,
    val descriptionEn: String? = null,
    val occupationId: String? = null,
    val jobType: JobType = JobType.FULL_TIME,
    val shift: Shift = Shift.DAY,
    /** "08:00-17:00" */
    val hours: String? = null,
    val openings: Int? = null,
    val wageMin: Int? = null,
    val wageMax: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val areaName: String? = null,
    val remote: Boolean = false,
    val minExperienceYears: Int? = null,
    val skillIds: List<String> = emptyList(),
    val requiredDocuments: List<String> = emptyList(),
)

/** A verified business shows a badge on its posts. The employer's phone and email never appear here. */
@Serializable
data class EmployerBadge(
    val id: String,
    val name: String,
    val verified: Boolean = false,
)

/**
 * A job post. The employer's own copy (JobView) has every field; the public copy that job seekers
 * get (PublicJobView) leaves out the status fields, which then keep their defaults.
 */
@Serializable
data class Job(
    val id: String,
    val status: JobStatus = JobStatus.PUBLISHED,
    val statusReason: String? = null,
    val awaitingVerification: Boolean = false,
    val titleBn: String = "",
    val titleEn: String = "",
    val descriptionBn: String? = null,
    val descriptionEn: String? = null,
    val occupation: Term? = null,
    val jobType: JobType = JobType.FULL_TIME,
    val shift: Shift = Shift.DAY,
    val hours: String? = null,
    val openings: Int = 1,
    val wageMin: Int? = null,
    val wageMax: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val wageMonthlyMax: Int? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val areaName: String? = null,
    val remote: Boolean = false,
    val minExperienceYears: Int? = null,
    val skills: List<Term> = emptyList(),
    val requiredDocuments: List<String> = emptyList(),
    val publishedAt: String? = null,
    val expiresAt: String? = null,
    val closedAt: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val repostedFrom: String? = null,
    val employer: EmployerBadge? = null,
    val allowedActions: List<AllowedAction> = emptyList(),
)

// ---------------------------------------------------------------- job search and saved jobs (job seekers)

@Serializable
enum class SearchSort { NEWEST, NEAREST, WAGE }

/** One search result: the post, how far it is from the searcher's point, and whether they saved it. */
@Serializable
data class JobHit(
    val job: Job,
    val distanceKm: Double? = null,
    val saved: Boolean = false,
)

@Serializable
data class JobsForYouPage(
    val items: List<JobHit>,
    val nextCursor: String? = null,
    val needsOccupations: Boolean,
)

// ---------------------------------------------------------------- job seeker profile

/** PUT /api/v1/me/profile */
@Serializable
data class SeekerProfileInput(
    val displayName: String,
    val phone: String? = null,
    val occupationIds: List<String> = emptyList(),
    val skillIds: List<String> = emptyList(),
    val yearsExperience: Int = 0,
    val education: String? = null,
    val documents: List<String> = emptyList(),
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val homeAreaName: String? = null,
    val travelRadiusKm: Double = 10.0,
    val expectedWage: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val shifts: List<String> = emptyList(),
)

/** GET /api/v1/me/profile, with the completeness meter and what is still missing. */
@Serializable
data class SeekerProfile(
    val userId: String? = null,
    val displayName: String = "",
    val phone: String? = null,
    val occupations: List<Term> = emptyList(),
    val skills: List<Term> = emptyList(),
    val yearsExperience: Int = 0,
    val education: String? = null,
    val documents: List<String> = emptyList(),
    /** Rounded by the server to about 500 m, for privacy. */
    val homeLatitude: Double? = null,
    val homeLongitude: Double? = null,
    val homeAreaName: String? = null,
    val travelRadiusKm: Double = 10.0,
    val expectedWage: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val shifts: List<String> = emptyList(),
    /** 0–100 */
    val completeness: Int = 0,
    val missing: List<String> = emptyList(),
    val readyToApply: Boolean = false,
    val photoKey: String? = null,
    val certifiedSkills: List<Term> = emptyList(),
    val updatedAt: String? = null,
)

// ---------------------------------------------------------------- applications

@Serializable
enum class ApplicationStatus { APPLIED, VIEWED, SHORTLISTED, INTERVIEW, HIRED, DECLINED, WITHDRAWN }

/** Who moved an application: the job seeker, the employer, or the system ("Viewed"). */
@Serializable
enum class Actor { SEEKER, EMPLOYER, SYSTEM }

@Serializable
data class ApplyRequest(val message: String? = null)

/** The post an application is for, as the job seeker's list shows it. */
@Serializable
data class JobBrief(
    val id: String,
    val titleBn: String = "",
    val titleEn: String = "",
    val employerName: String? = null,
    val employerVerified: Boolean = false,
    val wageMin: Int? = null,
    val wageMax: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val areaName: String? = null,
    val remote: Boolean = false,
    /** False once the post is closed, paused or expired. */
    val open: Boolean = true,
)

@Serializable
data class ApplicationUpdate(
    val id: String,
    val applicationId: String,
    val status: ApplicationStatus,
    val at: String,
    val titleBn: String = "",
    val titleEn: String = "",
    val employerName: String? = null,
    val applicantName: String? = null,
)

@Serializable
data class SeenNotifications(val ids: List<String>)

/** One step of an application's history. */
@Serializable
data class TimelineEntry(
    val fromStatus: ApplicationStatus? = null,
    val toStatus: ApplicationStatus,
    val actor: Actor = Actor.SYSTEM,
    val note: String? = null,
    val at: String? = null,
)

/** One of the job seeker's own applications. [timeline] is filled on the detail page only. */
@Serializable
data class MyApplication(
    val id: String,
    val status: ApplicationStatus,
    val message: String? = null,
    val appliedAt: String? = null,
    val updatedAt: String? = null,
    val interviewAt: String? = null,
    val interviewPlace: String? = null,
    val job: JobBrief? = null,
    val canWithdraw: Boolean = false,
    val timeline: List<TimelineEntry> = emptyList(),
)

/** A match reason or gap: a stable [code] plus the numbers it talks about ("matched", "asked", "km"). */
@Serializable
data class Reason(
    val code: String,
    val values: Map<String, JsonElement> = emptyMap(),
)

/** The job seeker as an employer sees them. [phone] stays null until the applicant is shortlisted. */
@Serializable
data class SeekerBrief(
    val certifiedSkills: List<Term> = emptyList(),
    val displayName: String = "",
    val areaName: String? = null,
    val yearsExperience: Int = 0,
    val education: String? = null,
    val occupations: List<Term> = emptyList(),
    val skills: List<Term> = emptyList(),
    val documents: List<String> = emptyList(),
    val expectedWage: Int? = null,
    val wagePeriod: WagePeriod? = null,
    val shifts: List<String> = emptyList(),
    val phone: String? = null,
)

@Serializable
enum class CertificateStatus { PENDING, APPROVED, REJECTED }

@Serializable
data class SkillCertificate(
    val id: String,
    val seekerName: String,
    val skill: Term,
    val status: CertificateStatus,
    val reason: String? = null,
    val submittedAt: String,
    val reviewedAt: String? = null,
    val fileKey: String? = null,
)

/** One applicant with the rule-based match score (0–1), its reasons and gaps, and the allowed next steps. */
@Serializable
data class Applicant(
    val applicationId: String,
    val status: ApplicationStatus,
    val message: String? = null,
    val appliedAt: String? = null,
    val updatedAt: String? = null,
    val interviewAt: String? = null,
    val interviewPlace: String? = null,
    val seeker: SeekerBrief? = null,
    val score: Double = 0.0,
    val reasons: List<Reason> = emptyList(),
    val gaps: List<Reason> = emptyList(),
    val distanceKm: Double? = null,
    val nextStatuses: List<ApplicationStatus> = emptyList(),
    val timeline: List<TimelineEntry> = emptyList(),
)

/** POST /api/v1/employer/applications/{id}/status */
@Serializable
data class ApplicantDecision(
    val status: ApplicationStatus,
    val note: String? = null,
    val interviewAt: String? = null,
    val interviewPlace: String? = null,
)
