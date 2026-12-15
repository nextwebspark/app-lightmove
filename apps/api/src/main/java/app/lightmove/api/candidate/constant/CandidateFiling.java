package app.lightmove.api.candidate.constant;

/**
 * What a door's filing created, as the door itself knows it: all that research naming a suppressed profile may take
 * back. Never inferred afterwards, which would erase someone held before (#1694).
 */
public enum CandidateFiling {
    /** The person and their mapping are both new. */
    NEW_PERSON,
    /** Someone the workspace already held, newly mapped to the position. */
    NEW_MAPPING,
    /** The mapping was there before. */
    HELD_MAPPING
}
