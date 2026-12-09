# Final Android prompt record

The user messages below are from the final Android work in OpenAI Codex. The source is the project conversation. Formatting is normalized for Markdown. Earlier Claude records are indexed in [AI_Prompts.md](AI_Prompts.md). The [original course report template](source-documents/CSExxx_ID_NAME_ApplicationName.doc) is also included.

The audit below records the original estimates. All ten features are now implemented at the agreed Android scope, including bilingual voice profiles, application chat and Firebase notifications. [Implemented features](../ANDROID_PROJECT_CONTEXT.md#implemented-android-features)

## 1. Android feature audit

Only for the android version: among these what is already implemented and what is left to do?

| Feature | Android scope | Dependency or check | Difficulty | Estimate |
| --- | --- | --- | --- | --- |
| 1. Job seeker profile | Form, photo resize and upload, map pin, completeness meter | None | Medium | 4–5 days |
| 2. Voice profile | Microphone permission, MediaRecorder, upload, polling, review screen | None. Test the file type check once. | Hard | 5–7 days |
| 3. Skill certificates | CameraX, resize, upload, status list | None | Medium | 3–4 days |
| 4. Job posts | Form, map pin, wage, edit, pause, close and repost | None | Medium | 4–5 days |
| 5. Job search | Filters, Paging 3 with cursors, saved jobs | None | Medium | 4–5 days |
| 6. "Jobs for you" feed | List with reason text from templates | None. Module 3 must be ready. | Easy | 2–3 days |
| 7. One-click apply and tracking | Apply button, Idempotency-Key, status timeline | None | Easy | 2–3 days |
| 8. Ranked applicants | List, status actions, interview date and time | None. Module 3 must be ready. | Medium | 3–4 days |
| 9. Chat | STOMP over WebSocket, cookie and CSRF on CONNECT, reconnect, history | Check the WebSocket CSRF setting | Hard | 5–7 days |
| 10. Notifications | In-app list, FCM, notification permission | Device-token table, two endpoints, FCM sender | Hard | 5–7 days |

## 2. Alternatives

What are the most hard ones? Can you give some easier alternatives? like a easier version of them, so the feature is still there and I do not lose marks?

## 3. Apply, track and withdraw

Start with

|   | One-click apply and tracking |
| - | ---------------------------- |

and make sure to add a withdrawl button.

## 4. Source project

Only make changes to one file, for example kaaj-The-Job-Web-And-Mobile-App, not need to make changes in Kaaj-android as well

## 5. Follow-up audit

Now again tell me which features are completed and which are left out? along with the easier versions

## 6. Profile and search

Okay complete the Job Seeker profile and job search. and then update me.

## 7. Final submission folder and course announcement

For this final submission can you create a seperate folder in Desktop, naming "Kaaj-Android-Final-Submission", and copy every file related to the Android version only there? along with the backend connected to Android version. I want a fresh folder only for the Android application there with the frontend and backend. Final Submission guideline: **@everyone** Updated Timeline for rest of the semester.

Dear Students, Assalamu Alaikum.
Please go through the following lab plan for the rest of the semester.
All submission of project milestones and lab exam be submitted to git with public permission or acccess given to me github handler: rahman9909

Lab on 01/12/26: We will have our lab exam on this day. Read [https://drive.google.com/drive/folders/1mmLSsJBGsQf4YAErfKnokAmlVh0IDXu0?usp=sharing](https://drive.google.com/drive/folders/1mmLSsJBGsQf4YAErfKnokAmlVh0IDXu0?usp=sharing) code and the materials given your theory properly. You will need to build an app. You can use any resources if you want.

On 15/11/26: You will submit your project milestone 1 before class. Submission deadline of Project milestone 1: 14/11/26 11:59 pm.
Project Milestone 1: Wireframe diagram and Schema Diagram of your project - 10%

Lab on 6/12/26: You will submit your project milestone 2 before this lab. Submission deadline of Project milestone 2: 5/12/26 11.59 pm. Project Milestone 2: Implementation of Registration and Login, extra minimum 2-3 feature implementation of your project - 50%.
Submit a video presentation on your project milestone 2 submission. Video duration 5-8 minutes. Cover the implemented features and code base in the video and your next working plan in the video.
Google Drive

Lab on 13/12/26: You will submit your final project before this lab. Final Submission deadline: 12/12/26 11.59 pm. Final Submission: Your code, a report, wireframe diagram and schema diagram with your final submission - 40%. Report template is attached with this message.
Submit a video presentation on your Final Project submission. Video duration 8-10 minutes. Cover the implemented features and code base in the video and the challenges you faced in the video.
Ai declaration with all prompts and documents should be present with source in /Doc folder. All the video presentations carry a good portion of marks. You may call for viva based on your presentation You will not receive any reminder before deadline.

## 8. Continue assembly

Continue.

## 9. Template and final recording

I have attached the template here, and i haven't recorded the final Video yet, but I will do it by friday.

## 10. Report identity

Yes you are right, email is: ahsan.habib1@g.bracu.ac.bd

## 11. Skill certification and feature branches

> Can you check every features that I currently implemented are working? Test the backend connection with DOcker and PostGREsQL as well.

> So completed the test and the feature Skill certification, I will push it myself, create a new branch. Git is important in this assignment, so I have to make the best use of GIT here. For every new feature a new branch, then merging into the main.

Codex implemented the Android certificate submission and review workflow on `feature/skill-certification`. The work included the database migration, authenticated API, CameraX capture, gallery upload, bilingual screens and regression tests. Verification used a local Android emulator and Docker PostgreSQL.

## 12. Jobs for you

> Complete the `feature/jobs-for-you`  , I want to push it in the same way, left the push out for me, with the command

Codex added a seeker feed that matches open vacancies to saved occupations, a bilingual reason on each job card and a link to edit missing preferences.

## 13. In-app application updates

> Can you build this in a go?

> Finish the in-app Updates list first; leave Firebase for a separate branch.

Codex implemented the owner-scoped employer decision feed, bilingual Android screen, application links and regression tests on `feature/in-app-notifications`.

## 14. Firebase push notifications

> Complete the **Firebase push notifications** then.

> Yes, guide me how can i do that? I am first time in this, so guide me step by step

On `feature/firebase-push-notifications`, Codex added permission and device registration, queued employer decisions in PostgreSQL, and sent them with Firebase Cloud Messaging. A Google Play emulator received interview and hiring alerts. Tapping them opened the seeker's application.

## 15. Basic application chat

> Can you create a basic chatting feature? nothing too fancy, just a easier version of the feature. Just to complete the project you know. Basic is okay.

Codex implemented a shared Android chat screen on `feature/application-chat`. The applicant and the employer can send text, refresh for replies, and reopen history saved in PostgreSQL.

## 16. Voice profile and spoken job filters

> I want the voice profile to filter jobs, is it possible? on medium diffculty?

> Okay do it, But do not make it so complex, keep it as simple and easily explainable as possible

Codex added one private introduction per seeker on `feature/voice-profile`. The seeker reviews the transcript and three suggested filters before opening Find jobs, and can reopen, replay and replace the saved clip. [Setup and demonstration](../README.md#voice-profile)

## 17. Project status and bilingual demo records

> Okay now update all the context files and .md files about what is done is this project, and Can you create a program, that inserts dummy values of different variety of options, both bangla and english for example job posting, and works like that?

Codex refreshed the project guides and added an optional loader for eight bilingual vacancies. Its full mode includes applications, interview and shortlist history, saved jobs and chat. Testing covered the packaged API against a separate Docker PostgreSQL database and repeating the load after editing sample data. [Demo walkthrough](../README.md#bilingual-demo-data)

## 18. Expand the bilingual vacancies

The follow-up requested at least 20 vacancies. The expanded loader offers 20 searchable occupations and two employer examples (paused and draft). Existing installations can load the 14 additions with the same command. [Demo walkthrough](../README.md#bilingual-demo-data)

## 19. Admin account deletion

> Make a feature that Admin can delete Any Employer or Employee, but Giving a Reason is a Must here. And the person who is deleted, every post of theirs, every application of theirs, will be deleted.

The Android admin can search employers and job seekers, review the target account and enter a reason. The backend deletes the account and dependent records in the same transaction as the audit entry. [Walkthrough](../README.md#admin-account-deletion)
