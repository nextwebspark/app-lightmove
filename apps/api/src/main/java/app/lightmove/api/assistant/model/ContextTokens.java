package app.lightmove.api.assistant.model;

/**
 * How much context one answer's rounds sent: the first round's prompt (the chat before any tool ran), the largest
 * round's, and the prompt tokens the provider served from its cache, summed. Null where no round reported one.
 */
public record ContextTokens(Integer first, Integer peak, Integer cached) {

    public static final ContextTokens NONE = new ContextTokens(null, null, null);

    public ContextTokens plus(Integer promptTokens, Long cachedTokens) {
        return new ContextTokens(first == null ? promptTokens : first, larger(peak, promptTokens),
                summed(cached, cachedTokens));
    }

    private static Integer summed(Integer cached, Long cachedTokens) {
        if (cachedTokens == null) {
            return cached;
        }
        long total = (cached == null ? 0L : cached) + Math.max(0L, cachedTokens);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    private static Integer larger(Integer peak, Integer promptTokens) {
        if (promptTokens == null) {
            return peak;
        }
        return peak == null ? promptTokens : Math.max(peak, promptTokens);
    }
}
