package app.lightmove.api.confidentialreport.constant;

/** Which logo a report carries: the print copy an admin uploaded, else the workspace's own, else none. */
public enum ReportLogoKind {

    /** Uploaded for reports alone, at print resolution; drawn on its own. */
    PRINT,

    /** The workspace logo from General, drawn small beside the firm's name. */
    WORKSPACE,

    /** No logo file: the firm's name is set as a wordmark. */
    NONE
}
