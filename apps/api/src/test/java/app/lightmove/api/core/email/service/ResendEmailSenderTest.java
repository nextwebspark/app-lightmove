package app.lightmove.api.core.email.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import app.lightmove.api.core.config.EmailSettings;
import app.lightmove.api.core.config.ResendSettings;
import app.lightmove.api.core.email.model.EmailMessage;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class ResendEmailSenderTest {

    private static final String ONE_CLICK = "https://beta.uncava.com/api/v1/privacy/links/s70p/opt-out";

    private MockRestServiceServer resend;
    private ResendEmailSender sender;

    @BeforeEach
    void bindToAMockResend() {
        RestClient.Builder builder = RestClient.builder();
        resend = MockRestServiceServer.bindTo(builder).build();
        sender = new ResendEmailSender(new EmailSettings("resend", "Uncava", "noreply@uncava.com",
                "privacy@uncava.com", new ResendSettings("re_test", "https://resend.test"), null), builder);
    }

    @Test
    @DisplayName("mail to a candidate carries RFC 8058's one-click List-Unsubscribe pair")
    void candidateMailCarriesOneClickUnsubscribe() {
        resend.expect(requestTo("https://resend.test/emails"))
                .andExpect(jsonPath("$.headers['List-Unsubscribe']").value("<" + ONE_CLICK + ">"))
                .andExpect(jsonPath("$.headers['List-Unsubscribe-Post']").value("List-Unsubscribe=One-Click"))
                .andRespond(withSuccess());

        boolean sent = sender.trySend(new EmailMessage("dana@x.ae", "How Meridian holds your details", "<p>x</p>",
                "x").withOneClickUnsubscribe(ONE_CLICK));

        assertThat(sent).isTrue();
        resend.verify();
    }

    @Test
    @DisplayName("sign-in and staff mail carries no unsubscribe header")
    void accountMailCarriesNoHeaders() {
        resend.expect(requestTo("https://resend.test/emails"))
                .andExpect(jsonPath("$", Matchers.not(Matchers.hasKey("headers"))))
                .andRespond(withSuccess());

        assertThat(sender.trySend(new EmailMessage("nadia@x.ae", "Reset your password", "<p>x</p>", "x"))).isTrue();
        resend.verify();
    }
}
