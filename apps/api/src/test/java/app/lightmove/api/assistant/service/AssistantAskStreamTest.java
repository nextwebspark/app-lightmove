package app.lightmove.api.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import app.lightmove.api.billing.usage.service.FairUseGuard;
import app.lightmove.api.core.config.AssistantSettings;
import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.core.ratelimit.service.LlmBudgetGuard;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AssistantAskStreamTest {

    private final AssistantService assistant = mock(AssistantService.class);
    private final LlmBudgetGuard budget = mock(LlmBudgetGuard.class);
    private final FairUseGuard fairUse = mock(FairUseGuard.class);

    @Test
    @DisplayName("with the assistant switched off, an ask is refused before any chat, budget or model is touched")
    void refusesEveryAskWhileSwitchedOff() {
        AssistantAskStream stream = streamWith(false);

        assertThatThrownBy(() -> stream.ask(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null,
                "Find utilities"))
                .isInstanceOfSatisfying(ApiException.class,
                        refused -> assertThat(refused.getCode()).isEqualTo(ErrorCode.ASSISTANT_DISABLED));

        verifyNoInteractions(assistant, budget, fairUse);
    }

    private AssistantAskStream streamWith(boolean switchedOn) {
        LightMoveProperties properties = mock(LightMoveProperties.class);
        when(properties.assistant()).thenReturn(new AssistantSettings("gemini-2.5-flash", 0.2, 512, 12, 25, 250, 8,
                10, 5, Duration.ofSeconds(25), 15, Duration.ofSeconds(150), 4, Duration.ofSeconds(12), false,
                switchedOn));
        return new AssistantAskStream(assistant, mock(AssistantThreads.class), budget, fairUse, properties);
    }
}
