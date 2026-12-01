package app.lightmove.api.webhook.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** What an endpoint may hear about. None carries a note, a document, a task or a contact. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum WebhookEventType implements ApiValueEnum {

    CANDIDATE_STATUS_CHANGED("candidate.status_changed"),
    CANDIDATE_ADDED("candidate.added"),
    CANDIDATE_REMOVED("candidate.removed"),
    COMPANY_STAGE_CHANGED("company.stage_changed"),
    POSITION_CREATED("position.created");

    /** The one an admin's "Send test event" sends, to whichever endpoint, whatever it hears about. */
    public static final String TEST = "webhook.test";

    private final String value;
}
