package app.lightmove.api.assistant.tool;

import app.lightmove.api.assistant.model.AssistantHandoff;
import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import app.lightmove.api.publicapi.constant.HandoffAction;
import app.lightmove.api.publicapi.dto.PublicHandoff;
import app.lightmove.api.publicapi.service.HandoffLinks;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import app.lightmove.api.triagecompany.service.TriageCompanyReadService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;

/**
 * What the assistant may not do itself becomes a link under its answer to the screen where the consultant does it.
 * The address is built here from the mandate's own records; the model names only the action and the record, so text
 * it read can never put an address of its choosing in front of the consultant. Offered with the changes card, which
 * draws these links, behind the same switch.
 */
@Component
@ConditionalOnBooleanProperty(name = "lightmove.assistant.writes-enabled")
@RequiredArgsConstructor
public class HandoffTools {

    private static final int COMPANY_MATCHES = 5;

    private final HandoffLinks links;
    private final TriageCompanyReadService companies;

    @Tool(description = """
            When the consultant asks for something you cannot do - send an email, book a call, find an email or \
            phone, enrol executives in a sequence, import a spreadsheet - put a link under your answer to the \
            screen in Uncava where they do it. Then say in one line what the link opens; never say it is done, and \
            never write a link yourself. Take the candidateId from listMappedExecutives; for open_company name the \
            company as listMandateCompanies has it.""")
    public String linkToScreen(
            @ToolParam(description = "What the link is for: " + HandoffAction.TOKENS) String action,
            @ToolParam(description = "The executive's candidateId, for an action on an executive", required = false)
            UUID candidateId,
            @ToolParam(description = "The company's name as this mandate holds it, for open_company", required = false)
            String companyName,
            ToolContext toolContext) {
        AssistantToolContext context = AssistantToolContext.from(toolContext);
        HandoffAction known = action == null ? null : ApiValueEnum.fromValue(HandoffAction.class, action.strip());
        if (known == null) {
            return "That is not an action a link is offered for. Use one of: " + HandoffAction.TOKENS + ".";
        }
        UUID companyId = null;
        if (known.target() == HandoffAction.HandoffTarget.COMPANY) {
            if (companyName == null || companyName.isBlank()) {
                return "Name the company as this mandate holds it.";
            }
            List<TriageCompanyResponse> found = companies.named(context.workspaceId(), context.projectId(),
                    companyName.strip(), COMPANY_MATCHES).companies().stream()
                    .filter(company -> company.companyName().equalsIgnoreCase(companyName.strip())).toList();
            if (found.size() != 1) {
                return "This mandate holds no one company named " + companyName.strip()
                        + ". Check listMandateCompanies.";
            }
            companyId = found.getFirst().id();
        }
        PublicHandoff link;
        try {
            link = links.linkFor(context.workspaceId(), context.projectId(), known, candidateId, companyId);
        } catch (ApiException notHere) {
            if (notHere.getCode() == ErrorCode.NOT_FOUND || notHere.getCode() == ErrorCode.VALIDATION_FAILED) {
                return "This mandate has no such executive. Find them with listMappedExecutives, then link again "
                        + "with their candidateId.";
            }
            throw notHere;
        }
        TurnRecorder recorder = context.recorder();
        int step = recorder.startStep("Finding the right screen");
        if (!recorder.handOff(new AssistantHandoff(link.action(), link.label(), link.url()))) {
            recorder.finishStep(step, "too many links in one answer");
            return "This answer already links " + TurnRecorder.MAX_HANDOFFS + " screens. Stop adding links.";
        }
        recorder.finishStep(step, link.label());
        return "A link is under your answer: " + link.label() + ". Say in one line what it opens; do not say it is "
                + "done, and do not write the address.";
    }
}
