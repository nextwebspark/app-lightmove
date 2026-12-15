package app.lightmove.api.assistant.tool;

import app.lightmove.api.assistant.model.AssistantProposal;
import app.lightmove.api.assistant.model.ProposedCompany;
import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import app.lightmove.api.universe.model.ProposableCompany;
import app.lightmove.api.universe.service.CompanyProposalToolkit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

/**
 * Puts companies in front of the user as a card they tick and file. It writes nothing to the mandate;
 * the card is saved with the answer and filed only when a person presses a stage button.
 */
@Component
@RequiredArgsConstructor
public class ProposalTools {

    private static final int MAX_TITLE = 120;

    private final CompanyProposalToolkit proposals;

    @Tool(description = """
            List companies below the answer, for the user to tick and file into the mandate. Call it \
            every time an answer puts forward companies. Pass the Apollo account ids a search returned, \
            and the LinkedIn slugs of RESEARCHED companies lookUpCompaniesByName returned and of \
            companies findSimilarCompanies or searchCompaniesByActivity found on LinkedIn, in this \
            answer or in an earlier suggested_companies block of this chat. The answer says how many \
            are suggested and how many of those the mandate has already filed (shown with their stage, \
            not offered again); companies the client has ruled off limits, or that were never found, \
            are left out.""")
    public CardResult proposeCompanies(
            @ToolParam(description = "One short line saying what these companies are") String title,
            @ToolParam(description = "Apollo account ids, and LinkedIn slugs of researched companies, from this chat")
            List<String> companyIds,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        List<String> asked = requested(companyIds);
        int step = context.recorder().startStep("Preparing " + asked.size() + " "
                + (asked.size() == 1 ? "company" : "companies"));
        AssistantProposal card = card(context, oneLine(title), asked);
        context.recorder().propose(card);
        CardResult result = resultOf(card, asked.size());
        context.recorder().finishStep(step, describeCard(result));
        return result;
    }

    /** Flash sometimes answers straight after its lookups without proposing, and the card it describes must exist. */
    public void proposeWhatWasFound(AssistantToolContext context) {
        TurnRecorder recorder = context.recorder();
        List<String> found = Stream.concat(recorder.foundAccountIds().stream(),
                recorder.researched().keySet().stream()).toList();
        if (recorder.proposal() != null || found.isEmpty()) {
            return;
        }
        int step = recorder.startStep("Preparing the suggested companies");
        AssistantProposal card = card(context, "Companies found", found);
        recorder.propose(card);
        recorder.finishStep(step, describeCard(resultOf(card, card.companies().size())));
    }

    private static CardResult resultOf(AssistantProposal card, int asked) {
        int held = (int) card.companies().stream().filter(ProposedCompany::alreadyInMandate).count();
        return new CardResult(card.companies().size(), held, Math.max(0, asked - card.companies().size()));
    }

    /** "8 suggested, 2 already in the mandate, 1 left out (off limits or not found)". */
    static String describeCard(CardResult result) {
        StringBuilder described = new StringBuilder(result.suggested() + " suggested");
        if (result.alreadyInMandate() > 0) {
            described.append(", ").append(result.alreadyInMandate()).append(" already in the mandate");
        }
        if (result.leftOut() > 0) {
            described.append(", ").append(result.leftOut()).append(" left out (off limits or not found)");
        }
        return described.toString();
    }

    private List<String> requested(List<String> companyIds) {
        if (companyIds == null) {
            return List.of();
        }
        return companyIds.stream()
                .filter(id -> id != null && !id.isBlank())
                .map(String::strip)
                .distinct()
                .toList();
    }

    /**
     * Names and figures come from the universe row or the researched page, so the card never shows a
     * company the model made up: a slug counts only if this answer, or an earlier card of the chat,
     * researched it. A company the mandate already holds stays on the card with its stage, after the
     * new ones, so the consultant sees the whole answer and what is already decided.
     */
    private AssistantProposal card(AssistantToolContext context, String title, List<String> keys) {
        TurnRecorder recorder = context.recorder();
        Map<String, CapturedCompanyDetails> researched = recorder.proposablePages();
        Map<String, String> operated = recorder.operatedBrands();
        List<ProposedCompany> companies = proposals.proposableCompanies(context.universe(), keys, researched, operated)
                .stream().map(ProposalTools::onCard).toList();
        Map<String, CapturedCompanyDetails> carried = new LinkedHashMap<>();
        companies.stream()
                .filter(company -> company.apolloAccountId() == null)
                .forEach(company -> carried.put(company.linkedinSlug(), researched.get(company.linkedinSlug())));
        return new AssistantProposal(title, companies, carried);
    }

    private static ProposedCompany onCard(ProposableCompany company) {
        return new ProposedCompany(company.apolloAccountId(), company.linkedinSlug(), company.companyName(),
                company.country(), company.employees(), company.logoUrl(), company.operates(), company.mandateStage());
    }

    private static String oneLine(String title) {
        if (title == null || title.isBlank()) {
            return "";
        }
        String flattened = title.replaceAll("\\s+", " ").strip();
        return flattened.length() <= MAX_TITLE ? flattened : flattened.substring(0, MAX_TITLE).strip();
    }
}
