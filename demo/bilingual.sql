\set ON_ERROR_STOP on
\encoding UTF8
\if :{?activity}
\else
    \set activity true
\endif

BEGIN;
-- These are the identities from Kaaj's dev migrations. Never create or change credentials here.
\set karim '01936a00-0000-7000-8000-000000000001'
\set business '01936a00-0000-7000-8000-0000000000e1'
\set rahim '01936a00-0000-7000-8000-000000000003'
\set sumi  '01936a00-0000-7000-8000-000000000004'
\set jamal '01936a00-0000-7000-8000-000000000005'

SELECT EXISTS (SELECT 1 FROM employer e JOIN app_user u ON u.id = e.owner_id
               WHERE e.id = :'business' AND u.id = :'karim' AND u.email = 'karim@demo.kaaj'
                 AND u.role = 'EMPLOYER' AND e.verification_status = 'VERIFIED') AS demo_ready \gset
\if :demo_ready
\else
    DO $$ BEGIN RAISE EXCEPTION 'Run the backend in dev mode first. The verified Karim Transport demo business is required.'; END $$;
\endif

-- A fixed ID per example identifies the same vacancy on every run, even after the employer edits its title.
CREATE TEMP TABLE demo_jobs ON COMMIT DROP AS
SELECT ('0193de00-0000-7000-8000-' || lpad(j.number::text, 12, '0'))::uuid AS id, j.*,
       o.id AS occupation_id, s.id AS skill_id
FROM (VALUES
    (1, 'Driver (car, pickup, microbus)', 'Light vehicle driving',
     'টঙ্গী ডিপোর পিকআপ চালক', 'Tongi depot pickup driver',
     'টঙ্গী ডিপো থেকে দোকানে মাল পৌঁছে দিন। প্রতিদিনের ট্রিপ খাতায় লিখুন।',
     'Deliver stock from the Tongi depot to shops and record each trip.',
     'Tongi / টঙ্গী', 23.8916, 90.4023, 'FULL_TIME', 'DAY', '08:00-16:00', 2, 21000, 26000, 'MONTH', 1, 'PUBLISHED'),
    (2, 'Delivery rider', 'Parcel delivery',
     'উত্তরার পার্সেল রাইডার', 'Uttara parcel rider',
     'উত্তরায় ছোট পার্সেল পৌঁছে দিন। নিজের সুবিধামতো ডেলিভারি স্লট বেছে নিন।',
     'Deliver small parcels around Uttara. Choose an available delivery slot.',
     'Uttara / উত্তরা', 23.8750, 90.3980, 'DAILY', 'FLEXIBLE', '09:00-17:00', 4, 750, 950, 'DAY', 0, 'PUBLISHED'),
    (3, 'Warehouse worker', 'Stock keeping',
     'গাজীপুর গুদামের মজুদ সহকারী', 'Gazipur warehouse stock assistant',
     'সকাল বা বিকেলের পালায় মাল গুনে তাকের হিসাব মেলান।',
     'Count deliveries and check shelf records on alternating morning and afternoon shifts.',
     'Gazipur / গাজীপুর', 23.9900, 90.4200, 'FULL_TIME', 'ROTATING', '06:00-14:00', 3, 3800, 4600, 'WEEK', 1, 'PUBLISHED'),
    (4, 'Office assistant', 'Data entry',
     'দূর থেকে বুকিং সহকারী', 'Remote booking assistant',
     'বাসা থেকে বুকিং তালিকা হালনাগাদ করুন এবং গ্রাহকের প্রশ্নের উত্তর দিন।',
     'Update booking sheets from home and answer customer enquiries.',
     NULL, NULL, NULL, 'PART_TIME', 'FLEXIBLE', '10:00-14:00', 1, 100, 130, 'HOUR', 0, 'PUBLISHED'),
    (5, 'Security guard', 'Security patrol',
     'তেজগাঁও ডিপোর রাতের প্রহরী', 'Tejgaon overnight depot guard',
     'রাতে ডিপোতে টহল দিন এবং আসা-যাওয়া করা গাড়ির নম্বর লিখুন।',
     'Patrol the depot at night and log vehicles at the gate.',
     'Tejgaon / তেজগাঁও', 23.7600, 90.3950, 'FULL_TIME', 'NIGHT', '22:00-06:00', 2, 16000, 19500, 'MONTH', 1, 'PUBLISHED'),
    (6, 'Loader', 'Loading and unloading',
     'সাভারে ফেরত পার্সেল বাছাই কর্মী', 'Savar returns loader',
     'ফেরত আসা বাক্স বাছাই করে ট্রলিতে তুলুন। প্রতি বাক্সের হিসাবে মজুরি।',
     'Sort returned boxes and load the trolley. Pay is per box.',
     'Savar / সাভার', 23.8580, 90.2660, 'DAILY', 'DAY', '09:00-15:00', 5, 8, 12, 'PIECE', 0, 'PUBLISHED'),
    (7, 'Motor mechanic', 'Motor repair',
     'টঙ্গী ওয়ার্কশপের মেকানিক', 'Tongi workshop mechanic',
     'ডেলিভারি ভ্যান পরীক্ষা করুন এবং ছোটখাটো মেরামত করুন।',
     'Inspect delivery vans and carry out minor repairs.',
     'Tongi / টঙ্গী', 23.8930, 90.4030, 'FULL_TIME', 'DAY', '09:00-17:00', 1, 22000, 27000, 'MONTH', 2, 'PAUSED'),
    (8, 'Customer service representative', 'Customer service',
     'পার্সেল সহায়তা ডেস্ক কর্মী', 'Parcel help desk agent',
     'গ্রাহককে পার্সেলের অবস্থান জানিয়ে সাহায্য করুন।',
     'Help customers track parcels at the service desk.',
     'Mirpur / মিরপুর', 23.8060, 90.3680, 'PART_TIME', 'ROTATING', NULL, 2, 8500, 10500, 'MONTH', 0, 'DRAFT')
) AS j(number, occupation, skill, title_bn, title_en, description_bn, description_en, area, lat, lon,
       job_type, shift, hours, openings, low_pay, high_pay, period, experience, status)
LEFT JOIN occupation o ON o.name_en = j.occupation
LEFT JOIN skill s ON s.name_en = j.skill;

ALTER TABLE demo_jobs ALTER COLUMN occupation_id SET NOT NULL, ALTER COLUMN skill_id SET NOT NULL;
INSERT INTO job (id, employer_id, occupation_id, title_bn, title_en, description_bn, description_en, area_name,
                 latitude, longitude, remote, job_type, shift, hours, openings, wage_min, wage_max, wage_period,
                 wage_monthly_max, min_experience_years, skill_ids, required_documents, status, created_at, updated_at,
                 published_at, expires_at)
SELECT id, :'business', occupation_id, title_bn, title_en, description_bn, description_en, area, lat, lon, lat IS NULL,
       job_type, shift, hours, openings, low_pay, high_pay, period,
       CASE period WHEN 'MONTH' THEN high_pay WHEN 'HOUR' THEN high_pay * 208 WHEN 'DAY' THEN high_pay * 26
                   WHEN 'WEEK' THEN round(high_pay * 52 / 12.0)::int END,
       experience, ARRAY[skill_id],
       CASE number WHEN 1 THEN ARRAY['DRIVING_PRO_LIGHT'] WHEN 2 THEN ARRAY['DRIVING_MOTORCYCLE'] ELSE '{}'::text[] END,
       status, now() - interval '5 days', now() - interval '4 days',
       CASE WHEN status <> 'DRAFT' THEN now() - interval '4 days' END,
       CASE WHEN status <> 'DRAFT' THEN now() + interval '26 days' END
FROM demo_jobs ORDER BY number
ON CONFLICT (id) DO NOTHING;
\echo New demo jobs: :ROW_COUNT

\if :activity
-- Only newly inserted applications get a sample timeline, bookmark and conversation.
-- This also allows a jobs-only run to be followed by a full run later.
CREATE TEMP TABLE demo_applications ON COMMIT DROP AS
WITH inserted AS (
    INSERT INTO application (id, job_id, seeker_id, message, status, match_score, created_at, updated_at, interview_at, interview_place)
    SELECT ('0193de01-0000-7000-8000-' || lpad(a.number::text, 12, '0'))::uuid, j.id, a.seeker::uuid,
           a.message, a.status, a.score, now() - interval '3 days',
           CASE a.status WHEN 'APPLIED' THEN now() - interval '3 days' WHEN 'SHORTLISTED' THEN now() - interval '2 days'
                         ELSE now() - interval '1 day' END,
           CASE WHEN a.status = 'INTERVIEW' THEN now() + interval '2 days' END,
           CASE WHEN a.status = 'INTERVIEW' THEN 'Tongi depot office / টঙ্গী ডিপো অফিস' END
    FROM (VALUES
        (1, 1, :'rahim', 'আমি টঙ্গীর ডেলিভারি রুটে পিকআপ চালিয়েছি।', 'SHORTLISTED', 1.00),
        (2, 4, :'sumi',  'I can update booking sheets in Bangla and English.', 'INTERVIEW', 0.75),
        (3, 1, :'jamal', 'I can start on the morning shift.', 'APPLIED', 0.85)
    ) AS a(number, job_number, seeker, message, status, score)
    JOIN demo_jobs d ON d.number = a.job_number
    JOIN job j ON j.id = d.id AND j.employer_id = :'business' AND j.status = 'PUBLISHED' AND j.expires_at > now()
    ORDER BY a.number
    ON CONFLICT (job_id, seeker_id) DO NOTHING
    RETURNING id, job_id, seeker_id, message, status, created_at
)
SELECT * FROM inserted;
\echo New demo applications: :ROW_COUNT

INSERT INTO application_event (id, application_id, from_status, to_status, actor, note, created_at)
SELECT gen_random_uuid(), a.id, t.previous, t.decision, t.actor,
       CASE t.decision WHEN 'APPLIED' THEN a.message WHEN 'INTERVIEW' THEN 'Please bring a notebook.' END,
       a.created_at + t.elapsed
FROM demo_applications a
CROSS JOIN (VALUES (NULL, 'APPLIED', 'SEEKER', interval '0 hours'),
                   ('APPLIED', 'VIEWED', 'SYSTEM', interval '8 hours'),
                   ('VIEWED', 'SHORTLISTED', 'EMPLOYER', interval '1 day'),
                   ('SHORTLISTED', 'INTERVIEW', 'EMPLOYER', interval '2 days')) AS t(previous, decision, actor, elapsed)
WHERE t.decision = 'APPLIED' OR a.status = 'INTERVIEW' OR (a.status = 'SHORTLISTED' AND t.decision <> 'INTERVIEW');

INSERT INTO saved_job (user_id, job_id)
SELECT seeker_id, job_id FROM demo_applications
ON CONFLICT (user_id, job_id) DO NOTHING;

INSERT INTO application_message (id, application_id, sender_id, request_id, body, sent_at)
SELECT gen_random_uuid(), a.id, CASE WHEN m.employer THEN :'karim'::uuid ELSE a.seeker_id END,
       gen_random_uuid(), m.body, a.created_at + m.elapsed
FROM demo_applications a
JOIN (VALUES ('SHORTLISTED', false, 'সকালের শিফট কোথা থেকে শুরু হবে?', interval '49 hours'),
             ('SHORTLISTED', true,  'Please meet the dispatcher at the Tongi depot.', interval '50 hours'),
             ('INTERVIEW', false, 'Should I bring a copy of my CV?', interval '49 hours'),
             ('INTERVIEW', true,  'হ্যাঁ, একটি কপি সঙ্গে আনবেন।', interval '50 hours')) AS m(status, employer, body, elapsed)
  ON m.status = a.status;
\endif
COMMIT;
