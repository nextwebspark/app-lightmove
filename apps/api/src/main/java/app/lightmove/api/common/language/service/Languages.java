package app.lightmove.api.common.language.service;

import app.lightmove.api.common.language.constant.Language;
import app.lightmove.api.common.language.constant.LanguageStatus;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Which languages a reader may be given here, and the language a request or a stored choice comes to. */
@Component
public class Languages {

    private final List<Language> shown;

    @Autowired
    public Languages(LightMoveProperties properties) {
        this(properties.languages().showHidden());
    }

    public Languages(boolean showHidden) {
        this.shown = Arrays.stream(Language.values())
                .filter(language -> showHidden || language.status() != LanguageStatus.HIDDEN)
                .toList();
    }

    public List<Language> shown() {
        return shown;
    }

    public boolean isShown(Language language) {
        return shown.contains(language);
    }

    /** A stored or requested code, when it names a language shown here; anything else is "not chosen". */
    public Optional<Language> shownOf(String code) {
        return Language.ofCode(code).filter(this::isShown);
    }

    /** The first shown language a browser asks for, by its weights; English when it asks for none of them. */
    public Language fromAcceptLanguage(String header) {
        if (!StringUtils.hasText(header)) {
            return Language.EN;
        }
        List<Locale.LanguageRange> ranges;
        try {
            ranges = Locale.LanguageRange.parse(header);
        } catch (IllegalArgumentException malformed) {
            return Language.EN;
        }
        return ranges.stream()
                .filter(range -> range.getWeight() > 0)
                .map(range -> range.getRange().split("-", 2)[0])
                .map(this::shownOf)
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(Language.EN);
    }

    /** A person's or a workspace's choice: blank is "not chosen", anything else must be a language shown here. */
    public Optional<Language> requireChoosable(String code, String field) {
        if (!StringUtils.hasText(code)) {
            return Optional.empty();
        }
        return Optional.of(shownOf(code).orElseThrow(
                () -> ApiException.withField(ErrorCode.VALIDATION_FAILED, field, "Pick a language from the list")));
    }
}
