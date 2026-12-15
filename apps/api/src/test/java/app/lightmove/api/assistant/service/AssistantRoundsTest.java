package app.lightmove.api.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import app.lightmove.api.assistant.model.AssistantRoundFailed;
import app.lightmove.api.assistant.tool.TurnRecorder;
import com.google.genai.errors.ClientException;
import com.google.genai.types.GenerateContentResponseUsageMetadata;
import java.io.InterruptedIOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.api.CallAdvisorChain;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.google.genai.metadata.GoogleGenAiUsage;

class AssistantRoundsTest {

    private final TurnRecorder recorder = new TurnRecorder(step -> { });
    private final ChatClientRequest request = mock(ChatClientRequest.class);
    private final CallAdvisorChain chain = mock(CallAdvisorChain.class);
    private final CallAdvisorChain rest = mock(CallAdvisorChain.class);
    private final ExecutorService modelCalls = Executors.newCachedThreadPool(Thread.ofPlatform().daemon().factory());

    @AfterEach
    void stopModelCalls() {
        modelCalls.shutdownNow();
    }

    @Test
    @DisplayName("a round the connection lost is asked once more, and its answer is the round's")
    void asksARoundThatTimedOutAgain() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenThrow(timedOut()).thenReturn(answering("Four utilities", 100, 20));

        ChatClientResponse response = rounds.adviseCall(request, chain);

        assertThat(response.chatResponse().getResult().getOutput().getText()).isEqualTo("Four utilities");
        verify(rest, times(2)).nextCall(request);
    }

    @Test
    @DisplayName("a round the provider throttled is asked again")
    void asksAThrottledRoundAgain() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenThrow(throttled()).thenReturn(answering("Four utilities", 100, 20));

        ChatClientResponse response = rounds.adviseCall(request, chain);

        assertThat(response.chatResponse().getResult().getOutput().getText()).isEqualTo("Four utilities");
        assertThat(recorder.roundTimings().reAsked()).isEqualTo(1);
    }

    @Test
    @DisplayName("an attempt the model has not answered within the round's patience is left and asked again")
    void leavesAnAttemptThatOutlastsItsPatience() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2), Duration.ofMillis(50));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request))
                .thenAnswer(call -> {
                    Thread.sleep(5_000);
                    return answering("too late", 100, 20);
                })
                .thenReturn(answering("Four utilities", 100, 20));

        ChatClientResponse response = rounds.adviseCall(request, chain);

        assertThat(response.chatResponse().getResult().getOutput().getText()).isEqualTo("Four utilities");
    }

    @Test
    @DisplayName("a round's last attempt is waited for past its patience")
    void waitsForTheLastAttempt() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2), Duration.ofMillis(50));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request))
                .thenThrow(timedOut())
                .thenThrow(timedOut())
                .thenAnswer(call -> {
                    Thread.sleep(200);
                    return answering("A long list", 100, 20);
                });

        ChatClientResponse response = rounds.adviseCall(request, chain);

        assertThat(response.chatResponse().getResult().getOutput().getText()).isEqualTo("A long list");
    }

    @Test
    @DisplayName("a round that loses its connection on every attempt fails")
    void givesUpAfterTheLastTimeout() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenThrow(timedOut());

        assertThatThrownBy(() -> rounds.adviseCall(request, chain)).isInstanceOf(AssistantRoundFailed.class);

        verify(rest, times(3)).nextCall(request);
    }

    @Test
    @DisplayName("a round the model refused fails without being asked again")
    void doesNotRepeatARefusal() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenThrow(new IllegalArgumentException("bad request"));

        assertThatThrownBy(() -> rounds.adviseCall(request, chain)).isInstanceOf(AssistantRoundFailed.class)
                .hasCauseInstanceOf(IllegalArgumentException.class);

        verify(rest, times(1)).nextCall(request);
    }

    @Test
    @DisplayName("no round starts once the answer has passed its deadline")
    void startsNoRoundPastTheDeadline() {
        AssistantRounds rounds = roundsWith(Duration.ZERO);

        assertThatThrownBy(() -> rounds.adviseCall(request, chain))
                .isInstanceOfSatisfying(AssistantRoundFailed.class,
                        failed -> assertThat(failed.isPastDeadline()).isTrue());

        verify(chain, never()).copy(any());
    }

    @Test
    @DisplayName("a round whose retry the deadline refused failed for want of time, with its cause kept")
    void readsARetryTheDeadlineRefusedAsPastTheDeadline() {
        when(chain.copy(any())).thenReturn(rest);
        when(rest.nextCall(request)).thenAnswer(call -> {
            Thread.sleep(1_500);
            throw timedOut();
        });
        AssistantRounds rounds = roundsWith(Duration.ofSeconds(1));

        assertThatThrownBy(() -> rounds.adviseCall(request, chain))
                .isInstanceOfSatisfying(AssistantRoundFailed.class,
                        failed -> assertThat(failed.isPastDeadline()).isTrue())
                .hasRootCauseInstanceOf(InterruptedIOException.class);

        verify(rest, times(1)).nextCall(request);
    }

    @Test
    @DisplayName("an answer's tokens are the sum of its rounds")
    void countsEachRoundsTokens() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenReturn(answering("searching", 100, 20), answering("done", 300, 40));

        rounds.adviseCall(request, chain);
        rounds.adviseCall(request, chain);

        assertThat(recorder.spend().model()).isEqualTo("gemini-2.5-flash");
        assertThat(recorder.spend().inputTokens()).isEqualTo(400);
        assertThat(recorder.spend().outputTokens()).isEqualTo(60);
        assertThat(recorder.roundTimings().rounds()).isEqualTo(2);
    }

    @Test
    @DisplayName("an answer keeps its first round's context, its largest, and the tokens the provider had cached")
    void keepsEachRoundsContext() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenReturn(answering(geminiUsage(5_200, 40, null)),
                answering(geminiUsage(9_800, 60, 4_096)), answering(geminiUsage(7_000, 30, 4_096)));

        rounds.adviseCall(request, chain);
        rounds.adviseCall(request, chain);
        rounds.adviseCall(request, chain);

        assertThat(recorder.contextTokens().first()).isEqualTo(5_200);
        assertThat(recorder.contextTokens().peak()).isEqualTo(9_800);
        assertThat(recorder.contextTokens().cached()).isEqualTo(8_192);
        assertThat(recorder.spend().inputTokens()).isEqualTo(22_000);
    }

    @Test
    @DisplayName("a provider that says nothing of its cache leaves the cached tokens unknown, not zero")
    void leavesAnUnreportedCacheUnknown() {
        AssistantRounds rounds = roundsWith(Duration.ofMinutes(2));
        when(chain.copy(rounds)).thenReturn(rest);
        when(rest.nextCall(request)).thenReturn(answering("done", 300, 40));

        rounds.adviseCall(request, chain);

        assertThat(recorder.contextTokens().first()).isEqualTo(300);
        assertThat(recorder.contextTokens().cached()).isNull();
    }

    private static GoogleGenAiUsage geminiUsage(int promptTokens, int outputTokens, Integer cachedTokens) {
        GenerateContentResponseUsageMetadata.Builder metadata = GenerateContentResponseUsageMetadata.builder()
                .promptTokenCount(promptTokens)
                .candidatesTokenCount(outputTokens);
        if (cachedTokens != null) {
            metadata.cachedContentTokenCount(cachedTokens);
        }
        return GoogleGenAiUsage.from(metadata.build());
    }

    private static ChatClientResponse answering(Usage usage) {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage("searching"))),
                ChatResponseMetadata.builder().usage(usage).build());
        return ChatClientResponse.builder().chatResponse(response).build();
    }

    private AssistantRounds roundsWith(Duration answerDeadline) {
        return roundsWith(answerDeadline, Duration.ofSeconds(30));
    }

    private AssistantRounds roundsWith(Duration answerDeadline, Duration patience) {
        return new AssistantRounds(recorder, "gemini-2.5-flash", answerDeadline, patience, modelCalls);
    }

    private static RuntimeException throttled() {
        return new RuntimeException("Failed to generate content",
                new ClientException(429, "RESOURCE_EXHAUSTED", "Resource exhausted. Please try again later."));
    }

    private static RuntimeException timedOut() {
        return new RuntimeException("Failed to generate content",
                new IllegalStateException("Failed to execute HTTP request.", new InterruptedIOException("timeout")));
    }

    private static ChatClientResponse answering(String text, int inputTokens, int outputTokens) {
        ChatResponse response = new ChatResponse(List.of(new Generation(new AssistantMessage(text))),
                ChatResponseMetadata.builder().usage(new DefaultUsage(inputTokens, outputTokens)).build());
        return ChatClientResponse.builder().chatResponse(response).build();
    }
}
