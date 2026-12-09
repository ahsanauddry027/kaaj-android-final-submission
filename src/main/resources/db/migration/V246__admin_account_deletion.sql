-- A vacancy owns its applications. Each applicant keeps their own account and other applications.
ALTER TABLE job DROP CONSTRAINT job_employer_id_fkey,
    ADD FOREIGN KEY (employer_id) REFERENCES employer(id) ON DELETE CASCADE,
    DROP CONSTRAINT job_reposted_from_fkey,
    ADD FOREIGN KEY (reposted_from) REFERENCES job(id) ON DELETE SET NULL;
ALTER TABLE application DROP CONSTRAINT application_job_id_fkey,
    ADD FOREIGN KEY (job_id) REFERENCES job(id) ON DELETE CASCADE,
    DROP CONSTRAINT application_seeker_id_fkey,
    ADD FOREIGN KEY (seeker_id) REFERENCES seeker_profile(user_id) ON DELETE CASCADE;
ALTER TABLE application_message DROP CONSTRAINT application_message_sender_id_fkey,
    ADD FOREIGN KEY (sender_id) REFERENCES app_user(id) ON DELETE CASCADE;

-- Keep moderation evidence on surviving subjects and preserve the audit trail.
ALTER TABLE report ALTER COLUMN reporter_id DROP NOT NULL,
    DROP CONSTRAINT report_reporter_id_fkey,
    ADD FOREIGN KEY (reporter_id) REFERENCES app_user(id) ON DELETE SET NULL;
ALTER TABLE audit_log DROP CONSTRAINT audit_log_actor_id_fkey,
    ADD FOREIGN KEY (actor_id) REFERENCES app_user(id) ON DELETE SET NULL;

-- Moderation cases have a polymorphic subject. Foreign keys also prevent a concurrent report
-- from reopening a case after its subject disappears. Older cases may already lack their subject.
ALTER TABLE trust_case
    ADD COLUMN job_ref uuid GENERATED ALWAYS AS (CASE WHEN subject_type = 'JOB' THEN subject_id END) STORED,
    ADD COLUMN employer_ref uuid GENERATED ALWAYS AS (CASE WHEN subject_type = 'EMPLOYER' THEN subject_id END) STORED,
    ADD COLUMN message_ref uuid GENERATED ALWAYS AS (CASE WHEN subject_type = 'MESSAGE' THEN subject_id END) STORED;
ALTER TABLE trust_case
    ADD FOREIGN KEY (job_ref) REFERENCES job(id) ON DELETE CASCADE NOT VALID,
    ADD FOREIGN KEY (employer_ref) REFERENCES employer(id) ON DELETE CASCADE NOT VALID,
    ADD FOREIGN KEY (message_ref) REFERENCES application_message(id) ON DELETE CASCADE NOT VALID;
