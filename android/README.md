# Kaaj Android app (Kotlin + Jetpack Compose)

The Kotlin Android client calls the Spring Boot API in this repository. Follow the [project setup guide](../README.md#run-the-demo-on-windows) to configure PostgreSQL and start the API on port 1027.

The Android app implements all ten features in the submission tracker. The packaged build passed 41 Android unit tests, and its Spring Boot backend passed 130 tests. [Current feature and verification tracker](../ANDROID_PROJECT_CONTEXT.md)

| | |
|---|---|
| Language / UI | Kotlin 2.4, Jetpack Compose, Material 3 |
| Build | Android Gradle Plugin 9.4.1 (built-in Kotlin), Gradle 9.6.0, compileSdk 37, minSdk 26 |
| Network | Retrofit 3 + OkHttp 4 + kotlinx.serialization, session cookie + CSRF header |
| Map | osmdroid (OpenStreetMap, free, no API key) |
| Tests | JUnit 4 + OkHttp MockWebServer (`app/src/test`) |

## Run it

1. **Start the backend** from the project root (the folder above this one):
   `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"`
   The dev profile loads the demo data: employers karim@demo.kaaj and tongigarments@demo.kaaj, job seekers
   rahim@demo.kaaj, sumi@demo.kaaj and jamal@demo.kaaj (password `Kaaj@12345` for all), and the admin
   account configured in `.env`. Debug builds list them on the sign-in screen. Tap one to fill the form.
2. **Open the repository’s `android` folder** in Android Studio. Select a full JDK 25 under Settings → Build Tools → Gradle → Gradle JDK. For command-line builds, point `JAVA_HOME` at the JDK. It must include `bin/jlink` (`jlink.exe` on Windows).
   Install Android SDK Platform 37 and let Android Studio set the SDK path in the local `local.properties` file.
3. **Run** on an emulator. The emulator reaches your computer at `http://10.0.2.2:1027`, which is the default.
4. **On a real phone** (same Wi-Fi as the computer): find the computer's IP with `ipconfig`
   (for example `192.168.0.105`), then in the app tap the server address under the sign-in card
   (or Settings → Server address) and enter `http://192.168.0.105:1027`. Allow Java through
   Windows Firewall the first time. Debug builds allow plain HTTP for this.

Run the unit tests: `.\gradlew.bat test` (or right-click `app/src/test` → Run tests).

### Try the bilingual vacancies

After the backend starts in `dev` mode, run `powershell -NoProfile -ExecutionPolicy Bypass -File .\seed-demo.ps1` from the repository root. Open **Find jobs** and search for **টঙ্গী ডিপোর পিকআপ চালক** or **Tongi depot pickup driver**. As Rahim, open that application to read the shortlist and chat. As Sumi, open the remote booking assistant interview in **Updates**. Use Settings to switch the app language. [Options and demo accounts](../README.md#bilingual-demo-data)

## What's in it

| Screen | Who | Backend |
|---|---|---|
| Sign in / Create account | everyone | `POST /api/v1/auth/register` sends the email code, `POST /api/v1/auth/verify-email` confirms it, `POST /api/v1/auth/login` signs in. [Gmail setup](../README.md#email-verification) |
| Dashboard | employer | `/employer/profile`, `/employer/jobs/summary`, `/employer/jobs` |
| My business (profile, map pin, document by camera/photo/PDF, verification status) | employer | `/employer/profile`, `/employer/profile/document`, `/employer/profile/submit` |
| Post a job (4 steps) / Edit | employer | `POST /employer/jobs` (Idempotency-Key), `PUT /employer/jobs/{id}` |
| My jobs (filters, search, actions) / Job details | employer | `/employer/jobs`, `PATCH /employer/jobs/{id}`, `DELETE /employer/jobs/{id}` |
| Verification queue / Employer review (document preview, approve/reject) | admin | `/admin/employers`, `/admin/employers/{id}/verification`, `/files/{key}` |
| Manage accounts (search by email or name, confirm permanent deletion with a reason) | admin | `GET /admin/accounts`, `POST /admin/accounts/{id}/delete` |
| Applicants (ranked by match, with reasons and gaps) / Applicant (shortlist, interview, hire, not selected) | employer | `/employer/jobs/{id}/applicants`, `/employer/applications/{id}`, `/employer/applications/{id}/status` |
| Find jobs (keyword, near me, category, type, shift, wage, sort) | job seeker | `GET /jobs` with server cursors and Android Paging 3 |
| Jobs for you (open vacancies matching saved occupations, with a reason on each card) | job seeker | `GET /me/jobs-for-you` with a forward cursor |
| Job page with Save, one-click Apply and Withdraw | job seeker | `GET /jobs/{id}`, `PUT/DELETE /me/saved-jobs/{id}`, `POST /jobs/{id}/applications` (Idempotency-Key) |
| Application chat (send, refresh and read history from the application or applicant detail) | job seeker and hiring employer | `GET/POST /applications/{id}/messages` with cursor paging and a retry key for each send. [Demo](../README.md#application-chat) |
| Saved jobs | job seeker | `GET /me/saved-jobs` |
| My applications / Application (timeline, withdraw) | job seeker | `GET /me/applications`, `GET /me/applications/{id}`, `POST /me/applications/{id}/withdraw` |
| Updates and profile bell (decisions for seekers, new applicants for employers, newest first, tap to open; a red star marks unread entries) | job seeker and employer | `GET /notifications?cursor=&size=`, `GET /notifications/unread`, `POST /notifications/seen` |
| Enable or turn off device notifications under Applications → Updates. Tap an alert to open the application. | job seeker | `PUT/DELETE /me/push-devices/{id}`. [Firebase setup and demo](../README.md#firebase-push-notifications) |
| My profile (occupations, skills, licences, home area and map pin, wage, shifts, resized profile photo, completeness meter) | job seeker | `GET/PUT /me/profile`, `POST /me/profile/photo` |
| Voice profile (record, review preferences, filter jobs, replay or replace) | job seeker | `GET/POST /me/voice-profile`, `POST /me/voice-profile/transcribe`, `POST /me/voice-profile/suggestions`, `GET /files/{key}`. [Setup and demo](../README.md#voice-profile) |
| Skill certificates (CameraX or gallery, skill selection, review history) | job seeker | `GET/POST /me/certificates` |
| Certificate review (photo preview, approval or rejection with reason) | admin | `GET /admin/certificates`, `POST /admin/certificates/{id}/review`, `GET /files/{key}` |
| Settings (language, server address, sign out) | everyone | `POST /auth/logout` |

## Code map

```
app/src/main/java/app/kaaj/android/
├── KaajApp.kt, MainActivity.kt      app start, OpenStreetMap setup, Compose entry
├── data/
│   ├── model/Models.kt              JSON records (matching the server response types)
│   ├── net/                         Retrofit API, cookie jar, CSRF / language / server interceptors, errors
│   ├── Repositories.kt              one class per backend area
│   ├── AppContainer.kt              settings, language, session, hand-written dependency container
│   └── DocumentFiles.kt             reads, rotates and shrinks picked documents (≤ 3 MB)
├── domain/                          plain Kotlin rules, unit-tested: Format, Validation, ProfileForm, JobForm, SeekerForm
└── ui/                              Compose screens + ViewModels, one folder per area
    ├── auth/  employer/  jobs/  applicants/  admin/  seeker/  settings/
    ├── voice/  certificates/  chat/
    ├── common/                      shared widgets: cards, chips, map picker, document picker, labels, notification bell and inbox
    └── nav/Routes.kt                type-safe Navigation Compose routes
```

### How sign-in works on a phone

The backend uses a session cookie (`JSESSIONID`) and Spring Security's CSRF protection, like a browser.
`KaajCookieJar` keeps both cookies (saved in SharedPreferences so you stay signed in), and
`CsrfInterceptor` copies the `XSRF-TOKEN` cookie into the `X-XSRF-TOKEN` header on every
POST/PUT/PATCH/DELETE. It fetches one from `GET /api/v1/auth/csrf` first if needed and retries once
after a 403. A 401 on a normal request takes you back to the sign-in screen.

Icons in `res/drawable/ic_*.xml` are Google's Material icons (Apache License 2.0).
