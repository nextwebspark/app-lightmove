package app.lightmove.api.assistant.service;

import app.lightmove.api.assistant.constant.AnswerOutcome;
import app.lightmove.api.assistant.model.ContextTokens;
import app.lightmove.api.assistant.model.ModelSpend;
import app.lightmove.api.assistant.model.RoundTimings;
import app.lightmove.api.assistant.tool.TurnRecorder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Each ask's time, rounds and tokens, tagged by the playbooks it loaded and how it ended. The tags are bounded: a
 * playbook is one the assistant ships ({@link SkillStepListener} records no other), an outcome one of five. Never
 * throws: a meter must not cost an answer.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AssistantMeters {

    static final String ANSWERS = "assistant.answers";
    static final String ROUNDS = "assistant.rounds";
    static final String CONTEXT_TOKENS = "assistant.context.tokens";
    static final String TOKENS = "assistant.tokens";

    private static final Duration[] ANSWER_BUCKETS = {Duration.ofSeconds(2), Duration.ofSeconds(5),
            Duration.ofSeconds(10), Duration.ofSeconds(20), Duration.ofSeconds(30), Duration.ofSeconds(60),
            Duration.ofSeconds(90), Duration.ofSeconds(150)};
    private static final double[] ROUND_BUCKETS = {1, 2, 3, 4, 6, 8, 12};
    private static final double[] CONTEXT_BUCKETS = {4_000, 8_000, 16_000, 24_000, 32_000, 48_000, 64_000, 128_000};

    private final MeterRegistry registry;

    public void record(TurnRecorder recorder, long answerMs) {
        try {
            String playbook = playbookOf(recorder.skillsUsed());
            AnswerOutcome outcome = recorder.outcome();
            Timer.builder(ANSWERS)
                    .description("How long an ask took to answer, from the question to the saved turn")
                    .tags("playbook", playbook, "outcome", outcome.name().toLowerCase(Locale.ROOT))
                    .serviceLevelObjectives(ANSWER_BUCKETS)
                    .register(registry)
                    .record(Duration.ofMillis(answerMs));
            RoundTimings timings = recorder.roundTimings();
            if (timings.rounds() > 0) {
                DistributionSummary.builder(ROUNDS)
                        .description("Model rounds one ask took")
                        .tag("playbook", playbook)
                        .serviceLevelObjectives(ROUND_BUCKETS)
                        .register(registry)
                        .record(timings.rounds());
            }
            ContextTokens context = recorder.contextTokens();
            context(playbook, "first", context.first());
            context(playbook, "peak", context.peak());
            ModelSpend spend = recorder.spend();
            tokens(playbook, "input", spend.inputTokens());
            tokens(playbook, "output", spend.outputTokens());
            if (context.cached() != null) {
                tokens(playbook, "cached", context.cached());
            }
        } catch (RuntimeException failed) {
            log.error("The assistant's meters could not be recorded", failed);
        }
    }

    private void context(String playbook, String measure, Integer tokens) {
        if (tokens == null) {
            return;
        }
        DistributionSummary.builder(CONTEXT_TOKENS)
                .description("Prompt tokens one ask sent: its first round, or its largest")
                .baseUnit("tokens")
                .tags("playbook", playbook, "measure", measure)
                .serviceLevelObjectives(CONTEXT_BUCKETS)
                .register(registry)
                .record(tokens);
    }

    private void tokens(String playbook, String kind, int tokens) {
        Counter.builder(TOKENS)
                .description("Tokens the assistant's model calls took; cached is the part of input read from cache")
                .baseUnit("tokens")
                .tags("playbook", playbook, "kind", kind)
                .register(registry)
                .increment(tokens);
    }

    static String playbookOf(List<String> skillsUsed) {
        return skillsUsed.isEmpty() ? "none" : String.join("+", skillsUsed.stream().sorted().distinct().toList());
    }
}
