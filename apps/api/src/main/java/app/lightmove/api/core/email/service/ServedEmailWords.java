package app.lightmove.api.core.email.service;

import app.lightmove.api.core.email.constant.EmailWording;
import app.lightmove.api.core.wording.service.Wording;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Email words through the live wording release, read as each email is written. */
@Component
@RequiredArgsConstructor
public class ServedEmailWords implements EmailWords {

    private final Wording wording;

    @Override
    public String template(EmailWording text) {
        return wording.text(text.key());
    }
}
