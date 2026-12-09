CREATE TABLE seeker_voice_profile (
    seeker_id uuid PRIMARY KEY REFERENCES app_user(id) ON DELETE CASCADE,
    audio_key varchar(100),
    transcript varchar(2000) NOT NULL DEFAULT '',
    occupation_id uuid REFERENCES occupation(id),
    shift varchar(12) CHECK (shift IN ('DAY', 'NIGHT', 'ROTATING', 'FLEXIBLE')),
    monthly_minimum integer CHECK (monthly_minimum BETWEEN 1 AND 10000000)
);
