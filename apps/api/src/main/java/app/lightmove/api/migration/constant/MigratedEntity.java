package app.lightmove.api.migration.constant;

/** The kind of Uncava row a migrated record became (V262's {@code target_entity}). */
public enum MigratedEntity {
    PERSON,
    CANDIDATE,
    PERSON_NOTE,
    PERSON_DOCUMENT,
    PERSON_CONTACT,
    TASK,
    CANDIDATE_TAG,
    SCORECARD,
    PROJECT,
    TRIAGE_COMPANY,
    USER
}
