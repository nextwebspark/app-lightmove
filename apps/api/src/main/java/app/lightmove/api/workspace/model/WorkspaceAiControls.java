package app.lightmove.api.workspace.model;

/**
 * What the workspace lets the AI do with the people it holds (#922): draft an assessment, and run by itself when a
 * person is captured or sourced. Each is the workspace's choice, never a member's. Inferring a gender or a nationality
 * is no switch: the AI never does either (#1468).
 */
public record WorkspaceAiControls(
        boolean draftAssessments,
        boolean enrichAutomatically
) {

    /** Every switch on: what a workspace that existed before V216 holds. */
    public static WorkspaceAiControls allOn() {
        return new WorkspaceAiControls(true, true);
    }
}
