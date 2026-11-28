package app.lightmove.api.publicapi.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * Where in Uncava a person finishes what a key or an agent may not do itself: sending an email, booking a call, looking
 * up contacts, removing an executive over MCP, an import that enriches. Each names the record it needs.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum HandoffAction implements ApiValueEnum {

    OPEN_POSITION("open_position", HandoffTarget.POSITION, "Open the position in Uncava"),
    OPEN_EXECUTIVE("open_executive", HandoffTarget.EXECUTIVE, "Open the executive in Uncava"),
    OPEN_COMPANY("open_company", HandoffTarget.COMPANY, "Open the company in Uncava"),
    SEND_EMAIL("send_email", HandoffTarget.EXECUTIVE, "Email the executive from Uncava"),
    BOOK_MEETING("book_meeting", HandoffTarget.EXECUTIVE, "Book a call with the executive in Uncava"),
    FIND_CONTACT("find_contact", HandoffTarget.EXECUTIVE, "Find the executive's email or phone in Uncava"),
    REMOVE_EXECUTIVE("remove_executive", HandoffTarget.EXECUTIVE, "Remove the executive from the position in Uncava"),
    ENROL_IN_SEQUENCE("enrol_in_sequence", HandoffTarget.POSITION, "Enrol executives in an outreach sequence in Uncava"),
    IMPORT_SPREADSHEET("import_spreadsheet", HandoffTarget.POSITION, "Import a spreadsheet into the position in Uncava");

    private final String value;
    private final HandoffTarget target;
    private final String label;

    /** Every action's token, for a tool's description and a route's parameter; a test holds it to the constants. */
    public static final String TOKENS = "open_position, open_executive, open_company, send_email, book_meeting, "
            + "find_contact, remove_executive, enrol_in_sequence, import_spreadsheet";

    public enum HandoffTarget { POSITION, EXECUTIVE, COMPANY }
}
