package app.lightmove.api.migration.constant;

/**
 * Where a migration's uploaded bundle is: none yet, its parts arriving, waiting for a check or in one, and how the check
 * ended. {@code FAILED} is a check that could not finish, not a bundle with problems.
 */
public enum BundleState {
    NONE,
    UPLOADING,
    QUEUED,
    CHECKING,
    PASSED,
    PROBLEMS,
    FAILED;

    public boolean isBeingChecked() {
        return this == QUEUED || this == CHECKING;
    }
}
