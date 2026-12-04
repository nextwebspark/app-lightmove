package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.workspace.constant.WorkspaceMode;

/** The words a report takes from the workspace's mode, as the screens do ({@code useWorkspaceVocabulary}). */
final class ReportWording {

    private ReportWording() {
    }

    /** Who the position is for: a business unit of the firm's own company, or an agency's client. */
    static String clientLabel(WorkspaceMode mode) {
        return mode == WorkspaceMode.AGENCY ? "Client" : "Business unit";
    }
}
