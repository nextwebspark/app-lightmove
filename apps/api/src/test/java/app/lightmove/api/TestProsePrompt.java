package app.lightmove.api;

import app.lightmove.api.core.llm.model.PreparedPrompt;
import app.lightmove.api.core.llm.model.PromptCallSpec;
import app.lightmove.api.core.llm.model.PromptGuardSpec;
import app.lightmove.api.core.llm.service.LlmCallPolicy;
import app.lightmove.api.core.llm.service.PromptCalls;
import java.util.function.Consumer;
import org.springframework.ai.chat.client.ChatClient;

/**
 * A prose call through the seams a feature would use, on {@code prompts/prose-fixture.st}, which only the tests ship:
 * no production prompt has answered in prose since the shortlist verdict was removed (#1470).
 */
public final class TestProsePrompt {

    public static final String PROMPT_ID = "prose-fixture";

    private static final PromptCallSpec SYSTEM_PROMPT = PromptCallSpec.prose(PROMPT_ID);

    private final ChatClient chatClient;
    private final PromptCalls prompts;
    private final LlmCallPolicy llmCalls;
    private final Consumer<ChatClient.AdvisorSpec> guardedAdvisors;

    public TestProsePrompt(ChatClient chatClient, PromptCalls prompts, LlmCallPolicy llmCalls) {
        this.chatClient = chatClient;
        this.prompts = prompts;
        this.llmCalls = llmCalls;
        this.guardedAdvisors = llmCalls.forPrompt(PromptGuardSpec.prose(PROMPT_ID));
    }

    public String ask(String question) {
        PreparedPrompt prompt = prompts.prepare(SYSTEM_PROMPT);
        String answer = chatClient.prompt()
                .advisors(guardedAdvisors.andThen(prompt.attribution()))
                .options(prompt.options())
                .system(prompt.systemText())
                .user(user -> user.text("Question: {question}").param("question", question))
                .call()
                .content();
        return llmCalls.requireModelAnswer(PROMPT_ID, answer);
    }
}
