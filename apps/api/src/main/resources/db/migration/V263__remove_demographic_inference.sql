-- #1468 (counsel C1/C2): the AI no longer infers a gender or a nationality. Both switches go off first, so a revision
-- still serving stops asking and a write in flight waits on the row and finds them off; then every value the AI left
-- and nobody confirmed is cleared, with every nationality reading. A value a person typed, imported or confirmed
-- stays. The columns stay, unread, until a later migration drops them.
DO $$
DECLARE
    person_genders        bigint;
    person_nationalities  bigint;
    person_readings       bigint;
    mapping_genders       bigint;
    mapping_nationalities bigint;
    mapping_readings      bigint;
BEGIN
    UPDATE app_lm_workspace SET ai_infer_gender = false, ai_infer_nationality = false
    WHERE ai_infer_gender OR ai_infer_nationality;

    SELECT count(*) FILTER (WHERE ai_inferred_fields ? 'gender'),
           count(*) FILTER (WHERE ai_inferred_fields ? 'nationality'),
           count(*) FILTER (WHERE ai_nationality_reading IS NOT NULL)
    INTO person_genders, person_nationalities, person_readings
    FROM app_lm_person;

    SELECT count(*) FILTER (WHERE ai_inferred_fields ? 'gender'),
           count(*) FILTER (WHERE ai_inferred_fields ? 'nationality'),
           count(*) FILTER (WHERE ai_nationality_reading IS NOT NULL)
    INTO mapping_genders, mapping_nationalities, mapping_readings
    FROM app_lm_project_candidate;

    UPDATE app_lm_person
    SET gender = CASE WHEN ai_inferred_fields ? 'gender' THEN NULL ELSE gender END,
        nationality = CASE WHEN ai_inferred_fields ? 'nationality' THEN NULL ELSE nationality END,
        ai_inferred_fields = ai_inferred_fields - ARRAY['gender', 'nationality'],
        ai_inferred_by = NULLIF(ai_inferred_by - ARRAY['gender', 'nationality'], '{}'::jsonb),
        ai_nationality_reading = NULL,
        version = version + 1
    WHERE ai_inferred_fields ?| ARRAY['gender', 'nationality']
       OR ai_inferred_by ?| ARRAY['gender', 'nationality']
       OR ai_nationality_reading IS NOT NULL;

    UPDATE app_lm_project_candidate
    SET gender = CASE WHEN ai_inferred_fields ? 'gender' THEN NULL ELSE gender END,
        nationality = CASE WHEN ai_inferred_fields ? 'nationality' THEN NULL ELSE nationality END,
        ai_inferred_fields = ai_inferred_fields - ARRAY['gender', 'nationality'],
        ai_nationality_reading = NULL
    WHERE ai_inferred_fields ?| ARRAY['gender', 'nationality'] OR ai_nationality_reading IS NOT NULL;

    RAISE NOTICE 'V263 cleared on people: % AI genders, % AI nationalities, % nationality readings', person_genders,
        person_nationalities, person_readings;
    RAISE NOTICE 'V263 cleared on V91''s frozen mapping copy: % AI genders, % AI nationalities, % nationality readings',
        mapping_genders, mapping_nationalities, mapping_readings;
END $$;
