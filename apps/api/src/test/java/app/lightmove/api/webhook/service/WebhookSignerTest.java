package app.lightmove.api.webhook.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Our signatures verify with any Standard Webhooks library: the specification's own example, byte for byte. */
class WebhookSignerTest {

    @Test
    @DisplayName("signs the Standard Webhooks example exactly as the specification does")
    void matchesTheSpecificationsExample() {
        assertThat(WebhookSigner.sign("whsec_MfKQ9r8GKYqrTwjUPD8ILPZIo2LaLaSw", "msg_p5jXN8AQM9LWM0D4loKWxJek",
                1614265330L, "{\"test\": 2432232314}".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("v1,g0hM9SsE+OTPJTGt/tmIKtSyZlE3uFJELVlNIOLJ1OE=");
    }

    @Test
    @DisplayName("a new secret is a whsec_ secret, never the same twice, and nothing else is signed with")
    void makesSecrets() {
        String secret = WebhookSigner.newSecret();
        assertThat(secret).startsWith("whsec_").isNotEqualTo(WebhookSigner.newSecret());
        assertThatThrownBy(() -> WebhookSigner.sign("not-a-secret", "id", 1L, new byte[0]))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
