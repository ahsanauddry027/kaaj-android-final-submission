# Kaaj – The Job for Android

Kaaj connects job seekers with local employers in Bangladesh. This project contains the Kotlin and Jetpack Compose Android app, the Spring Boot API it calls, PostgreSQL migrations, and the course submission documents.

All ten planned Android features are implemented and merged into GitHub’s `main`. Seekers can maintain a typed or voice profile, verify skills, search, save and apply for jobs. Employers can manage vacancies and rank applicants. Both roles have application chat, and seekers receive in-app updates and Firebase notifications. Admins can permanently delete an employer or job seeker with a recorded reason. The profile-notification build passed 130 backend tests and 41 Android unit tests. The CSE489 report covers the implementation through database migration V247. The AI declaration is signed. The wireframe, ERD and schema diagram are redrawn from the final screens and the migrations through V247. Fresh real-inbox and Google sign-in checks remain on the submission checklist. [Feature tracker and submission checklist](ANDROID_PROJECT_CONTEXT.md)

## Submission files

| Item | Location |
| --- | --- |
| Android Studio project | [android/](android/) |
| Backend and database | [Java source](src/main/java/app/kaaj/), [Flyway migrations](src/main/resources/db/migration/), [Maven build](pom.xml) |
| Installable demo and runnable server | [Android debug APK](artifacts/Kaaj-Android-debug.apk), [backend JAR](artifacts/kaaj-backend.jar) |
| Project report | [PDF](Doc/CSE489_22201027_AhsanHabib_Kaaj-the-job.pdf), [editable Word file](Doc/CSE489_22201027_AhsanHabib_Kaaj-the-job.docx), [original course template](Doc/source-documents/CSExxx_ID_NAME_ApplicationName.doc) |
| Android wireframe | [29 final screens (PDF)](Doc/diagrams/Kaaj_The_Job_Android_Wireframe_One_Page.pdf), [editable diagram](Doc/diagrams/Kaaj_The_Job_Android_Wireframe.drawio), [preview image](Doc/diagrams/Kaaj_The_Job_Android_Wireframe_Preview.png), [Milestone 1 plan](Doc/history/milestone-1-diagrams/Kaaj_The_Job_Android_Wireframe_One_Page.pdf) |
| Database schema | [ERD through V247 (PDF)](Doc/diagrams/Kaaj_The_Job_Database_ERD_One_Page.pdf), [editable ERD](Doc/diagrams/Kaaj_The_Job_Database_ERD.drawio), [Graphviz diagram](Doc/diagrams/Kaaj_Schema_As_Built.pdf), [zoomable SVG](Doc/diagrams/Kaaj_Schema_As_Built.svg), [Graphviz source](Doc/diagrams/Kaaj_Schema_As_Built.dot), [Milestone 1 ERD](Doc/history/milestone-1-diagrams/Kaaj_The_Job_Database_ERD_One_Page.pdf) |
| AI use | [Final declaration](Doc/AI_Declaration.txt), [prompt index](Doc/AI_Prompts.md), [source materials](Doc/source-documents/) |
| Final presentation | [Watch the final Kaaj Android presentation on YouTube](https://youtu.be/MoOhaHje3rc) |
| Milestone 2 presentation | [Earlier milestone video](https://www.youtube.com/watch?v=6SqOW-trlwc) |

## Run the demo on Windows

Setting up a second PC and a USB phone? Follow the [new-machine setup guide (PDF)](Doc/Guides/Kaaj-New-PC-USB-Setup.pdf) for the private files to transfer, Android Studio setup and live connection checks. The last page contains the [copy-ready Codex prompt](Doc/Guides/Kaaj-New-PC-Codex-Prompt.txt).

Install JDK 25 and use either Docker with Compose or PostgreSQL 18. For the Android build, install Android Studio with Android SDK Platform 37. The packaged debug APK runs on Android 8.0 (API 26) or newer.

1. Open PowerShell in this folder. For a new setup, run `if (!(Test-Path .env)) { Copy-Item .env.example .env }` and choose local database and admin passwords. Compose uses `DB_USER=kaaj` and `DB_NAME=kaaj`. Both Compose and the backend read `DB_PORT` from your existing configuration. The template suggests host port `5435`.
2. Run `docker compose up -d` and wait for `docker compose exec db pg_isready -U kaaj` to report that PostgreSQL is accepting connections. For an existing PostgreSQL installation, create an empty database and set the host, port, user, password and database name in `.env`.
3. From this folder, run `java -jar artifacts/kaaj-backend.jar --spring.profiles.active=dev`. Flyway creates the schema and loads demo users and jobs. A request to `http://localhost:1027/api/v1/auth/csrf` returns HTTP 204 when the API is ready.
4. Open **android/** in Android Studio and run the app on an emulator, or install the packaged APK with `adb install -r artifacts/Kaaj-Android-debug.apk`. The emulator’s default server address is `http://10.0.2.2:1027`. For a USB-connected phone, run `adb -d reverse tcp:1027 tcp:1027` and set the server address on the sign-in screen to `http://127.0.0.1:1027`.
5. Sign in as `rahim@demo.kaaj` (seeker) or `karim@demo.kaaj` (employer). Both development accounts use `Kaaj@12345`. The administrator signs in with the credentials configured in `.env`.

On the Android 17 emulator, run `adb -e reverse tcp:1027 tcp:1027` and set the app’s server address to `http://127.0.0.1:1027`. This was the connection used for the certificate demo.

### Admin account deletion

Sign in as an administrator, open **Manage accounts**, and search by email or profile name. Choose **Delete account**, check the email and the consequences shown, enter a reason (1–500 characters) and confirm. You can also find accounts without a completed profile by email.

- **Employer.** Deleting the account removes all its vacancies in every status. Applications to those vacancies, their timelines and chats, and bookmarks for those vacancies are also removed.
- **Job seeker.** Deleting the account removes the seeker’s profile, applications, associated timelines and chats, saved jobs, certificates, voice profile and device registrations. Other applicants keep their applications to the same job.
- **Audit.** PostgreSQL records the administrator, target account ID, role, reason and timestamp. If the audit write fails, the deletion rolls back. A deleted account’s existing sessions expire on the next request.

### Bilingual demo data

Start the database and let the packaged backend finish starting in `dev` mode once. Then run this command in a second PowerShell window from the repository root.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\seed-demo.ps1
```

This adds 22 fictional vacancies for Karim Transport, each with a Bangla and English title and description. **20 appear in Find jobs**, each in a different occupation. Karim can also open one paused post and one draft. Try the canteen cook in Khulna, the electrician in Narayanganj or the remote booking software developer. The published posts cover all four shifts, full-time, part-time and daily work, on-site and remote work, and monthly, weekly, daily, hourly and piece-rate pay.

| Sign in as | Where to look | Example |
| --- | --- | --- |
| Any seeker | **Find jobs** | Search for **টঙ্গী ডিপোর পিকআপ চালক** or **Tongi depot pickup driver**. Try **Night** for the Tejgaon guard or **Part-time** and **Flexible** for the remote booking assistant. |
| `rahim@demo.kaaj` | **Applications → Tongi depot pickup driver → Message employer** | A shortlist decision and a two-message conversation in Bangla and English. The pickup vacancy also appears in **Saved**. |
| `sumi@demo.kaaj` | **Applications → Updates** | Open the remote booking assistant interview to see its scheduled time and location. |
| `karim@demo.kaaj` | **My jobs → Tongi depot pickup driver → Applicants** | Compare Rahim and Jamal, then open the conversation with Rahim. |

For vacancies alone, append `-JobsOnly` to the command. If you loaded the original eight vacancies, the same command adds the 14 new ones. You can add the applications and conversations later by running it again without that flag. The full run adds three applications, eight timeline events, three bookmarks and four chat messages. Rerunning keeps existing job edits, decisions and chat history. Published demo posts follow the usual expiry rules. The loader writes directly to PostgreSQL in one transaction. The examples appear in **Updates** without sending push notifications.

For a standalone PostgreSQL development database, the equivalent command is `psql -X -U kaaj -d kaaj -f demo/bilingual.sql`. Add `-v activity=false` before `-f` for vacancies alone. [PowerShell loader](seed-demo.ps1) · [Editable sample records](demo/bilingual.sql)

### Voice profile

1. On the Windows x64 PC that runs the backend, open PowerShell in the repository root and run the setup once. It verifies and installs the speech recognizer and two models in `data/voice-tools/` (about 643 MB of downloads). Other phones using the same backend only need the app and microphone permission.

   ```powershell
   powershell -NoProfile -ExecutionPolicy Bypass -File .\configure-voice.ps1
   ```

2. As a seeker, open **Profile → Voice profile**, select the language you will speak and tap **Record introduction**. Allow microphone access. Try “I am a pickup driver. I want the day shift. My minimum monthly salary is twenty thousand taka.” Tap **Stop recording**, or let the 30 seconds finish.
3. Review the transcript, occupation, shift and monthly minimum. Change the fields directly, or edit the words and tap **Suggest filters from text**. Tap **Save and find jobs**. The English example finds the seeded **Pickup driver** vacancy.
4. Reopen **Profile → Voice profile** to play your saved introduction or record a replacement. The previous clip is replaced when you save. If you skip the microphone or the recognizer is unavailable, type your introduction or choose the filters manually.

The Android app sends the recording to the Kaaj backend. Whisper runs locally there, and the server uses the existing occupation dictionary and search filters. Only the seeker can retrieve the saved clip. English and Bangla use separate speech models. [whisper.cpp](https://github.com/ggml-org/whisper.cpp) · [English transcription model](https://huggingface.co/ggerganov/whisper.cpp) · [Bangla transcription model](https://huggingface.co/SayedShaun/bengali-whisper-medium-ggml)

### Skill certificates

1. Sign in as a seeker and open **Profile → Manage certificates**. Select a skill, take a photo or choose one from the gallery, and tap **Submit for review**.
2. Sign in as an administrator and open **Review skill certificates**. Open a pending certificate to inspect its photo. Approve it or enter a reason and reject it.
3. Return to the seeker’s certificate list to see the decision. A rejected submission keeps its reason when the seeker submits a new image. Approved skills appear on the seeker’s profile and on their applicant detail page for the hiring employer.

The server deletes the supporting image after review and retains the skill, status and review history. [Certificate schema, V242](src/main/resources/db/migration/V242__skill_certificates.sql)

### Jobs for you

Sign in as `rahim@demo.kaaj` and open **Find jobs → Jobs for you**. The demo profile lists driving as a preferred occupation, so **Pickup driver** appears with the matching occupation on its card. To try another match, change the occupation to **Delivery rider** in **Profile**, save, and reopen the feed. With an empty occupation list, the feed offers **Edit occupations**.

### Application chat

1. As `rahim@demo.kaaj`, open **Applications → Pickup driver → Message employer** and send a question.
2. As `karim@demo.kaaj`, open **My jobs**, select the pickup-driver vacancy, open its applicants, and select Rahim. Tap **Message applicant**, read his question and reply.
3. Back in Rahim’s chat, tap **Refresh** to see the reply. Reopening either screen loads the stored conversation. Scroll up for older messages. Both accounts can use English or Bangla. Withdrawing the application closes chat access for both participants.

### Application updates

Both profile pages have a notification bell. A red star appears when there are unread updates. The employer’s **My business** bell shows who applied to their vacancies. The seeker’s **Profile** bell opens the same decision history as **Applications → Updates**. Tap an entry to open the applicant or application. Viewing entries marks them read for that account across devices. The bell refreshes when you return to the profile and every ten seconds while it is open. Android push permission is optional for these in-app updates.

Sign in as `rahim@demo.kaaj` and open **Applications → Updates**. The demo includes a shortlist decision for **Pickup driver**. As `karim@demo.kaaj`, schedule an interview for Rahim. Back in Rahim’s Updates screen, tap **Refresh** and open the interview entry to see its time and place. Each seeker sees decisions on their own applications.

### Firebase push notifications

For a second Windows PC and one USB phone, follow pages 10–12 of the [setup guide](Doc/Guides/Kaaj-New-PC-USB-Setup.pdf). The example keeps the seeker on the phone and schedules a demo interview from PowerShell so you can verify receipt and tap the notification.

1. Open the [Firebase console](https://console.firebase.google.com/). Create or select a project. Under **Project settings → General → Your apps**, add an Android app with package name `app.kaaj.android`. Download `google-services.json` into `android/app/` and sync Gradle in Android Studio. Building from source uses this file. The packaged APK already includes this submission’s Android Firebase configuration.
2. In the same Firebase project, open **Project settings → Cloud Messaging** and check that **Firebase Cloud Messaging API (V1)** is enabled. Under **Project settings → Service accounts → Firebase Admin SDK**, choose **Generate new private key**. Save the downloaded JSON outside the repository, for example under `C:\Users\YOUR_NAME\kaaj-keys\firebase-admin.json`. This file belongs on the backend computer. [Firebase setup](https://firebase.google.com/docs/admin/setup)
3. In the project root’s local `.env`, set the following two entries. Copy the **Project ID** from Firebase **Project settings → General**. Use forward slashes in the credential path and restart the backend after saving.

   ```dotenv
   FIREBASE_PROJECT_ID=your-project-id
   GOOGLE_APPLICATION_CREDENTIALS=C:/Users/YOUR_NAME/kaaj-keys/firebase-admin.json
   ```

4. Use a phone with Google Play services or an Android Studio emulator with a Google Play image. Sign in as a seeker, open **Applications → Updates → Enable push notifications** and grant the Android notification permission when prompted. Press Home to leave Kaaj running in the background.
5. On a second device or session, sign in as the employer and schedule an interview on that seeker’s application. Tap **Interview** in the seeker’s notification shade to open the job, time and venue. Shortlisting, hiring and rejection also trigger alerts. Use **Turn off push notifications** in Updates to unregister that device. The in-app Updates list works independently of Firebase.

### Email verification

For new registrations, run `.\configure-gmail.ps1` and supply the Gmail sender address and its app password. The helper also sets the email-code secret. Restart the backend after configuring mail. The seeded demo accounts work without a mail sender. For Google sign-in, use `.\configure-google.ps1` to select the Web OAuth client credentials and register the Android package and signing certificate with the same Google project. See the [Android setup record](Doc/history/Kaaj-Android-Google-Sign-In-Report.md).

### Build from source

From the project root, run `.\mvnw.cmd package`. From `android/`, run `.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest`. Docker enables the 36 backend tests that use Testcontainers. Without Docker they are skipped. The [Android project notes](android/README.md) map screens to API endpoints.

## Verification

The packaged backend started on an empty PostgreSQL 18 database, applied migrations through V241, and loaded the demo data. A signed-in seeker updated a profile, uploaded and retrieved a photo, paged through different jobs, saved and removed a job, applied twice with the same request key, and withdrew. The two apply responses returned the same application ID, and the timeline then showed the withdrawal.

On 9 December 2026, all 33 Android unit tests and 115 backend tests passed with Docker enabled. The Android 17 emulator exercised CameraX capture, gallery upload, admin review, seeker decision history and verified skills on the employer’s applicant screen against PostgreSQL 18 with migration V242.

The Jobs for you build passed all 35 Android unit tests and 116 backend tests. On the Android 17 emulator, changing the profile occupation from driver to delivery rider changed the suggested vacancy and its reason. The same run verified the Bangla reason, saving and removing a match, opening job details, and the empty states for missing preferences and unavailable vacancies. After publishing additional matching jobs, the seeker refreshed the feed and loaded a second page. The API used PostgreSQL 18 in Docker.

The application updates build passed 36 Android unit tests and 117 backend tests. On an Android 17 emulator connected to PostgreSQL 18 through the packaged backend, a seeker refreshed the list, opened the interview time and place, and saw translated decisions in Bangla. Signing in as a different seeker showed an empty feed. The live API also returned all four employer decisions across two applications.

The Firebase build passed 37 Android unit tests and 122 backend tests. On an Android 17 Google Play emulator, the seeker granted permission and registered a real device token against PostgreSQL 18 in Docker (migration V243). An interview arrived through Firebase while Kaaj was in the background. A hiring decision arrived after Android had stopped the app process. Tapping each notification opened the matching application. Turning push off removed the registration from PostgreSQL. A second seeker received a shortlist for their own job and a rejection. Signing out cleared the outstanding rejection alert and unregistered that device.

The basic chat build passed 38 Android unit tests and 123 backend tests. On the Android 17 emulator, Rahim sent a question from his application and Karim replied from his applicant list. Refreshing and reopening the thread showed the saved messages, including Bangla text. A second applicant for the same vacancy had an empty conversation. When the test database was restarted, the saved history survived and retrying the pending message added it once. The server tests also verified that unrelated accounts cannot read or send messages in the thread.

The voice profile build passed 39 Android unit tests and 126 backend tests with Docker enabled. On Android 17, a recorded introduction produced **Driver**, **Day** and **৳20,000** and found the seeded pickup-driver vacancy. Reopening the profile played the stored audio. Saving a replacement with corrected Bangla text found the delivery-rider job. The previous clip then returned HTTP 404. The packaged backend also recognized the driver occupation in a Bangla recording. A natural Bangla sample produced a Bengali-script transcript with some word errors. The emulator accepted typed preferences after microphone permission was denied. [Voice demo](#voice-profile) · [Bangla speech test source](https://huggingface.co/datasets/google/fleurs)

The bilingual demo loader was tested separately on PostgreSQL 18 in Docker through the packaged API. On a fresh database, the jobs-only run added 22 posts. On a database with the original eight, the expanded loader added 14. The packaged API returned all 20 published sample vacancies across search pages and all 22 to the employer. A full run then added the applications, bookmarks and conversations. Bangla and English searches, shift and wage filtering, ranked applicants, interview details, Updates and both sides of chat returned the expected records. Repeating the load preserved a manually edited vacancy, a withdrawn application and a removed bookmark. An interrupted transaction left zero partial posts.

The account deletion build passed 129 backend tests with Docker and 40 Android unit tests. On an Android 17 emulator connected to an isolated PostgreSQL 18 database upgraded from V245, an admin cancelled a deletion, then removed a test employer in English. All 28 vacancies, six applications and four chat messages were removed. A second check removed a seeker in Bangla and preserved a second applicant on the same vacancy. An induced audit-write failure rolled back the deletion. [Admin walkthrough](#admin-account-deletion)

## Final presentation

[Watch Ahsan Habib’s CSE489 final presentation](https://youtu.be/MoOhaHje3rc).

| Time | Demonstration |
| --- | --- |
| 0:00–1:00 | Introduce the problem, the roles and the registration and login flow. |
| 1:00–3:30 | As a seeker, record a voice introduction, review the filters and open the matching pickup-driver vacancy. Show the stored recording, then open a saved application and its chat. |
| 3:30–5:15 | As the employer, open the ranked applicants and update an applicant. Return to the seeker’s timeline to show the status and Withdraw on an eligible application. |
| 5:15–7:15 | Follow a request from a Compose screen through Retrofit to a Spring controller and a PostgreSQL table. Show the wireframe and schema. |
| 7:15–9:00 | Explain image resizing, retry-safe apply and the cursor paging test. Close with the next feature you would build. |

The [editable CSE489 report](Doc/CSE489_22201027_AhsanHabib_Kaaj-the-job.docx) and [submission PDF](Doc/CSE489_22201027_AhsanHabib_Kaaj-the-job.pdf) cover the Android features, backend services and verification results. The signed [AI declaration](Doc/AI_Declaration.txt) and the [prompt record](Doc/AI_Prompts.md) describe how AI was used.

The course deadline is **12 December 2026 at 11:59 p.m. Bangladesh time**. The course requires a public GitHub repository or access for `rahman9909`, the final video, and the reviewed AI declaration.
