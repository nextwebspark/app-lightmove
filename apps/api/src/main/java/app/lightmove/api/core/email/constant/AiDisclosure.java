package app.lightmove.api.core.email.constant;

/**
 * What a candidate is told about AI (#1481, C4, DIFC Regulation 10): every privacy email and the privacy page carry it,
 * word for word with the SPA's {@code aiDisclosure.ts}. It states only what {@code AiUse} and the C5 controls make
 * true: AI drafts, a person reviews, no AI verdict. Draft wording until counsel reviews it.
 */
public final class AiDisclosure {

    public static final String SENTENCE = "We use AI tools to help our team summarise your professional background, "
            + "notes and calls, and to draft assessments. A person on our team reviews everything AI drafts, and no "
            + "decision about you is made by AI alone.";

    private AiDisclosure() {
    }
}
