package app.lightmove.api.core.email.service;

import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.wording.service.Wording;
import app.lightmove.api.core.wording.service.WordingCatalogue;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.stereotype.Component;

/** Email words through the live wording release, read as each email is written. */
@Component
@RequiredArgsConstructor
public class ServedEmailWords implements EmailWords, SmartInitializingSingleton {

    private final Wording wording;
    private final WordingCatalogue catalogue;

    @Override
    public String template(EmailWording text) {
        return wording.text(text.key());
    }

    /** Refuses to boot rather than fail an email at send time: every text must be catalogued. */
    @Override
    public void afterSingletonsInstantiated() {
        List<String> missing = catalogue.missing(Arrays.stream(EmailWording.values()).map(EmailWording::key).toList());
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Email texts missing from wording/email.catalogue.json, regenerate it "
                    + "(UPDATE_WORDING_CATALOGUE=1): " + String.join(", ", missing));
        }
    }
}
