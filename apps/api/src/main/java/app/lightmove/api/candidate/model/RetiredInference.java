package app.lightmove.api.candidate.model;

import java.util.Collection;

/**
 * The two `ai_inferred_fields` keys no model writes any more (#1468). V263 cleared them, but a revision still serving
 * while it ran could flag one again, so a value under either key is still a guess and never leaves as a person's.
 */
public final class RetiredInference {

    public static final String GENDER = "gender";
    public static final String NATIONALITY = "nationality";

    private RetiredInference() {
    }

    public static boolean isGuessed(Collection<String> aiInferredFields, String key) {
        return aiInferredFields != null && aiInferredFields.contains(key);
    }
}
