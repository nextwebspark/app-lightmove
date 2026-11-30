package app.lightmove.api.candidate.constant;

import app.lightmove.api.common.constant.ApiValueEnum;
import java.util.List;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.Accessors;

/** A privacy email whose words the firm may make its own (#1477), with Uncava's words and the variables it fills. */
@Getter
@Accessors(fluent = true)
@RequiredArgsConstructor
public enum PrivacyEmailKind implements ApiValueEnum {

    /** Default words: docs/gdpr/client-message-templates.md A.5. */
    CONSENT_RENEWAL("consent_renewal",
            "Your consent to keep your details ends on {{endsOn}}",
            """
            Dear {{firstName}},

            On {{agreedOn}} you agreed that {{firmName}} could keep your details on file for future roles. That consent \
            ends on {{endsOn}}.

            Would you like us to keep them for another {{months}} months? If you don't answer, your consent ends on that \
            day and nothing else changes.""",
            List.of("firstName", "firmName", "agreedOn", "endsOn", "months"));

    private final String value;
    private final String defaultSubject;
    private final String defaultBody;
    private final List<String> variables;
}
