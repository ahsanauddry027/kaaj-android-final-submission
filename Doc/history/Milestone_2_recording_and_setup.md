# Milestone 2, step by step: run it, record it, put it on GitHub

**Final submission update.** All ten Android features are implemented. Use the final repository’s packaged APK, backend JAR and bilingual demo accounts for the presentation. The dates and recording instructions below belong to Milestone 2. [Current Android tracker](../../ANDROID_PROJECT_CONTEXT.md) · [Bilingual demo guide](../../README.md#bilingual-demo-data)

**Kaaj – The Job (Android)** · deadline **Sat 5 Dec 2026, 11:59 pm** · written 4 December 2026 for this PC

When you finish you will have a public repository **`kaaj-the-job-android-50-percent`**. It holds seven commits (the backend, five
Android features and the documents), a `milestone-2` tag, and the video link in its README. You submit two links: the
tag and the video.

All commands are for **PowerShell**. Run one block at a time and read what it prints.

> **Why a new repository?** `Kaaj_the_job_Overall` stores the two project folders only as links to other repositories
> (Git "gitlinks"), so GitHub shows no code inside them. `Kaaj-The-Job-Web-and-Mobile-App` also has the CSE471 web app.
> The course wants the Android project, so it gets its own repository, as Guide 07 Part A planned.

---

## Step 1: Start everything (do this for the video, and on any day you work on the app)

1. Open **Docker Desktop** and wait until it says *Engine running*.
2. Start the database and the backend:

   ```powershell
   cd "$env:USERPROFILE\Desktop\Kaaj the Job\Kaaj-The-Job-Web-and-Mobile-App"
   docker compose up -d                                   # PostgreSQL 18 in Docker, on port 5434
   .\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"
   ```

   Wait for `Started KaajApplication`, and leave that window open. The settings come from `.env`, which is never uploaded:
   database `kaaj`, user `kaaj`, port `5434`, and a random password. Port 5432 belongs to the PostgreSQL installed on this PC,
   and port 5433 to the CSE471 group's Docker database (`kaaj-db-1`). This project's container is `kaaj-android-db-1`.

3. Check the backend from a **second** PowerShell window:

   ```powershell
   curl.exe -i http://localhost:1027/api/v1/auth/csrf     # HTTP/1.1 204 and a Set-Cookie: XSRF-TOKEN line
   ```

4. Open **Android Studio** → **Open** → the `android` folder → wait for the Gradle sync → pick **Medium Phone API 37** → **Run ▶**.
   The app talks to `http://10.0.2.2:1027`, which is how the emulator reaches your PC.

Demo accounts (password `Kaaj@12345`): `karim@demo.kaaj` (verified employer), `tongigarments@demo.kaaj` (employer, not
verified yet), `rahim@demo.kaaj` / `sumi@demo.kaaj` / `jamal@demo.kaaj` (job seekers). Admin: `admin@kaaj.local` / `Admin@12345`.

**Fresh demo data before recording.** This deletes everything in this project's database, never the group's:

```powershell
docker compose down -v; docker compose up -d     # then restart the backend (Ctrl+C, run the mvnw line again)
```

---

## Step 2: Record the video (5–8 minutes)

| Time | Show |
|---|---|
| 0:00–0:30 | You, the project name, the idea: a Bangla-first job platform for workers and small employers |
| 0:30–1:30 | **Registration and sign-in**: create an account, sign out, sign in; the বাংলা / English switch |
| 1:30–3:00 | **Employer profile and verification**: as `tongigarments`, fill the profile, pin the map, upload a licence photo → *Under review*; then as **admin**, open it in the queue, view the document, approve |
| 3:00–4:30 | **Post and manage jobs**: as `karim`, the 4-step job form, *My jobs*, pause / resume / close |
| 4:30–6:30 | **Code**: `data/net/KaajApi.kt` (endpoints), `Network.kt` + `Interceptors.kt` (session cookie + CSRF), `Repositories.kt`, one ViewModel and its Compose screen, one backend controller; show the tests passing |
| 6:30–7:30 | **Next plan (Final, 12 Dec)**: the job seeker side (search near me, save, apply, track) and ranked applicants, the report, the final diagrams |

Upload it to Google Drive or YouTube (*Unlisted*), set it to **Anyone with the link can view**, and copy the link.

---

## Step 3: Fill in the AI declaration

Open `Doc\AI_Declaration.txt`, type your name on the **Signature** line and the date, and save. Check that the
**Date** line at the top is the day you submit. `Doc\AI_Prompts.md` already lists every prompt, including this session (chat 6).

---

## Step 4: Copy the Android project into its own folder

```powershell
$src = "$env:USERPROFILE\Desktop\Kaaj the Job\Kaaj-The-Job-Web-and-Mobile-App"
$a   = "$env:USERPROFILE\Desktop\Kaaj the Job\Kaaj-Submissions\kaaj-android"
New-Item -ItemType Directory -Force $a | Out-Null

robocopy $src $a pom.xml mvnw mvnw.cmd .gitignore .gitattributes .env.example compose.yaml
robocopy "$src\.mvn"    "$a\.mvn"    /E
robocopy "$src\src"     "$a\src"     /E
robocopy "$src\android" "$a\android" /E /XD build .gradle .idea .kotlin /XF local.properties
robocopy "$src\Doc"     "$a\Doc"     /E
robocopy "$src\postman" "$a\postman" /E
Copy-Item "$src\Doc\Guides\github-files\android\README_for_the_Android_repository.md" "$a\README.md"
```

Robocopy exit codes 0–7 mean success. Do **not** copy `.env`: it holds your passwords.

---

## Step 5: Create the empty repository on GitHub

<https://github.com/new>:

- **Owner:** `ahsanauddry027`
- **Name:** `kaaj-the-job-android-50-percent`
- **Visibility:** **Public**
- Leave README, `.gitignore` and license **unticked**.

Then click **Create repository**.

If you choose Private instead, add the instructor after creating it: **Settings → Collaborators → Add people →
`rahman9909`**.

---

## Step 6: Make the seven commits

```powershell
cd $a
git init -b main
git config user.name  "ahsanauddry027"
git config user.email "ahsan.habib1@g.bracu.ac.bd"      # or the email on your GitHub account

git add -- pom.xml mvnw mvnw.cmd .mvn src .gitignore .gitattributes .env.example compose.yaml
git update-index --chmod=+x mvnw
git commit -m "Backend: Spring Boot API (Java 25, PostgreSQL) used by the Android app"

function Add-List($name) {
  $paths = Get-Content "Doc\Guides\github-files\android\$name.txt" | Where-Object { $_ -and -not $_.StartsWith('#') }
  git add -- $paths
}
Add-List '1-app-shell-and-sign-in'
git update-index --chmod=+x android/gradlew
git commit -m "Android: app shell, networking with session cookie + CSRF, registration and sign-in"
Add-List '2-employer-profile-and-verification'; git commit -m "Android: employer business profile and verification"
Add-List '3-post-and-manage-jobs';              git commit -m "Android: post and manage jobs"
Add-List '4-admin-verification-queue';          git commit -m "Android: admin verification queue"
Add-List '5-job-seeker-and-applicants';         git commit -m "Android: job seeker side and ranked applicants"

git add -- Doc postman README.md
git commit -m "Docs: README, AI declaration and prompts, diagrams, guides"
```

Check before you push. Every line must match:

```powershell
git status                                    # "nothing to commit, working tree clean"
(git ls-files android).Count                  # 99
git ls-files android | Select-String "/data/" # 10 lines: the app's data package and its test (missing before)
git ls-files | Select-String '(^|/)\.env$'    # must print NOTHING
git log --oneline                             # 7 commits
```

---

## Step 7: Push, add the video link, tag the milestone

```powershell
git remote add origin https://github.com/ahsanauddry027/kaaj-the-job-android-50-percent.git
git push -u origin main                       # the first time, a browser window asks you to sign in to GitHub

notepad README.md                             # replace "*add the link here*" after "Milestone 2 video" with your link; save
git add README.md
git commit -m "Milestone 2: add the video link"
git tag -a milestone-2 -m "Milestone 2: sign-in, employer verification, post and manage jobs, admin queue"
git push
git push origin milestone-2
```

---

## Step 8: Check it as the instructor will, then submit

1. Open <https://github.com/ahsanauddry027/kaaj-the-job-android-50-percent> in a **private/incognito** window. If it opens while you are
   signed out, it is public.
2. Check that `Doc/AI_Declaration.txt`, `Doc/AI_Prompts.md` and `android/app/src/main/java/app/kaaj/android/data/` are
   there, and that there is no `.env`.
3. **Submit:** `https://github.com/ahsanauddry027/kaaj-the-job-android-50-percent/tree/milestone-2` and the video link.

For the **Final (12 Dec)**, make your changes in `Kaaj-The-Job-Web-and-Mobile-App` and copy them again (Step 4). In
`kaaj-android`, run `git add -A`, `git commit`, `git push`, then tag it `final` the same way.

---

## Step 9 (recommended): back up the fixes in your full repository

Today's fixes (the app's `data/` package, the `.gitignore` rule, the two backend fixes, the Docker setup, these documents)
are also only on this PC. Save them to `Kaaj-The-Job-Web-and-Mobile-App` as well:

```powershell
cd "$env:USERPROFILE\Desktop\Kaaj the Job\Kaaj-The-Job-Web-and-Mobile-App"
git pull                                      # it is one commit behind GitHub (a PDF)
git status                                    # .env must NOT be listed
git add -A
git commit -m "Android data layer restored; Docker database; fixes for apply and text search; Milestone 2 docs"
git push
```

---

## If something goes wrong

| Problem | Fix |
|---|---|
| The app says *Can't reach the server* | Check that the backend window shows `Started KaajApplication` and that the `curl.exe` line gives 204. If DevTools has just restarted the backend, tap **Try again**. Check the address in the app's **Server address** screen (`http://10.0.2.2:1027`) |
| `docker compose up` says the port is already allocated | Another program uses 5434. Put another `DB_PORT` (for example 5435) in `.env` and run it again |
| Backend: `password authentication failed for user "kaaj"` | The password in `.env` changed after the database was created. Run `docker compose down -v; docker compose up -d` (this deletes this project's data) |
| `error: remote origin already exists` | `git remote set-url origin https://github.com/ahsanauddry027/kaaj-the-job-android-50-percent.git` |
| `git push` is rejected (*fetch first*) | The GitHub repository was created with a README. Run `git pull --rebase origin main`, then `git push` |
| `.env` appears in `git status` | `git rm --cached .env`, then commit. Never push it |
| Android Studio: *SDK location not found* | Open the `android` folder from Android Studio itself (it writes `local.properties`), or **File → Project Structure → SDK Location** |
| The emulator says *System UI isn't responding* | The PC is busy. Tap **Wait**, and close what you don't need (for example the second Docker database: `docker stop kaaj-db-1`) |
