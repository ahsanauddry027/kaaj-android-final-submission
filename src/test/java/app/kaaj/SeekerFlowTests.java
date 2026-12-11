package app.kaaj;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import app.kaaj.shared.FileStore;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.json.JsonMapper;

/**
 * The job seeker side of the Kotlin/Android build, end to end: profile, search, saved jobs, one-click
 * apply, the employer's ranked applicants and decisions, the timeline and withdrawing.
 * Needs Docker Desktop (Testcontainers); without Docker these tests are skipped.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "DB_PASSWORD=unused",
        "kaaj.admin.email=admin@test.kaaj",
        "kaaj.admin.password=Admin@12345",
        "kaaj.files.dir=target/test-uploads"
})
class SeekerFlowTests extends EmailRegistrationFixture {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18");


    @Test
    void aJobSeekerFindsAJobAppliesAndTheEmployerShortlistsThem() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        String jobId = publishedJob(employer, "ড্রাইভার");
        MockHttpSession seeker = signUp("seeker-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");

        // No profile yet: the profile page says so, and applying is refused.
        mvc.perform(get("/api/v1/me/profile").session(seeker)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/jobs/" + jobId + "/applications").session(seeker).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.profile-needed"));

        // The profile: the home point is rounded, and the meter shows what's missing.
        mvc.perform(put("/api/v1/me/profile").session(seeker).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"displayName": "রহিম", "phone": "01811-223344", "occupationIds": ["%s"],
                                 "skillIds": [], "yearsExperience": 5, "documents": ["DRIVING_PRO_LIGHT"],
                                 "homeLatitude": 23.8913, "homeLongitude": 90.4049, "homeAreaName": "Tongi",
                                 "travelRadiusKm": 10, "expectedWage": 18000, "wagePeriod": "MONTH", "shifts": ["DAY"]}
                                """.formatted(occupationId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.homeLatitude").value(23.89))
                .andExpect(jsonPath("$.readyToApply").value(true))
                .andExpect(jsonPath("$.missing", hasItem("skills")));

        // Search: a Banglish misspelling finds the post, nearest first, with the distance.
        mvc.perform(get("/api/v1/jobs").param("q", "draiver").param("lat", "23.89").param("lng", "90.405")
                        .param("radiusKm", "10").param("sort", "NEAREST").session(seeker))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].job.id", hasItem(jobId)));

        // Save it for later.
        mvc.perform(put("/api/v1/me/saved-jobs/" + jobId).session(seeker).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me/saved-jobs").session(seeker))
                .andExpect(jsonPath("$[*].job.id", hasItem(jobId)));

        // One-click apply; the same Idempotency-Key gives back the same application.
        String key = UUID.randomUUID().toString();
        String first = mvc.perform(post("/api/v1/jobs/" + jobId + "/applications").session(seeker).with(csrf())
                        .header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\": \"৫ বছরের অভিজ্ঞতা\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andReturn().getResponse().getContentAsString();
        String applicationId = JsonPath.read(first, "$.id");
        mvc.perform(post("/api/v1/jobs/" + jobId + "/applications").session(seeker).with(csrf())
                        .header("Idempotency-Key", key))
                .andExpect(jsonPath("$.id").value(applicationId));
        mvc.perform(post("/api/v1/jobs/" + jobId + "/applications").session(seeker).with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("application.already-applied"));

        // The employer sees the applicant with the score and reasons, but not the phone yet.
        mvc.perform(get("/api/v1/employer/jobs/" + jobId + "/applicants").session(employer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applicationId").value(applicationId))
                .andExpect(jsonPath("$[0].reasons[*].code", hasItem("OCCUPATION_MATCH")))
                .andExpect(jsonPath("$[0].seeker.phone").doesNotExist());

        // Opening it marks it viewed; shortlisting shares the phone number.
        mvc.perform(get("/api/v1/employer/applications/" + applicationId).session(employer))
                .andExpect(jsonPath("$.status").value("VIEWED"));
        mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"SHORTLISTED\", \"note\": \"কাল ১০টায় আসুন\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHORTLISTED"))
                .andExpect(jsonPath("$.seeker.phone").value("01811-223344"));
        mvc.perform(post("/api/v1/employer/applications/" + applicationId + "/status").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"APPLIED\"}"))
                .andExpect(status().isBadRequest());

        // The job seeker follows it on "My applications", with the timeline.
        String mine = mvc.perform(get("/api/v1/me/applications/" + applicationId).session(seeker))
                .andExpect(jsonPath("$.status").value("SHORTLISTED"))
                .andReturn().getResponse().getContentAsString();
        assertThat(JsonPath.<java.util.List<String>>read(mine, "$.timeline[*].toStatus"))
                .containsExactly("APPLIED", "VIEWED", "SHORTLISTED");

        // Withdrawing hides the application from the employer.
        mvc.perform(post("/api/v1/me/applications/" + applicationId + "/withdraw").session(seeker).with(csrf()))
                .andExpect(jsonPath("$.status").value("WITHDRAWN"));
        mvc.perform(get("/api/v1/employer/jobs/" + jobId + "/applicants").session(employer))
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(delete("/api/v1/me/saved-jobs/" + jobId).session(seeker).with(csrf())).andExpect(status().isNoContent());
    }

    @Test
    void onlyJobSeekersReachTheirPagesAndOnlyOwnersSeeApplicants() throws Exception {
        MockHttpSession employer = verifiedEmployer();
        String jobId = publishedJob(employer, "নিরাপত্তা প্রহরী");
        mvc.perform(get("/api/v1/me/profile").session(employer)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/jobs/" + jobId + "/applications").session(employer).with(csrf()))
                .andExpect(status().isForbidden());

        MockHttpSession otherEmployer = verifiedEmployer();
        mvc.perform(get("/api/v1/employer/jobs/" + jobId + "/applicants").session(otherEmployer))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/jobs").param("cursor", "junk")).andExpect(status().isBadRequest());
    }

    @Test
    void seekerPhotoSurvivesProfileEditsAndReplacementRetiresTheOldFile() throws Exception {
        MockHttpSession owner = signUp("photo-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        MockHttpSession other = signUp("other-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        String profile = "/api/v1/me/profile";
        mvc.perform(put(profile).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Photo Seeker\"}")).andExpect(status().isOk());
        String result = mvc.perform(multipart(profile + "/photo").file(licence()).session(owner).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(result, "$.photoKey");
        String file = "/api/v1/files/" + key;
        mvc.perform(get(file).session(owner)).andExpect(status().isOk());
        mvc.perform(get(file).session(other)).andExpect(status().isNotFound());
        mvc.perform(put(profile).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Updated Name\"}")).andExpect(jsonPath("$.photoKey").value(key));
        mvc.perform(multipart(profile + "/photo").file(new MockMultipartFile("file", "bad.jpg", "image/jpeg",
                "plain text".getBytes(java.nio.charset.StandardCharsets.UTF_8))).session(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(file).session(owner)).andExpect(status().isOk());
        mvc.perform(multipart(profile + "/photo").file(licence()).session(owner).with(csrf())).andExpect(status().isOk());
        mvc.perform(get(file).session(owner)).andExpect(status().isNotFound());
    }

    // ------------------------------------------------------------------ helpers

    @Test
    void skillCertificateReviewIsPrivateRetryableAndPublishesOnlyApprovedSkills() throws Exception {
        var owner = signUp("cert-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var other = signUp("peer-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var admin = signIn("admin@test.kaaj", "Admin@12345");
        var employer = verifiedEmployer();
        String job = publishedJob(employer, "Pickup driver");
        String skill = JsonPath.read(mvc.perform(get("/api/v1/taxonomy/skills").param("q", "driving"))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        mvc.perform(put("/api/v1/me/profile").session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"displayName\":\"Test Driver\",\"occupationIds\":[\"" + occupationId() + "\"]}"))
                .andExpect(status().isOk());
        String app = JsonPath.read(mvc.perform(post("/api/v1/jobs/" + job + "/applications").session(owner).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String mine = "/api/v1/me/certificates";
        String queue = "/api/v1/admin/certificates";
        String key = UUID.randomUUID().toString();
        var upload = multipart(mine).file(licence()).param("skillId", skill).header("Idempotency-Key", key);
        String body = mvc.perform(upload.session(owner).with(csrf())).andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING")).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$.id");
        String photo = "/api/v1/files/" + JsonPath.read(body, "$.fileKey");
        String review = queue + "/" + id + "/review";
        mvc.perform(upload.session(owner).with(csrf())).andExpect(jsonPath("$.id").value(id));
        mvc.perform(get(mine).session(owner)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(mine).session(other)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(photo).session(owner)).andExpect(status().isOk());
        mvc.perform(get(photo).session(admin)).andExpect(status().isOk());
        mvc.perform(get(photo).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(photo).session(employer)).andExpect(status().isNotFound());
        mvc.perform(get(queue).session(owner)).andExpect(status().isForbidden());
        mvc.perform(get(queue).session(admin)).andExpect(jsonPath("$[*].id", hasItem(id)));
        mvc.perform(post(review).session(owner).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}")).andExpect(status().isForbidden());
        mvc.perform(post(review).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECT\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(review).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"REJECT\",\"reason\":\"Unreadable date\"}")).andExpect(status().isOk());
        mvc.perform(get(mine).session(owner)).andExpect(jsonPath("$[0].reason").value("Unreadable date"));
        mvc.perform(get("/api/v1/me/profile").session(owner)).andExpect(jsonPath("$.certifiedSkills.length()").value(0));
        mvc.perform(get(photo).session(admin)).andExpect(status().isNotFound());
        mvc.perform(post(review).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"decision\":\"APPROVE\"}")).andExpect(status().isConflict());

        String replacement = mvc.perform(multipart(mine).file(licence()).param("skillId", skill)
                .header("Idempotency-Key", UUID.randomUUID()).session(owner).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String next = queue + "/" + JsonPath.read(replacement, "$.id") + "/review";
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post(next).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"decision\":\"APPROVE\"}")).andExpect(jsonPath("$.status").value("APPROVED"));
        }
        mvc.perform(get("/api/v1/me/profile").session(owner)).andExpect(jsonPath("$.certifiedSkills[0].id").value(skill));
        mvc.perform(get("/api/v1/employer/applications/" + app).session(employer))
                .andExpect(jsonPath("$.seeker.certifiedSkills[0].id").value(skill));
        mvc.perform(get(queue).session(admin)).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(mine).session(owner)).andExpect(jsonPath("$[0].status").value("APPROVED"))
                .andExpect(jsonPath("$[1].status").value("REJECTED"));
    }

    @Test
    void certificateSubmissionsRequireARealImageAndKnownSkill() throws Exception {
        var owner = signUp("upload-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        String mine = "/api/v1/me/certificates";
        String skill = JsonPath.read(mvc.perform(get("/api/v1/taxonomy/skills").param("q", "driving"))
                .andReturn().getResponse().getContentAsString(), "$[0].id");
        mvc.perform(multipart(mine).file(licence()).param("skillId", UUID.randomUUID().toString())
                .header("Idempotency-Key", UUID.randomUUID()).session(owner).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart(mine).file(new MockMultipartFile("file", "photo.jpg", "image/jpeg", new byte[] {1, 2}))
                .param("skillId", skill).header("Idempotency-Key", UUID.randomUUID()).session(owner).with(csrf()))
                .andExpect(status().isBadRequest());
        mvc.perform(get(mine).session(owner)).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void jobsForYouReadsOnlyTheSignedInSeekersPreferences() throws Exception {
        String feed = "/api/v1/me/jobs-for-you";
        var seeker = signUp("feed-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var employer = verifiedEmployer();
        mvc.perform(get(feed)).andExpect(status().isUnauthorized());
        mvc.perform(get(feed).session(employer)).andExpect(status().isForbidden());
        mvc.perform(get(feed).session(seeker)).andExpect(status().isOk())
                .andExpect(jsonPath("$.needsOccupations").value(true))
                .andExpect(jsonPath("$.items").isEmpty());

        String carpenter = occupationId("carpenter");
        String welder = occupationId("welder");
        String first = publishedJob(employer, "Workshop carpenter", carpenter);
        String second = publishedJob(employer, "Workshop welder", welder);
        String closed = publishedJob(employer, "Filled workshop vacancy", carpenter);
        mvc.perform(patch("/api/v1/employer/jobs/" + closed).session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"CLOSE\"}"))
                .andExpect(status().isOk());
        publishedJob(employer, "Unrelated vacancy", occupationId());
        mvc.perform(put("/api/v1/me/saved-jobs/" + second).session(seeker).with(csrf())).andExpect(status().isNoContent());

        setOccupations(seeker, carpenter, welder);
        String page = mvc.perform(get(feed).param("size", "1").session(seeker)).andExpect(status().isOk())
                .andExpect(jsonPath("$.needsOccupations").value(false))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].job.id").value(second))
                .andExpect(jsonPath("$.items[0].job.occupation.id").value(welder))
                .andExpect(jsonPath("$.items[0].saved").value(true))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(page, "$.nextCursor");
        mvc.perform(get(feed).param("size", "1").param("cursor", cursor).session(seeker))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].job.id").value(first))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());

        setOccupations(seeker, carpenter);
        mvc.perform(get(feed).session(seeker)).andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].job.id").value(first));
        setOccupations(seeker, occupationId("plumber"));
        mvc.perform(get(feed).session(seeker)).andExpect(jsonPath("$.needsOccupations").value(false))
                .andExpect(jsonPath("$.items").isEmpty());
        setOccupations(seeker);
        mvc.perform(get(feed).session(seeker)).andExpect(jsonPath("$.needsOccupations").value(true))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void profileNotificationsBelongToTheRecipientAndOnlyVisibleEventsAreAcknowledged() throws Exception {
        var employer = verifiedEmployer();
        var otherEmployer = verifiedEmployer();
        var seeker = signUp("notify-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var otherSeeker = signUp("notify-other-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        setOccupations(seeker, occupationId());
        String job = publishedJob(employer, "Notification driver");
        String inbox = "/api/v1/notifications";
        String apply = "/api/v1/jobs/" + job + "/applications";
        String key = UUID.randomUUID().toString();
        String applied = mvc.perform(post(apply).session(seeker).with(csrf()).header("Idempotency-Key", key))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(applied, "$.id");
        mvc.perform(post(apply).session(seeker).with(csrf()).header("Idempotency-Key", key))
                .andExpect(status().isCreated());
        String feed = mvc.perform(get(inbox).session(employer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].applicationId").value(id))
                .andExpect(jsonPath("$.items[0].status").value("APPLIED"))
                .andExpect(jsonPath("$.items[0].applicantName").isString())
                .andReturn().getResponse().getContentAsString();
        String event = JsonPath.read(feed, "$.items[0].id");
        mvc.perform(get(inbox).session(otherEmployer)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(inbox + "/unread").session(seeker)).andExpect(jsonPath("$").value(false));
        acknowledgeNotification(otherEmployer, event);
        mvc.perform(get(inbox + "/unread").session(employer)).andExpect(jsonPath("$").value(true));
        acknowledgeNotification(employer, event);
        mvc.perform(get(inbox + "/unread").session(employer)).andExpect(jsonPath("$").value(false));

        String decision = "/api/v1/employer/applications/" + id + "/status";
        mvc.perform(post(decision).session(employer).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SHORTLISTED\"}")).andExpect(status().isOk());
        String first = mvc.perform(get(inbox).session(seeker)).andExpect(jsonPath("$.items[0].status").value("SHORTLISTED"))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post(decision).session(employer).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(Map.of("status", "INTERVIEW",
                        "interviewAt", java.time.Instant.now().plusSeconds(86400).toString(), "interviewPlace", "Office"))))
                .andExpect(status().isOk());
        acknowledgeNotification(seeker, JsonPath.read(first, "$.items[0].id"));
        mvc.perform(get(inbox + "/unread").session(seeker)).andExpect(jsonPath("$").value(true));
        mvc.perform(get(inbox + "/unread").session(otherSeeker)).andExpect(jsonPath("$").value(false));
        String latest = mvc.perform(get(inbox).session(seeker).param("size", "1"))
                .andExpect(jsonPath("$.items[0].status").value("INTERVIEW"))
                .andReturn().getResponse().getContentAsString();
        acknowledgeNotification(seeker, JsonPath.read(latest, "$.items[0].id"));
        mvc.perform(get(inbox + "/unread").session(seeker)).andExpect(jsonPath("$").value(false));

        mvc.perform(post("/api/v1/me/applications/" + id + "/withdraw").session(seeker).with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(get(inbox).session(employer)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(post(apply).session(seeker).with(csrf()).header("Idempotency-Key", UUID.randomUUID()))
                .andExpect(status().isCreated());
        mvc.perform(get(inbox + "/unread").session(employer)).andExpect(jsonPath("$").value(true));
        mvc.perform(get(inbox).session(employer)).andExpect(jsonPath("$.items.length()").value(1));
    }

    private void acknowledgeNotification(MockHttpSession session, String event) throws Exception {
        mvc.perform(post("/api/v1/notifications/seen").session(session).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"ids\":[\"" + event + "\"]}")).andExpect(status().isNoContent());
    }

    @Test
    void updatesFollowEmployerDecisionsAndStayPrivateAcrossPages() throws Exception {
        var employer = verifiedEmployer();
        var seeker = signUp("updates-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var other = signUp("other-updates-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        String feed = "/api/v1/me/application-updates";
        mvc.perform(get(feed)).andExpect(status().isUnauthorized());
        mvc.perform(get(feed).session(employer)).andExpect(status().isForbidden());
        setOccupations(seeker, occupationId());
        String job = publishedJob(employer, "Updates driver");
        String applied = mvc.perform(post("/api/v1/jobs/" + job + "/applications").session(seeker).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(applied, "$.id");
        String applicant = "/api/v1/employer/applications/" + id;
        mvc.perform(get(applicant).session(employer)).andExpect(status().isOk());
        mvc.perform(get(feed).session(seeker)).andExpect(jsonPath("$.items").isEmpty());

        mvc.perform(post(applicant + "/status").session(employer).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"status\":\"SHORTLISTED\"}")).andExpect(status().isOk());
        String interview = java.time.Instant.now().plusSeconds(86400).toString();
        mvc.perform(post(applicant + "/status").session(employer).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(Map.of("status", "INTERVIEW",
                        "interviewAt", interview, "interviewPlace", "Workshop")))).andExpect(status().isOk());
        String page = mvc.perform(get(feed).param("size", "1").session(seeker)).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].applicationId").value(id))
                .andExpect(jsonPath("$.items[0].titleBn").value("Updates driver"))
                .andExpect(jsonPath("$.items[0].employerName").value("Test Business"))
                .andExpect(jsonPath("$.items[0].at").isString())
                .andExpect(jsonPath("$.items[0].status").value("INTERVIEW"))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(page, "$.nextCursor");
        mvc.perform(get(feed).session(other)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(feed).param("cursor", cursor).session(other)).andExpect(jsonPath("$.items").isEmpty());
        mvc.perform(get(feed).param("cursor", cursor).session(seeker))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].status").value("SHORTLISTED"))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
        mvc.perform(get(feed).param("cursor", "invalid").session(seeker)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/me/applications/" + id).session(seeker))
                .andExpect(jsonPath("$.interviewPlace").value("Workshop"));
        mvc.perform(get("/api/v1/me/applications/" + id).session(other)).andExpect(status().isNotFound());
    }

    @Test
    void pushDevicesRequireASeekerAndRejectCrossAccountRegistration() throws Exception {
        String endpoint = "/api/v1/me/push-devices/" + UUID.randomUUID();
        mvc.perform(delete(endpoint).with(csrf())).andExpect(status().isUnauthorized());
        var employer = signUp("push-employer-" + UUID.randomUUID() + "@test.kaaj", "EMPLOYER");
        mvc.perform(delete(endpoint).session(employer).with(csrf())).andExpect(status().isForbidden());
        var seeker = signUp("push-seeker-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        mvc.perform(put(endpoint).session(seeker).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"seekerId\":\"" + UUID.randomUUID() + "\",\"token\":\"phone\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void chatParticipantsCanReplyPageAndRetryWithoutSharingMessagesWithOtherAccounts() throws Exception {
        var employer = verifiedEmployer();
        var seeker = signUp("chat-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var other = signUp("other-chat-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var otherEmployer = verifiedEmployer();
        setOccupations(seeker, occupationId());
        String job = publishedJob(employer, "Chat driver");
        String response = mvc.perform(post("/api/v1/jobs/" + job + "/applications").session(seeker).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(response, "$.id");
        String thread = "/api/v1/applications/" + id + "/messages";
        mvc.perform(get(thread)).andExpect(status().isUnauthorized());
        mvc.perform(get(thread).session(employer)).andExpect(jsonPath("$.items").isEmpty());
        String key = UUID.randomUUID().toString();
        var first = chatPost(thread, seeker, key, " Hello ");
        mvc.perform(first).andExpect(status().isForbidden()); // A session alone does not supply CSRF.
        String sent = mvc.perform(first.with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.text").value("Hello"))
                .andReturn().getResponse().getContentAsString();
        String messageId = JsonPath.read(sent, "$.id");
        mvc.perform(chatPost(thread, seeker, key, "Hello").with(csrf()))
                .andExpect(jsonPath("$.id").value(messageId));
        mvc.perform(chatPost(thread, seeker, key, "Changed").with(csrf())).andExpect(status().isConflict());
        mvc.perform(chatPost(thread, employer, key, "কাল দেখা হবে").with(csrf())).andExpect(status().isOk());
        for (var outsider : java.util.List.of(other, otherEmployer)) {
            mvc.perform(get(thread).session(outsider)).andExpect(status().isNotFound());
            mvc.perform(chatPost(thread, outsider, key, "Hello").with(csrf())).andExpect(status().isNotFound());
        }
        var admin = signIn("admin@test.kaaj", "Admin@12345");
        mvc.perform(get(thread).session(admin)).andExpect(status().isForbidden());
        for (String invalid : java.util.List.of("   ", "z".repeat(2001))) {
            mvc.perform(chatPost(thread, seeker, UUID.randomUUID().toString(), invalid).with(csrf()))
                    .andExpect(status().isBadRequest());
        }
        String newest = mvc.perform(get(thread).session(seeker).param("size", "1"))
                .andExpect(jsonPath("$.items[0].text").value("কাল দেখা হবে"))
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        String cursor = JsonPath.read(newest, "$.nextCursor");
        mvc.perform(get(thread).session(employer).param("cursor", cursor))
                .andExpect(jsonPath("$.items.length()").value(1)).andExpect(jsonPath("$.items[0].id").value(messageId));
        mvc.perform(post("/api/v1/me/applications/" + id + "/withdraw").session(seeker).with(csrf()))
                .andExpect(status().isOk());
        for (var participant : java.util.List.of(seeker, employer)) {
            mvc.perform(get(thread).session(participant)).andExpect(status().isNotFound());
            mvc.perform(chatPost(thread, participant, key, "Hello").with(csrf())).andExpect(status().isNotFound());
        }
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder chatPost(
            String thread, MockHttpSession session, String key, String text) {
        return post(thread).session(session).header("Idempotency-Key", key).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(Map.of("text", text)));
    }

    @Test
    void voiceIntroductionAndConfirmedFiltersArePrivateAndReplaceable() throws Exception {
        var owner = signUp("voice-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var other = signUp("voice-other-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        String path = "/api/v1/me/voice-profile";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).session(owner)).andExpect(jsonPath("$.audioKey").doesNotExist());
        String occupation = occupationId("pickup driver");
        String prefs = """
                {"transcript":"Pickup driver","occupationId":"%s","shift":"DAY","monthlyMinimum":20000}
                """.formatted(occupation);
        var preferences = new MockMultipartFile("preferences", "", "application/json", prefs.getBytes());
        byte[] clip = sampleVoice();
        var recording = new MockMultipartFile("audio", "intro.wav", "audio/wav", clip);
        String result = mvc.perform(multipart(path).file(preferences).file(recording).session(owner).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.occupation.id").value(occupation))
                .andExpect(jsonPath("$.shift").value("DAY")).andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(result, "$.audioKey");
        String file = "/api/v1/files/" + key;
        assertThat(mvc.perform(get(file).session(owner)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsByteArray()).isEqualTo(clip);
        mvc.perform(get(file).session(other)).andExpect(status().isNotFound());
        mvc.perform(get(path).session(other)).andExpect(jsonPath("$.transcript").value(""));
        mvc.perform(multipart(path).file(preferences).file(new MockMultipartFile("audio", new byte[45]))
                .session(owner).with(csrf())).andExpect(status().isBadRequest());
        mvc.perform(multipart(path).file(preferences).session(owner).with(csrf())).andExpect(jsonPath("$.audioKey").value(key));
        mvc.perform(get(path).session(owner)).andExpect(jsonPath("$.monthlyMinimum").value(20000));
        clip[100] = 9;
        mvc.perform(multipart(path).file(preferences).file(new MockMultipartFile("audio", clip))
                .session(owner).with(csrf())).andExpect(status().isOk());
        mvc.perform(get(file).session(owner)).andExpect(status().isNotFound());
        java.util.Arrays.fill(clip, 44, clip.length, (byte) 0);
        mvc.perform(multipart(path + "/transcribe").file(new MockMultipartFile("audio", clip)).param("language", "en")
                .session(owner).with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.transcript").value(""));
        String speech = "আমি ড্রাইভারের কাজ চাই, দিনের শিফটে, মাসে অন্তত বিশ হাজার টাকা।";
        var draft = JsonMapper.builder().build().writeValueAsString(Map.of("transcript", speech));
        mvc.perform(post(path + "/suggestions").contentType(MediaType.APPLICATION_JSON).content(draft)
                .session(owner).with(csrf())).andExpect(jsonPath("$.occupation.id").value(occupation))
                .andExpect(jsonPath("$.shift").value("DAY")).andExpect(jsonPath("$.monthlyMinimum").value(20000));
        mvc.perform(post(path + "/suggestions").contentType(MediaType.APPLICATION_JSON).content("{\"transcript\":\"I have 5 years of experience\"}")
                .session(owner).with(csrf())).andExpect(jsonPath("$.monthlyMinimum").doesNotExist()).andExpect(jsonPath("$.shift").doesNotExist());
    }

    private static byte[] sampleVoice() {
        int samples = 4000;
        var b = java.nio.ByteBuffer.allocate(44 + samples * 2).order(java.nio.ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(b.capacity() - 8).put("WAVEfmt ".getBytes()).putInt(16)
                .putShort((short) 1).putShort((short) 1).putInt(16000).putInt(32000)
                .putShort((short) 2).putShort((short) 16).put("data".getBytes()).putInt(samples * 2);
        for (int i = 0; i < samples; i++) b.putShort((short) (2000 * Math.sin(i * 0.1)));
        return b.array();
    }

    @Autowired JdbcClient db;
    @Autowired FileStore files;

    @Test
    void accountDeletionRequiresAnAdminCsrfAndAReasonEvenWithoutAProfile() throws Exception {
        var admin = signIn("admin@test.kaaj", "Admin@12345");
        String prefix = "remove-" + UUID.randomUUID();
        var seeker = signUp(prefix + "-1@test.kaaj", "SEEKER");
        var employer = signUp(prefix + "-2@test.kaaj", "EMPLOYER");
        String accounts = "/api/v1/admin/accounts";
        String id = accountId(seeker);
        String endpoint = accounts + "/" + id + "/delete";
        mvc.perform(get(accounts)).andExpect(status().isUnauthorized());
        mvc.perform(get(accounts).session(seeker)).andExpect(status().isForbidden());
        mvc.perform(get(accounts).session(admin).param("q", "admin@test.kaaj")).andExpect(jsonPath("$.items").isEmpty());
        String page = mvc.perform(get(accounts).session(admin).param("q", prefix.toUpperCase()).param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value(id))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get(accounts).session(admin).param("q", prefix).param("size", "1")
                        .param("cursor", (String) JsonPath.read(page, "$.nextCursor")))
                .andExpect(jsonPath("$.items[0].id").value(accountId(employer)));
        for (var actor : java.util.List.of(seeker, employer)) {
            mvc.perform(deletion(id, actor, "Requested").with(csrf())).andExpect(status().isForbidden());
        }
        mvc.perform(deletion(id, admin, "Requested")).andExpect(status().isForbidden());
        mvc.perform(deletion(accountId(admin), admin, "Requested").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post(endpoint).session(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("account.delete.reason"));
        for (String invalid : java.util.List.of(" ", " ", "x".repeat(501))) {
            mvc.perform(deletion(id, admin, invalid).with(csrf())).andExpect(status().isBadRequest());
        }
        assertThat(accountId(seeker)).isEqualTo(id);
        mvc.perform(deletion(id, admin, "  ব্যবহারকারীর অনুরোধ  ").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(deletion(id, admin, "Retry").with(csrf())).andExpect(status().isNotFound());
        assertThat(db.sql("""
                SELECT details->>'reason' FROM audit_log WHERE action='ACCOUNT_DELETED' AND target=?
                AND actor_id=? AND details->>'role'='SEEKER'
                """).params("user:" + id, UUID.fromString(accountId(admin))).query(String.class).list())
                .containsExactly("ব্যবহারকারীর অনুরোধ");
        mvc.perform(get("/api/v1/me").session(seeker)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content(registration(prefix + "-1@test.kaaj", "SEEKER"))).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingAnEmployerRemovesEveryVacancyAndItsApplicationsAcrossSeekers() throws Exception {
        var admin = signIn("admin@test.kaaj", "Admin@12345");
        var employer = verifiedEmployer();
        var otherEmployer = verifiedEmployer();
        String job = publishedJob(employer, "Closing workshop");
        String secondJob = publishedJob(employer, "Second workshop");
        String remainingJob = publishedJob(otherEmployer, "Neighbouring workshop");
        var first = signUp("first-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var second = signUp("second-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        setOccupations(first, occupationId());
        setOccupations(second, occupationId());
        String removed = applyFor(first, job);
        String alsoRemoved = applyFor(second, secondJob);
        String kept = applyFor(first, remainingJob);
        mvc.perform(chatPost("/api/v1/applications/" + removed + "/messages", employer,
                UUID.randomUUID().toString(), "Interview confirmed").with(csrf())).andExpect(status().isOk());
        mvc.perform(put("/api/v1/me/saved-jobs/" + job).session(second).with(csrf())).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/reports").with(csrf()).session(second).contentType(MediaType.APPLICATION_JSON)
                .content("{\"subjectType\":\"JOB\",\"subjectId\":\"" + job + "\",\"reason\":\"OTHER\"}"))
                .andExpect(status().isCreated());
        String owner = accountId(employer);
        String key = db.sql("SELECT document_key FROM employer WHERE owner_id=?").param(UUID.fromString(owner))
                .query(String.class).single();
        assertThat(files.exists(key)).isTrue();
        mvc.perform(deletion(owner, admin, "Business closed").with(csrf())).andExpect(status().isNoContent());
        assertThat(files.exists(key)).isFalse();
        for (String lost : java.util.List.of(job, secondJob)) {
            mvc.perform(get("/api/v1/jobs/" + lost)).andExpect(status().isNotFound());
        }
        for (String lost : java.util.List.of(removed, alsoRemoved)) {
            assertThat(db.sql("SELECT count(*) FROM application WHERE id=?").param(UUID.fromString(lost))
                    .query(Integer.class).single()).isZero();
        }
        assertThat(db.sql("SELECT count(*) FROM application_message WHERE application_id=?").param(UUID.fromString(removed))
                .query(Integer.class).single()).isZero();
        assertThat(db.sql("SELECT count(*) FROM trust_case WHERE subject_id=?").param(UUID.fromString(job))
                .query(Integer.class).single()).isZero();
        mvc.perform(get("/api/v1/me/saved-jobs").session(second)).andExpect(jsonPath("$").isEmpty());
        mvc.perform(get("/api/v1/me/applications/" + kept).session(first)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/employer/jobs").session(employer)).andExpect(status().isUnauthorized());
    }

    @Test
    void deletingASeekerRetiresTheirFilesAndApplicationsAndKeepsOtherApplicants() throws Exception {
        var admin = signIn("admin@test.kaaj", "Admin@12345");
        var employer = verifiedEmployer();
        String job = publishedJob(employer, "Job with two applicants");
        var seeker = signUp("departing-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        var other = signUp("remaining-" + UUID.randomUUID() + "@test.kaaj", "SEEKER");
        setOccupations(seeker, occupationId());
        setOccupations(other, occupationId());
        String removed = applyFor(seeker, job);
        String kept = applyFor(other, job);
        String photo = mvc.perform(multipart("/api/v1/me/profile/photo").file(licence()).session(seeker).with(csrf()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String key = JsonPath.read(photo, "$.photoKey");
        assertThat(files.exists(key)).isTrue();
        mvc.perform(deletion(accountId(seeker), admin, "Duplicate account").with(csrf())).andExpect(status().isNoContent());
        assertThat(files.exists(key)).isFalse();
        mvc.perform(get("/api/v1/employer/applications/" + removed).session(employer)).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/employer/applications/" + kept).session(employer)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/jobs/" + job)).andExpect(status().isOk());
    }

    private String accountId(MockHttpSession session) throws Exception {
        return JsonPath.read(mvc.perform(get("/api/v1/me").session(session)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder deletion(
            String id, MockHttpSession session, String reason) {
        return post("/api/v1/admin/accounts/" + id + "/delete").session(session).contentType(MediaType.APPLICATION_JSON)
                .content(JsonMapper.builder().build().writeValueAsString(Map.of("reason", reason)));
    }

    private String applyFor(MockHttpSession seeker, String job) throws Exception {
        return JsonPath.read(mvc.perform(post("/api/v1/jobs/" + job + "/applications").session(seeker).with(csrf()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void setOccupations(MockHttpSession seeker, String... occupations) throws Exception {
        String body = JsonMapper.builder().build().writeValueAsString(
                Map.of("displayName", "Workshop seeker", "occupationIds", occupations));
        mvc.perform(put("/api/v1/me/profile").session(seeker).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isOk());
    }

    private String publishedJob(MockHttpSession employer, String title) throws Exception {
        return publishedJob(employer, title, occupationId());
    }

    private String publishedJob(MockHttpSession employer, String title, String occupation) throws Exception {
        String body = """
                {"titleBn": "%s", "descriptionBn": "Test post", "occupationId": "%s", "jobType": "FULL_TIME",
                 "shift": "DAY", "hours": "08:00-18:00", "openings": 2, "wageMin": 16000, "wageMax": 20000,
                 "wagePeriod": "MONTH", "latitude": 23.8916, "longitude": 90.4023, "areaName": "Tongi, Gazipur",
                 "minExperienceYears": 1, "skillIds": [], "requiredDocuments": ["DRIVING_PRO_LIGHT"]}
                """.formatted(title, occupation);
        String job = mvc.perform(post("/api/v1/employer/jobs").param("submit", "true").session(employer).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(job, "$.id");
    }

    private MockHttpSession verifiedEmployer() throws Exception {
        MockHttpSession employer = signUp("emp-" + UUID.randomUUID() + "@test.kaaj", "EMPLOYER");
        MockHttpSession admin = signIn("admin@test.kaaj", "Admin@12345");
        mvc.perform(put("/api/v1/employer/profile").session(employer).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"name": "Test Business", "kind": "SME", "address": "Station Road, Tongi, Gazipur",
                         "contactPerson": "Md. Karim", "contactPhone": "01712-345678"}
                        """)).andExpect(status().isOk());
        String profile = mvc.perform(multipart("/api/v1/employer/profile/document").file(licence()).session(employer).with(csrf()))
                .andReturn().getResponse().getContentAsString();
        mvc.perform(post("/api/v1/admin/employers/" + JsonPath.read(profile, "$.id") + "/verification").session(admin)
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isOk());
        return employer;
    }


    private MockHttpSession signIn(String email, String password) throws Exception {
        MockHttpSession session = new MockHttpSession();
        mvc.perform(post("/api/v1/auth/login").session(session).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk());
        return session;
    }

    private String occupationId() throws Exception {
        return occupationId("driver");
    }

    private String occupationId(String query) throws Exception {
        String found = mvc.perform(get("/api/v1/taxonomy/occupations").param("q", query))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(found, "$[0].id");
    }

    private static MockMultipartFile licence() throws IOException {
        BufferedImage image = new BufferedImage(60, 40, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("file", "licence.png", "image/png", out.toByteArray());
    }
}
