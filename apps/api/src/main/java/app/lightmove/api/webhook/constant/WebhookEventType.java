package app.lightmove.api.webhook.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.security.apikey.ApiKeyScope;
import java.util.Arrays;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/**
 * What an endpoint may hear about. None carries a note, a document, a task or a contact. Each names the scope a key
 * reads it under: an event says no more than the read of the record it is about.
 */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum WebhookEventType implements ApiValueEnum {

    CANDIDATE_STATUS_CHANGED("candidate.status_changed", ApiKeyScope.CANDIDATES_READ),
    CANDIDATE_ADDED("candidate.added", ApiKeyScope.CANDIDATES_READ),
    CANDIDATE_REMOVED("candidate.removed", ApiKeyScope.CANDIDATES_READ),
    COMPANY_STAGE_CHANGED("company.stage_changed", ApiKeyScope.COMPANIES_READ),
    POSITION_CREATED("position.created", ApiKeyScope.PROJECTS_READ);

    /** The one an admin's "Send test event" sends, to whichever endpoint, whatever it hears about. */
    public static final String TEST = "webhook.test";

    private final String value;
    private final ApiKeyScope readScope;

    public static Optional<WebhookEventType> ofValue(String value) {
        return Arrays.stream(values()).filter(type -> type.value.equals(value)).findFirst();
    }
}
