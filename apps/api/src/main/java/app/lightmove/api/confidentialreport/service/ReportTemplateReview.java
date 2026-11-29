package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.TemplateChoiceChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplatePartChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateRatingChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateVersionRequest;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.confidentialreport.service.TemplateMapReader.ReadTemplate;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.docx.service.DocxPackage;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.UnaryOperator;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The field review page's changes to what reading a template found: what fills a part, a part confirmed as read, the
 * layout kept where there are several, the rating's bands. A change that moves a tag tags the file as uploaded again,
 * outside the row's lock, and is kept only where nobody changed the template meanwhile. A file uploaded with its own
 * tags keeps them: only a part's label, instruction and empty value change, or a confirmation.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplateReview {

    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository versions;
    private final ReportTemplateService service;
    private final ReportTemplateFiles files;
    private final TemplateMapReader reader;
    private final TransactionTemplate transactions;

    public ReportTemplateResponse changePart(UUID workspaceId, UUID templateId, String partId,
                                             TemplatePartChangeRequest request) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateMapping mapping = read.getMapping();
        TemplatePart part = partOf(mapping, partId);
        TemplatePartKind kind = ApiValueEnum.require(TemplatePartKind.class, request.kind(), "kind of part");
        TemplateIfEmpty ifEmpty = ApiValueEnum.require(TemplateIfEmpty.class, request.ifEmpty(), "empty value");
        ReportTemplateField field = blankToNull(request.field()) == null ? null
                : ReportTemplateField.ofKey(request.field().strip()).orElseThrow(() ->
                        ApiException.withField(ErrorCode.VALIDATION_FAILED, "field", "Pick one of the fields shown"));
        String label = blankToNull(request.label());
        String instruction = blankToNull(request.instruction());
        refuseWhatCannotFill(kind, field, label, instruction, part);
        if (field != null && field.repeat() != null && !inItsRepeat(read, mapping, field, part)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "That field belongs inside its repeated block: pick it for a part there");
        }
        if (mapping.taggedByHand() && (kind != part.kind() || field != part.field())) {
            throw ApiException.userFacing(ErrorCode.VALIDATION_FAILED,
                    "This template carries its own tags: change what fills a part in Word and replace the file");
        }
        boolean sensitive = field != null && field.sensitive();
        TemplatePart changed = part.filledWith(kind, field, sensitive ? null : label, sensitive ? null : instruction,
                ifEmpty);
        TemplateMapping next = mapping.withParts(parts -> replaced(parts, changed));
        boolean retag = !mapping.taggedByHand() && (kind != part.kind() || field != part.field()
                || ifEmpty != part.ifEmpty() || (field == ReportTemplateField.CUSTOM
                && !Objects.equals(label, part.label())));
        return kept(read, next, retag);
    }

    public ReportTemplateResponse confirmPart(UUID workspaceId, UUID templateId, String partId,
                                              TemplateVersionRequest request) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplatePart part = partOf(read.getMapping(), partId);
        if (part.field() == ReportTemplateField.CUSTOM && (part.label() == null || part.instruction() == null)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "instruction",
                    "Say what the AI should write here before confirming it");
        }
        return kept(read, read.getMapping().withParts(parts -> replaced(parts, part.confirmedAsIs())), false);
    }

    public ReportTemplateResponse changeChoice(UUID workspaceId, UUID templateId, String choiceId,
                                               TemplateChoiceChangeRequest request) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateMapping mapping = read.getMapping();
        TemplateChoice choice = mapping.choices().stream().filter(each -> each.id().equals(choiceId)).findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        if (request.keep() >= choice.options().size()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "keep", "Pick one of the layouts shown");
        }
        List<TemplateChoice> choices = mapping.choices().stream()
                .map(each -> each.id().equals(choiceId) ? each.keeping(request.keep()) : each)
                .toList();
        return kept(read, mapping.withChoices(choices), request.keep() != choice.keep());
    }

    /** Each band must end above the one before it and below 10: a score on a boundary takes the higher level. */
    public ReportTemplateResponse changeRating(UUID workspaceId, UUID templateId,
                                               TemplateRatingChangeRequest request) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateRating rating = read.getMapping().rating();
        if (rating == null) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        List<BigDecimal> bands = request.bands();
        boolean ordered = bands.size() == rating.levels().size() - 1;
        for (int band = 0; ordered && band < bands.size(); band++) {
            BigDecimal from = bands.get(band);
            ordered = from != null && from.signum() > 0 && from.compareTo(BigDecimal.TEN) < 0
                    && (band == 0 || from.compareTo(bands.get(band - 1)) > 0);
        }
        if (!ordered) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "bands",
                    "Each band must end above the one before it, and below 10");
        }
        TemplateMapping next = read.getMapping().withRating(rating.confirmedWith(List.copyOf(bands),
                request.examples()));
        return kept(read, next, request.examples() != rating.examples());
    }

    private ReportTemplateVersion readable(UUID workspaceId, UUID templateId, long readVersion) {
        ReportTemplate template = service.templateOf(workspaceId, templateId);
        ReportTemplateVersion version = service.currentOf(template);
        if (version.getVersion() != readVersion) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
        }
        if (version.getMapping() == null || version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        return version;
    }

    /**
     * Tags the file as uploaded again where a tag moves, writes the new copy, and keeps both under the row's lock only
     * if the row is still the one read; the copy no row names any more is deleted after.
     */
    private ReportTemplateResponse kept(ReportTemplateVersion read, TemplateMapping next, boolean retag) {
        String newKey = null;
        TemplateMapping mapping = next;
        if (retag) {
            ReadTemplate tagged = reader.tagged(files.read(read.getOriginalStorageKey()), next);
            mapping = tagged.mapping();
            newKey = files.keep(read.getWorkspaceId(), "tagged", tagged.tagged());
        }
        String written = newKey;
        TemplateMapping changed = mapping;
        try {
            ReportTemplateResponse response = transactions.execute(status -> {
                ReportTemplateVersion version = versions.findLockedByIdAndWorkspaceId(read.getId(),
                                read.getWorkspaceId())
                        .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
                if (version.getVersion() != read.getVersion()) {
                    throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
                }
                if (written == null) {
                    version.remapped(changed);
                } else {
                    version.retagged(changed, written);
                }
                versions.saveAndFlush(version);
                ReportTemplate template = templates.findByIdAndWorkspaceId(version.getTemplateId(),
                        version.getWorkspaceId()).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
                return service.responseOf(template, version);
            });
            if (written != null && read.getTaggedStorageKey() != null
                    && !read.getTaggedStorageKey().equals(read.getOriginalStorageKey())) {
                files.deleteQuietly(read.getTaggedStorageKey());
            }
            return response;
        } catch (RuntimeException failure) {
            if (written != null) {
                files.deleteQuietly(written);
            }
            throw failure;
        }
    }

    private boolean inItsRepeat(ReportTemplateVersion read, TemplateMapping mapping, ReportTemplateField field,
                                TemplatePart part) {
        TemplateRanges ranges = new TemplateRanges(DocxOutline.of(DocxPackage.read(
                files.read(read.getOriginalStorageKey()))));
        return mapping.repeats().stream().anyMatch(repeat -> repeat.field() == field.repeat()
                && ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
    }

    private static void refuseWhatCannotFill(TemplatePartKind kind, ReportTemplateField field, String label,
                                             String instruction, TemplatePart part) {
        boolean fills = kind != TemplatePartKind.STATIC && kind != TemplatePartKind.UNSUPPORTED;
        if (fills && field == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field", "Pick what fills this part");
        }
        if (fills && !TemplateMapChecks.fits(kind, field)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "That field cannot fill this kind of part");
        }
        if (field == ReportTemplateField.CUSTOM && (label == null || instruction == null)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "instruction",
                    "Give the part a label and say what the AI should write");
        }
        if (field == ReportTemplateField.CUSTOM
                && TemplateMapChecks.sensitiveAsked(part.asks() + " " + label).isPresent()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "A person's age, family, nationality or gender is never written by the AI: pick its field");
        }
    }

    private static TemplatePart partOf(TemplateMapping mapping, String partId) {
        return mapping.parts().stream().filter(part -> part.id().equals(partId)).findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
    }

    private static List<TemplatePart> replaced(List<TemplatePart> parts, TemplatePart changed) {
        UnaryOperator<TemplatePart> swap = part -> part.id().equals(changed.id()) ? changed : part;
        return parts.stream().map(swap).toList();
    }
}
