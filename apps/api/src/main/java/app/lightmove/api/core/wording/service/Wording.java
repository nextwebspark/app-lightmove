package app.lightmove.api.core.wording.service;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.core.reload.PlatformConfigListener;
import app.lightmove.api.core.reload.ReloadableSnapshot;
import app.lightmove.api.core.wording.constant.WordingSurface;
import app.lightmove.api.core.wording.model.LiveWording;
import app.lightmove.api.core.wording.model.ServedWording;
import app.lightmove.api.core.wording.model.WordingEntry;
import app.lightmove.api.core.wording.model.WordingTranslation;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The wording every reader gets right now: the live release's edits over the shipped text, held in memory until a
 * publish or a roll back drops it. Never the reason a screen or an email fails: with the release unreadable, the
 * shipped text serves.
 */
@Component
public class Wording implements PlatformConfigListener {

    public static final String SCOPE = "wording";

    /** The workspace's mode, which a translation may choose its words by where a noun changes with grammar. */
    public static final String WORKSPACE_MODE = "mode";

    private static final Duration RETRY_AFTER_FAILED_READ = Duration.ofSeconds(30);

    private final WordingCatalogue catalogue;
    private final WordingTranslations translations;
    private final WordingStore store;
    private final ReloadableSnapshot<ServedWording> served;

    public Wording(WordingCatalogue catalogue, WordingTranslations translations, WordingStore store,
                   PlatformTransactionManager transactionManager, Clock clock) {
        this.catalogue = catalogue;
        this.translations = translations;
        this.store = store;
        // On its own connection, as ApplicationVariables reads: a failed read must not abort the caller's transaction.
        TransactionTemplate ownTransaction = new TransactionTemplate(transactionManager);
        ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        ownTransaction.setReadOnly(true);
        this.served = new ReloadableSnapshot<>("wording release", "shipped wording",
                () -> servedFrom(ownTransaction.execute(status -> store.live())), servedFrom(LiveWording.SHIPPED),
                RETRY_AFTER_FAILED_READ, clock);
    }

    public ServedWording served() {
        return served.get();
    }

    /** The text as it serves now: an unknown key is a bug in the caller, never a reader's problem to see. */
    public String text(String key) {
        WordingEntry entry = catalogue.entry(key)
                .orElseThrow(() -> new IllegalArgumentException("No wording " + key + " in the catalogue"));
        String edited = served().texts().getOrDefault(entry.surface(), Map.of()).get(key);
        return edited != null ? edited : entry.shippedText();
    }

    public String text(String key, Map<String, String> values) {
        return WordingPlaceholders.fill(text(key), values);
    }

    /**
     * The text in {@code language}: its translation while that names no argument the English lacks beyond the
     * workspace's {@code mode}, else the English as it serves now. A translation of older English still serves.
     */
    public String text(String key, Language language) {
        if (language == Language.EN) {
            return text(key);
        }
        WordingEntry entry = catalogue.entry(key)
                .orElseThrow(() -> new IllegalArgumentException("No wording " + key + " in the catalogue"));
        return translations.of(language, key)
                .map(WordingTranslation::text)
                .filter(translated -> servesFor(entry, translated))
                .orElseGet(() -> text(key));
    }

    /** A translation its values do not fit (a plural given no number) gives way to the English, never to an error. */
    public String text(String key, Language language, Map<String, ?> values) {
        try {
            return WordingPlaceholders.fill(text(key, language), language, values);
        } catch (IllegalArgumentException unfit) {
            return WordingPlaceholders.fill(text(key), Language.EN, values);
        }
    }

    /** The live release as stored now, past the cache: what a screen that has just written one must show. */
    public LiveWording storedLive() {
        return store.live();
    }

    @Override
    public String scope() {
        return SCOPE;
    }

    @Override
    public void reload() {
        served.drop();
    }

    private static boolean servesFor(WordingEntry entry, String translated) {
        // A text that ships with literal braces (a template's {{#tags}}) keeps the right to them in every language.
        if (WordingPlaceholders.hasStrayBrace(translated) && !WordingMessages.choosesWords(translated)
                && !WordingPlaceholders.hasStrayBrace(entry.shippedText())) {
            return false;
        }
        if (WordingMessages.choosesWords(translated) && WordingMessages.quotesSyntax(translated)) {
            return false;
        }
        Set<String> allowed = new HashSet<>(entry.placeholders());
        allowed.add(WORKSPACE_MODE);
        return allowed.containsAll(WordingPlaceholders.of(translated));
    }

    private ServedWording servedFrom(LiveWording live) {
        Map<WordingSurface, Map<String, String>> texts = new EnumMap<>(WordingSurface.class);
        for (WordingSurface surface : WordingSurface.values()) {
            texts.put(surface, new TreeMap<>());
        }
        live.overrides().forEach((key, override) -> catalogue.entry(key)
                .flatMap(entry -> WordingPlaceholders.servingEdit(entry, override).map(text -> Map.entry(entry, text)))
                .ifPresent(edit -> texts.get(edit.getKey().surface()).put(key, edit.getValue())));
        Map<String, String> screens = texts.get(WordingSurface.SCREENS);
        String tag = "w" + live.version() + "-"
                + WordingCatalogue.sha256(screens.toString()).substring(0, 16);
        texts.replaceAll((surface, byKey) -> Map.copyOf(byKey));
        return new ServedWording(live.version(), Map.copyOf(texts), tag);
    }
}
