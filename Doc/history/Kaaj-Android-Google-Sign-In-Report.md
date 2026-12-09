# Kaaj Android — Google sign-in setup and test report

**Final submission update.** This test used the earlier APK. The final build includes all ten planned Android features. A fresh Google sign-in and a verification code delivered to a real inbox are still on its acceptance checklist. The bilingual demo uses the built-in development accounts. [Current Android tracker](../../ANDROID_PROJECT_CONTEXT.md) · [Bilingual demo guide](../../README.md#bilingual-demo-data)

**Test date:** 8 December 2026 · **Device:** OPPO Reno5 (CPH2159) · **Result:** Passed for the Employer role.

The missing **Continue with Google** button came from the APK installed on the phone. That build had the correct package name but lacked the native Google sign-in code. After replacing it with the verified APK from Downloads, we completed the Employer registration flow, signed out, and signed back in through Google. The second session opened **Dashboard**, **My jobs**, and **My business**. The phone was left signed in at the end of the test.

## What ran where

| Component | Configuration used in the test |
| --- | --- |
| Windows backend | Team checkout at `C:\Users\UseR\Desktop\Kaaj the Job\Kaaj`. Branch `feat/gmail-verification-google-signin` at `f95732f`, the PR #8 branch. Its code is identical to `c671572`, the merge of PR #8 on `main`. |
| Java and Spring Boot | JDK 25. The running Spring Boot process used JDK 25.0.5.0.3, the `dev` profile and port `8081`. |
| Database | Docker Desktop and Docker Compose. PostgreSQL service `db`, container `kaaj-db-1`, existing volume `kaaj_dbdata`, laptop port `5433` mapped to container port `5432`. |
| Android app | `C:\Users\UseR\Downloads\Kaaj-Android-debug.apk`, package `app.kaaj.android`. Android SDK Platform Tools provided ADB. Build Tools `36.0.0` provided `aapt` and `apksigner`. |
| Phone connection | USB debugging authorized. Kaaj’s saved **Server address** was `http://127.0.0.1:8081`. ADB reverse connected that phone port to laptop port `8081`. |
| Google OAuth | Project `agile-earth-512004-f6`. The backend used the **Web** OAuth client as the expected token audience. The Android client belongs to the same project and identifies the package and signing certificate. |

The team backend and standalone Android source are separate checkouts. The standalone checkout found on this laptop was `Kaaj-Submissions\kaaj-android` at `7eedf64`. The supplied APK is byte-identical to `android\app\build\outputs\apk\debug\app-debug.apk` in that checkout. It was built at 00:24 on 8 December from uncommitted changes on top of `7eedf64`. Those changes were later committed as `df60be8` on branch `feat/gmail-verification-google-signin`. [Team backend PR #8](https://github.com/Aliimran402/Kaaj/pull/8) · [Standalone Android repository found on the laptop](https://github.com/ahsanauddry027/kaaj-the-job-android-50-percent)

## What we did and what the checks showed

### 1. Prepared the backend and preserved the existing database

We located the team checkout, verified its branch and working tree, and fetched `origin/main` to confirm the local revision. The checkout already contained PR #8. We kept existing local work and made no GitHub changes.

During the initial laptop setup, we checked JDK 25 and Docker Desktop, started Docker, and confirmed that the team container used the expected volume and database credentials. PostgreSQL reported that it was accepting connections. Spring Boot applied the two pending Flyway migrations, `V240__saved_job_and_search.sql` and `V250__job_application.sql`, against that existing database. The physical-phone test later reused the healthy backend and database.

The initial setup used the team’s `configure-google.ps1` helper to import the Web client into the Git-ignored backend `.env`. The helper’s two imported values matched the Web JSON. Existing database and Gmail settings were preserved. For the phone test, we privately checked that the two downloaded JSON files represented a Web client and an Android installed-app client in the expected project. A live mobile challenge returned the Web client ID and a nonce. No further configuration change or backend restart was needed.

### 2. Connected the physical phone over USB

The first `adb devices -l` returned an empty list. Windows subsequently detected the OPPO Reno5 and its ADB interface. On recheck, ADB reported the physical device as `device`, meaning it was authorized. We used its serial number for subsequent commands.

We ran `adb reverse tcp:8081 tcp:8081` for that phone and confirmed the mapping with `reverse --list`. From the **phone**, a request to `http://127.0.0.1:8081/api/v1/auth/csrf` returned **HTTP 204**. This proved the request had crossed USB and reached Spring Boot. The phone and laptop can use different Wi-Fi networks with this setup. Google’s account chooser still needs access to Google.

The earlier emulator check used `http://10.0.2.2:8081`, Android Emulator’s address for the host computer. The native app on the **physical phone** uses `http://127.0.0.1:8081` with the USB reverse mapping. The web frontend on port `5173` is only needed when testing the browser flow.

### 3. Found why the button was missing and replaced the APK

| Check | Old phone installation | APK used for the successful test |
| --- | --- | --- |
| Package | `app.kaaj.android` | `app.kaaj.android` |
| Signing certificate SHA-1 | `F2:D9:9B:80:00:A8:92:9D:73:DC:72:C9:68:DD:2C:A9:D9:DF:85:F9` | `F1:D9:48:87:40:A7:1F:35:C1:B1:16:5A:E4:82:F6:29:C3:8F:81:26` |
| Native Google sign-in | APK inspection found no Google ID credential integration or Kaaj mobile Google challenge/token calls. The sign-in screen lacked the button. | APK inspection found the Google credential integration and both Kaaj endpoint calls. The installed app displayed **Continue with Google**. |

Initially, the requested APK was absent from the Downloads folders we checked. On the later check, it was available as `Downloads\Kaaj-Android-debug.apk`. We verified its debug flag, package, certificate and Google integration before installing it.

The first attempt used `adb install -r` to preserve the installed app’s data. Android returned `INSTALL_FAILED_UPDATE_INCOMPATIBLE` because the signing certificates differed. We asked for approval, uninstalled only `app.kaaj.android` from the OPPO, and installed the verified APK. This cleared the old app’s phone-local settings and session. The laptop database and backend credentials were preserved.

The downloaded file’s **SHA-256** was `4F10C7116964B2736E9D8DB9F172E7E5B18B4063A63FD7AF20765E55D07719F2`. We verified that the installed APK had the same file hash, restored the USB server address in Kaaj, and read it back. The **SHA-256** identifies this exact APK file. The **certificate SHA-1** is the value used with the Android package name in Google OAuth configuration.

### 4. Tested Employer sign-up, sign-out and repeat sign-in

| Step | Action | Observed result |
| --- | --- | --- |
| 1 | Opened the replacement app with the saved USB server address. | Kaaj reached the sign-in screen and displayed **Continue with Google**. |
| 2 | Opened **Create account**, selected **Hire workers** for Employer, and tapped **Continue with Google**. | Google account selection opened. You completed the account selection and any consent privately on the phone. |
| 3 | Checked the app after you returned. | Kaaj opened the Employer home screen. The account section also showed **Employer**. |
| 4 | Tapped **Sign out**. | Kaaj returned to **Sign in to Kaaj**, with **Continue with Google** visible again. |
| 5 | Started Google sign-in from the login screen and asked you to choose the same account. | Kaaj returned to **Dashboard**, **My jobs**, and **My business**. The existing Employer role carried through the new session. |

This run verified the Employer path on the physical phone. The Job seeker path and release or Play Store builds were outside this test. We verified the user-visible account and role at both logins. We did not query personal account records to determine whether the first attempt created a new database row or linked an existing one.

## How native Google sign-in works in this version

1. The phone contacts the laptop backend through the configured server address. The Android app starts Google sign-in with `POST /api/v1/auth/google/challenge`. Spring returns the public Web client ID and a one-time nonce, a challenge value tied to the current session. The backend gives it a five-minute lifetime.
2. The app uses Android Credential Manager to request a Google ID token. You choose the Google account on the phone. The Web client ID identifies the backend that should accept the token. The Android package and signing certificate identify the app to Google.
3. The app submits the ID token to `POST /api/v1/auth/google/token`, with the chosen role when registering. Spring checks Google’s signature, issuer, audience, expiry and session nonce. It also requires Google to report the email address as verified.
4. Kaaj resolves or creates the user under its account-linking rules, establishes a Spring Security session and returns the Kaaj role. On a later login, a linked account uses its saved role.

**Does Google sign-in need a Kaaj verification code?** No. The successful Google flow used Google’s verified identity and the resulting Kaaj session. Kaaj’s emailed code is part of its email-and-password registration flow. Google can still request its own two-step verification during account selection.

The endpoint sequence and validation rules come from the backend source. The live test verified the challenge response, the Google chooser, both Employer sessions and the intervening sign-out. [AuthController.java](Kaaj/src/main/java/app/kaaj/identity/internal/AuthController.java) · [GoogleMobileTokens.java](Kaaj/src/main/java/app/kaaj/identity/internal/GoogleMobileTokens.java) · [AuthService.java](Kaaj/src/main/java/app/kaaj/identity/internal/AuthService.java) · [SessionSignIn.java](Kaaj/src/main/java/app/kaaj/identity/internal/SessionSignIn.java)

## PowerShell commands for next time

### Start the backend after a laptop restart

Run these in one PowerShell window and leave it open. If Kaaj is already serving the mobile API on port `8081`, proceed directly to reconnecting the phone.

```powershell
Set-Location "$env:USERPROFILE\Desktop\Kaaj the Job\Kaaj"
docker desktop start
docker compose up -d db
docker compose exec -T db pg_isready -U kaaj -d kaaj
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:SERVER_PORT = '8081'
.\mvnw.cmd spring-boot:run
```

### Reconnect the phone and check the connection

Use a second PowerShell window. Unlock the OPPO and approve USB debugging on the phone if prompted. The commands below select the single physical USB device automatically. If multiple USB devices are connected, assign the OPPO’s serial from the first command to `$serial`.

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb devices -l
$serial = (& $adb -d get-serialno).Trim()
& $adb -s $serial reverse tcp:8081 tcp:8081
& $adb -s $serial reverse --list
```

Look for `tcp:8081 tcp:8081` and keep Kaaj’s **Server address** at `http://127.0.0.1:8081`. If the backend is deliberately running on laptop port `1027`, use `& $adb -s $serial reverse tcp:8081 tcp:1027`. The phone-side address stays the same.

To check the complete USB route from PowerShell, run the following with the same `$adb` and `$serial`. The expected first line is `HTTP/1.1 204`.

```powershell
& $adb -s $serial shell "(printf 'GET /api/v1/auth/csrf HTTP/1.0\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n'; sleep 2) | toybox nc -w 4 127.0.0.1 8081" |
    Select-Object -First 1
```

### Verify a replacement APK before installing it

Routine reconnects reuse the installed app. For a future replacement, use the following commands to inspect the file. Compare the package and certificate with the successful build recorded above. A rebuilt APK can have a different file hash even when the same key signs it.

```powershell
$apk = "$env:USERPROFILE\Downloads\Kaaj-Android-debug.apk"
$buildTools = "$env:LOCALAPPDATA\Android\Sdk\build-tools\36.0.0"
& "$buildTools\aapt.exe" dump badging $apk | Select-String "^package:|^application-debuggable"
& "$buildTools\apksigner.bat" verify --print-certs $apk | Select-String "certificate SHA-1 digest"
Get-FileHash -Algorithm SHA256 -LiteralPath $apk
```

After verifying the artifact, the update command is `& $adb -s $serial install -r $apk`. If Android reports a signing conflict again, replacing the installation requires a decision about losing its phone-local data.

## Troubleshooting by symptom

| Symptom | What to check |
| --- | --- |
| ADB lists no phone or says `unauthorized` | Unlock the phone, use a data-capable USB cable, enable USB debugging, and approve the laptop if prompted. Re-run `adb devices -l` and wait for `device`. |
| Kaaj opens but says it cannot reach the server | Confirm Spring’s actual port, check `reverse --list`, and run the phone-originated HTTP check above. Then check the address saved **inside Kaaj**. Reinstalling cleared that setting during this test. |
| The phone probe returns no status | A first probe produced no readable HTTP status on this OPPO. The command above kept the input open briefly and returned **204** on the same USB mapping. |
| Login works by email but there is no Google button | Check which APK is installed. The old APK had the same package name as the new one. Reconfiguring OAuth on the backend cannot add a missing control to that build. |
| Google’s chooser opens but reports a client configuration error | Compare the installed APK’s certificate SHA-1 and package with the Android OAuth client in project `agile-earth-512004-f6`. Check that the backend’s challenge returns the Web client ID from that project. This laptop’s debug key (`%USERPROFILE%\.android\debug.keystore`) has the working SHA-1 `F1:D9:48:87…`, so its debug builds match. A build signed with any other key, such as the old `F2:D9:9B…` installation, needs its own Android client registration. |
| Google completes account selection but Kaaj returns to login | Check whether the mobile challenge and token exchange succeeded, whether the session cookie was retained, and whether a first-time user selected a role. Use HTTP status or the app’s error message for diagnosis. Keep tokens, cookies, email addresses and credential values out of shared logs. |

At the last check, PostgreSQL and the `dev` backend were healthy, the USB mapping was active, and the verified APK had an authenticated Employer session. The setup did not require a new APK build, a Google Cloud change, or a GitHub push.
