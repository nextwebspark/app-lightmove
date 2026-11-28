package app.lightmove.api.publicapi.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import java.util.Arrays;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Every handoff's address, pinned to what the SPA opens: a route of routes.tsx and the drawer's companions. */
class HandoffLinksTest {

    private static final UUID POSITION = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    private static final UUID EXECUTIVE = UUID.fromString("00000000-0000-0000-0000-00000000000b");
    private static final UUID COMPANY = UUID.fromString("00000000-0000-0000-0000-00000000000c");

    private final HandoffLinks links = HandoffLinks.at("https://beta.uncava.com");

    @Test
    @DisplayName("each action opens its screen")
    void eachActionOpensItsScreen() {
        String position = "https://beta.uncava.com/projects/" + POSITION;
        String drawer = position + "/pipeline?candidate=" + EXECUTIVE;
        assertThat(url(HandoffAction.OPEN_POSITION, null)).isEqualTo(position);
        assertThat(url(HandoffAction.OPEN_EXECUTIVE, null)).isEqualTo(drawer);
        assertThat(url(HandoffAction.REMOVE_EXECUTIVE, null)).isEqualTo(drawer);
        assertThat(url(HandoffAction.SEND_EMAIL, null)).isEqualTo(drawer + "&section=outreach");
        assertThat(url(HandoffAction.BOOK_MEETING, null)).isEqualTo(drawer + "&section=meetings");
        assertThat(url(HandoffAction.FIND_CONTACT, null)).isEqualTo(drawer + "&section=contact");
        assertThat(url(HandoffAction.OPEN_COMPANY, TriageCompanyStatus.SHORTLISTED))
                .isEqualTo(position + "/companies/shortlisted?company=" + COMPANY);
        assertThat(url(HandoffAction.ENROL_IN_SEQUENCE, null)).isEqualTo(position + "/outreach/sequences");
        assertThat(url(HandoffAction.IMPORT_SPREADSHEET, null)).isEqualTo(position + "/companies/universe?import=1");
    }

    @Test
    @DisplayName("the documented list of actions is the enum's")
    void tokensAreTheEnums() {
        assertThat(HandoffAction.TOKENS)
                .isEqualTo(String.join(", ", Arrays.stream(HandoffAction.values()).map(HandoffAction::value).toList()));
    }

    private String url(HandoffAction action, TriageCompanyStatus stage) {
        return links.url(action, POSITION, EXECUTIVE, COMPANY, stage);
    }
}
