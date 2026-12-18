package app.lightmove.api.assistant.tool;

import app.lightmove.api.assistant.constant.AnswerOutcome;
import app.lightmove.api.assistant.model.AssistantHandoff;
import app.lightmove.api.assistant.model.AssistantProposal;
import app.lightmove.api.assistant.model.ProposedChange;
import app.lightmove.api.assistant.model.AssistantQuestion;
import app.lightmove.api.assistant.model.AssistantStep;
import app.lightmove.api.assistant.model.AssistantStepEvent;
import app.lightmove.api.assistant.model.ContextTokens;
import app.lightmove.api.assistant.model.ModelSpend;
import app.lightmove.api.assistant.model.RoundTimings;
import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import app.lightmove.api.universe.service.UniverseToolListener;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.extern.slf4j.Slf4j;

/**
 * What the tools did during one ask: the steps they reported, the companies they found or researched
 * by name, and the card they proposed. Each step
 * change is passed on as it happens, so the panel can show it live; the whole record is saved with
 * the answer. Every method is synchronized, since the tools of one model round run side by side; the
 * panel is told outside the lock, so a slow reader never holds up another tool's step.
 */
@Slf4j
public class TurnRecorder implements UniverseToolListener {

    private final List<AssistantStep> steps = new ArrayList<>();
    private final Map<Integer, Long> openStepStartedAt = new HashMap<>();
    private final Consumer<AssistantStepEvent> onStep;
    private final Consumer<AssistantProposal> onProposal;
    private final Set<String> foundAccountIds = new LinkedHashSet<>();
    private final Map<String, CapturedCompanyDetails> researched = new LinkedHashMap<>();
    private final Map<String, CapturedCompanyDetails> remembered = new LinkedHashMap<>();
    private final Map<String, String> operatedBrands = new LinkedHashMap<>();
    private final Set<String> skillsUsed = new LinkedHashSet<>();
    private boolean namesLookedUp;
    private int vendorSearches;
    private AssistantProposal proposal;

    /** As many changes as a person can read and confirm at once; the model is told to ask for fewer. */
    public static final int MAX_PROPOSED_CHANGES = 20;
    public static final int MAX_HANDOFFS = 5;

    private final List<ProposedChange> proposedChanges = new ArrayList<>();
    private final List<AssistantHandoff> handoffs = new ArrayList<>();
    private ModelSpend spend = ModelSpend.NONE;
    private RoundTimings roundTimings = RoundTimings.NONE;
    private ContextTokens contextTokens = ContextTokens.NONE;
    private AnswerOutcome outcome = AnswerOutcome.FAILED;
    private long toolStepMsTotal;
    private List<AssistantQuestion> questions = List.of();

    public TurnRecorder(Consumer<AssistantStepEvent> onStep) {
        this(onStep, proposal -> { });
    }

    /** {@code onProposal} hears the card the moment it is made, before the model writes its answer. */
    public TurnRecorder(Consumer<AssistantStepEvent> onStep, Consumer<AssistantProposal> onProposal) {
        this.onStep = onStep;
        this.onProposal = onProposal;
    }

    @Override
    public int startStep(String label) {
        int index;
        synchronized (this) {
            steps.add(new AssistantStep(label, null));
            index = steps.size() - 1;
            openStepStartedAt.put(index, System.nanoTime());
        }
        onStep.accept(new AssistantStepEvent(index, label, null, false));
        return index;
    }

    @Override
    public void finishStep(int index, String detail) {
        String label;
        Long startedAt;
        synchronized (this) {
            label = steps.get(index).label();
            steps.set(index, new AssistantStep(label, detail));
            startedAt = openStepStartedAt.remove(index);
        }
        if (startedAt != null) {
            long tookMs = (System.nanoTime() - startedAt) / 1_000_000;
            synchronized (this) {
                toolStepMsTotal += tookMs;
            }
            // Never the label: "Looking for <full name>" names a person, and Cloud Logging outlives an erasure.
            log.info("Assistant step {} took {}ms", index, tookMs);
        }
        onStep.accept(new AssistantStepEvent(index, label, detail, true));
    }

    /** True the first time only: an answer looks names up once, because every lookup is billed. */
    public synchronized boolean startNameLookup() {
        boolean first = !namesLookedUp;
        namesLookedUp = true;
        return first;
    }

    @Override
    public synchronized void found(Collection<String> apolloAccountIds) {
        foundAccountIds.addAll(apolloAccountIds);
    }

    public synchronized List<String> foundAccountIds() {
        return List.copyOf(foundAccountIds);
    }

    @Override
    public synchronized void countVendorSearches(int searches) {
        vendorSearches += searches;
    }

    /** Billed Bright Data searches this answer made — what its audit event records. */
    public synchronized int vendorSearches() {
        return vendorSearches;
    }

    public synchronized void usedSkill(String skill) {
        skillsUsed.add(skill);
    }

    /** Every playbook this answer loaded, in order, each once — what its audit event records. */
    public synchronized List<String> skillsUsed() {
        return List.copyOf(skillsUsed);
    }

    @Override
    public synchronized void researched(String linkedinSlug, CapturedCompanyDetails details) {
        researched.put(linkedinSlug, details);
    }

    public synchronized Map<String, CapturedCompanyDetails> researched() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(researched));
    }

    /**
     * A page an earlier answer of this chat researched, so its company can be proposed again. Kept apart
     * from {@link #researched()}: a remembered company was not found by this answer and must not be
     * carded unasked.
     */
    public synchronized void remember(String linkedinSlug, CapturedCompanyDetails details) {
        remembered.put(linkedinSlug, details);
    }

    /** Every page this answer may card: its own research, then what earlier answers researched. */
    public synchronized Map<String, CapturedCompanyDetails> proposablePages() {
        Map<String, CapturedCompanyDetails> pages = new LinkedHashMap<>(remembered);
        pages.putAll(researched);
        return Collections.unmodifiableMap(pages);
    }

    /** Records that the company under {@code companyKey} runs {@code brand} locally, as a franchise partner does. */
    @Override
    public synchronized void operates(String companyKey, String brand) {
        operatedBrands.put(companyKey, brand);
    }

    public synchronized Map<String, String> operatedBrands() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(operatedBrands));
    }

    /**
     * A change for the person to confirm under the answer. A second proposal for the same capability and target
     * replaces the first, so the person never confirms two contradicting changes at once.
     */
    public synchronized boolean proposeChange(ProposedChange change) {
        proposedChanges.removeIf(held -> held.capability().equals(change.capability())
                && held.targetId().equals(change.targetId()));
        if (proposedChanges.size() >= MAX_PROPOSED_CHANGES) {
            return false;
        }
        proposedChanges.add(change);
        return true;
    }

    public synchronized List<ProposedChange> proposedChanges() {
        return List.copyOf(proposedChanges);
    }

    /** A link under the answer; the same address twice is one link, and an answer holds a few at most. */
    public synchronized boolean handOff(AssistantHandoff handoff) {
        if (handoffs.stream().anyMatch(held -> held.url().equals(handoff.url()))) {
            return true;
        }
        if (handoffs.size() >= MAX_HANDOFFS) {
            return false;
        }
        handoffs.add(handoff);
        return true;
    }

    public synchronized List<AssistantHandoff> handoffs() {
        return List.copyOf(handoffs);
    }

    public void propose(AssistantProposal proposal) {
        synchronized (this) {
            this.proposal = proposal;
        }
        onProposal.accept(proposal);
    }

    public synchronized void spent(String model, Integer inputTokens, Integer outputTokens) {
        spend = spend.plus(model, inputTokens, outputTokens);
    }

    public synchronized void roundTook(long roundMs, int attemptsReAsked) {
        roundTimings = roundTimings.plus(roundMs, attemptsReAsked);
    }

    /** One round's prompt, and the part of it the provider read from its cache: null where it did not say. */
    public synchronized void contextSent(Integer promptTokens, Long cachedTokens) {
        contextTokens = contextTokens.plus(promptTokens, cachedTokens);
    }

    public synchronized ContextTokens contextTokens() {
        return contextTokens;
    }

    public synchronized void endedAs(AnswerOutcome outcome) {
        this.outcome = outcome;
    }

    /** {@code FAILED} until the answer says otherwise, so an ask that threw reads as failed. */
    public synchronized AnswerOutcome outcome() {
        return outcome;
    }

    public synchronized RoundTimings roundTimings() {
        return roundTimings;
    }

    /** Every step's time added up; steps of one round run side by side, so it can pass the time waited. */
    public synchronized long toolStepMsTotal() {
        return toolStepMsTotal;
    }

    /** The tokens every model call of this answer took — what its turn row records. */
    public synchronized ModelSpend spend() {
        return spend;
    }

    /**
     * Keeps the questions for the card ({@link AssistantQuestions} has already held them to its limits). Only
     * the first set an answer asks is kept; an empty one leaves the answer to carry on without asking.
     */
    public void ask(List<AssistantQuestion> asked) {
        synchronized (this) {
            if (!questions.isEmpty() || asked.isEmpty()) {
                return;
            }
            questions = List.copyOf(asked);
        }
        int step = startStep(asked.size() == 1 ? "Asking you a question" : "Asking you some questions");
        finishStep(step, null);
    }

    public synchronized List<AssistantQuestion> questions() {
        return questions;
    }

    public synchronized boolean askedQuestions() {
        return !questions.isEmpty();
    }

    public synchronized List<AssistantStep> steps() {
        return List.copyOf(steps);
    }

    public synchronized AssistantProposal proposal() {
        return proposal;
    }
}
