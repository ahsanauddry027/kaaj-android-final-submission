-- Each application event has at most one notification recipient. Keep existing history read.
ALTER TABLE application_event ADD COLUMN notification_seen boolean NOT NULL DEFAULT true;
ALTER TABLE application_event ALTER COLUMN notification_seen SET DEFAULT false;

CREATE VIEW profile_notification AS
SELECT ev.id, ev.application_id, ev.to_status, ev.created_at, ev.notification_seen,
       a.seeker_id AS recipient_id, j.title_bn, j.title_en, emp.name AS employer_name,
       NULL::text AS applicant_name
FROM application_event ev
JOIN application a ON a.id = ev.application_id
JOIN job j ON j.id = a.job_id
JOIN employer emp ON emp.id = j.employer_id
WHERE ev.actor = 'EMPLOYER'
UNION ALL
SELECT ev.id, ev.application_id, ev.to_status, ev.created_at, ev.notification_seen,
       emp.owner_id, j.title_bn, j.title_en, NULL::text, s.display_name
FROM application_event ev
JOIN application a ON a.id = ev.application_id
JOIN job j ON j.id = a.job_id
JOIN employer emp ON emp.id = j.employer_id
JOIN seeker_profile s ON s.user_id = a.seeker_id
WHERE ev.actor = 'SEEKER' AND ev.to_status = 'APPLIED' AND a.status <> 'WITHDRAWN'
  AND NOT EXISTS (
      SELECT 1 FROM application_event withdrawal
      WHERE withdrawal.application_id = a.id AND withdrawal.to_status = 'WITHDRAWN'
        AND (withdrawal.created_at, withdrawal.id) > (ev.created_at, ev.id)
  );
