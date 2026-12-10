package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.core.text.service.SuppliedText.blankToNull;

import app.lightmove.api.common.constant.ApiValueEnum;
import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.constant.RatingStyle;
import app.lightmove.api.confidentialreport.constant.TemplateIfEmpty;
import app.lightmove.api.confidentialreport.constant.TemplateLeftoverDecision;
import app.lightmove.api.confidentialreport.constant.TemplatePartKind;
import app.lightmove.api.confidentialreport.dto.ReportTemplateResponse;
import app.lightmove.api.confidentialreport.dto.TemplateChoiceChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateLeftoversChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplatePartChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateRatingChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateRepeatChangeRequest;
import app.lightmove.api.confidentialreport.dto.TemplateVersionRequest;
import app.lightmove.api.confidentialreport.model.ReportTemplate;
import app.lightmove.api.confidentialreport.model.ReportTemplateVersion;
import app.lightmove.api.confidentialreport.model.TaggedTemplate;
import app.lightmove.api.confidentialreport.model.TemplateChoice;
import app.lightmove.api.confidentialreport.model.TemplateLeftover;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.repository.ReportTemplateRepository;
import app.lightmove.api.confidentialreport.repository.ReportTemplateVersionRepository;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.service.DocxOutline;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The field review page's changes to a template's reading. A change that moves a tag tags the file as uploaded again,
 * outside the row's lock, and is kept only where nobody changed the template meanwhile.
 */
@Service
@RequiredArgsConstructor
public class ReportTemplateReview {

    private static final int LONGEST_LEVEL = 60;

    private final ReportTemplateRepository templates;
    private final ReportTemplateVersionRepository versions;
    private final ReportTemplateService service;
    private final ReportTemplateFiles files;
    private final TemplateMapReader reader;
    private final TransactionTemplate transactions;

    public ReportTemplateResponse changePart(UUID userId, UUID workspaceId, UUID templateId, String partId,
                                             TemplatePartChangeRequest request, HttpServletRequest httpRequest) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateMapping mapping = read.getMapping();
        TemplatePart part = partOf(mapping, partId);
        TemplatePartKind kind = ApiValueEnum.require(TemplatePartKind.class, request.kind(), "kind of part");
        TemplateIfEmpty ifEmpty = ApiValueEnum.require(TemplateIfEmpty.class, request.ifEmpty(), "empty value");
        ReportTemplateField field = !kind.fills() || blankToNull(request.field()) == null ? null
                : ReportTemplateField.ofKey(request.field().strip()).orElseThrow(() ->
                        ApiException.withField(ErrorCode.VALIDATION_FAILED, "field", "Pick one of the fields shown"));
        String label = kind.fills() ? blankToNull(request.label()) : null;
        String instruction = kind.fills() ? blankToNull(request.instruction()) : null;
        if (mapping.taggedByHand() && (kind != part.kind() || field != part.field())) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_TAGGED_BY_HAND);
        }
        byte[] original = files.read(read.getOriginalStorageKey());
        DocxOutline outline = ReportTemplateFiles.outlineOf(original);
        refuseWhatCannotFill(kind, field, label, instruction, part, outline);
        refuseOutsideItsRepeat(field, part, mapping, outline);
        boolean sensitive = field != null && field.sensitive();
        TemplatePart changed = part.filledWith(kind, field, sensitive ? null : label, sensitive ? null : instruction,
                ifEmpty);
        TemplateMapping next = withEmptyRepeatsFlagged(mapping.withParts(parts -> replaced(parts, changed)), outline);
        boolean retag = !mapping.taggedByHand() && (kind != part.kind() || field != part.field()
                || ifEmpty != part.ifEmpty() || (field == ReportTemplateField.CUSTOM
                && !Objects.equals(label, part.label())));
        return kept(read, next, retag ? original : null,
                new Change(userId, "part-changed", httpRequest).detail("partId", partId));
    }

    public ReportTemplateResponse confirmPart(UUID userId, UUID workspaceId, UUID templateId, String partId,
                                              TemplateVersionRequest request, HttpServletRequest httpRequest) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplatePart part = partOf(read.getMapping(), partId);
        if (part.kind().fills()) {
            DocxOutline outline = ReportTemplateFiles.outlineOf(files.read(read.getOriginalStorageKey()));
            refuseWhatCannotFill(part.kind(), part.field(), part.label(), part.instruction(), part, outline);
            refuseOutsideItsRepeat(part.field(), part, read.getMapping(), outline);
        }
        return kept(read, read.getMapping().withParts(parts -> replaced(parts, part.confirmedAsIs())), null,
                new Change(userId, "part-confirmed", httpRequest).detail("partId", partId));
    }

    public ReportTemplateResponse changeChoice(UUID userId, UUID workspaceId, UUID templateId, String choiceId,
                                               TemplateChoiceChangeRequest request, HttpServletRequest httpRequest) {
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
        return kept(read, mapping.withChoices(choices), request.keep() != choice.keep()
                ? files.read(read.getOriginalStorageKey()) : null,
                new Change(userId, "choice-changed", httpRequest).detail("choiceId", choiceId));
    }

    /** Keeps a repeated block as read, with the template's further examples in it or taken out. */
    public ReportTemplateResponse changeRepeat(UUID userId, UUID workspaceId, UUID templateId, String repeatId,
                                               TemplateRepeatChangeRequest request, HttpServletRequest httpRequest) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateMapping mapping = read.getMapping();
        TemplateRepeat repeat = mapping.repeats().stream().filter(each -> each.id().equals(repeatId)).findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
        byte[] original = files.read(read.getOriginalStorageKey());
        if (!filledInside(repeat, mapping, TemplateRanges.of(ReportTemplateFiles.outlineOf(original)))) {
            throw ApiException.userFacing(ErrorCode.VALIDATION_FAILED,
                    "Nothing inside this block is filled, so each item would print the template's example. Read the "
                            + "template again and say what the AI missed");
        }
        TemplateRepeat changed = repeat.confirmedKeeping(request.keepExamples());
        List<TemplateRepeat> repeats = mapping.repeats().stream()
                .map(each -> each.id().equals(repeatId) ? changed : each)
                .toList();
        return kept(read, mapping.withRepeats(repeats), changed.removesExamples() != repeat.removesExamples()
                ? original : null, new Change(userId, "repeat-changed", httpRequest).detail("repeatId", repeatId));
    }

    /** A repeat whose last filled part a change took waits for the admin again, as the reading left it. */
    private static TemplateMapping withEmptyRepeatsFlagged(TemplateMapping mapping, DocxOutline outline) {
        TemplateRanges ranges = TemplateRanges.of(outline);
        return mapping.withRepeats(mapping.repeats().stream()
                .map(repeat -> filledInside(repeat, mapping, ranges) ? repeat : repeat.flagged())
                .toList());
    }

    private static boolean filledInside(TemplateRepeat repeat, TemplateMapping mapping, TemplateRanges ranges) {
        return mapping.parts().stream().filter(TemplatePart::fills)
                .anyMatch(part -> ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
    }

    /** Keeps or removes the template's leftover text, paragraph by paragraph. */
    public ReportTemplateResponse decideLeftovers(UUID userId, UUID workspaceId, UUID templateId,
                                                  TemplateLeftoversChangeRequest request,
                                                  HttpServletRequest httpRequest) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateMapping mapping = read.getMapping();
        TemplateLeftoverDecision decision = ApiValueEnum.require(TemplateLeftoverDecision.class, request.decision(),
                "decision");
        Set<String> paragraphs = Set.copyOf(request.paragraphs());
        if (!mapping.leftovers().stream().map(TemplateLeftover::paragraph).collect(Collectors.toSet())
                .containsAll(paragraphs)) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        boolean retag = mapping.leftovers().stream().anyMatch(leftover -> paragraphs.contains(leftover.paragraph())
                && leftover.removed() != (decision == TemplateLeftoverDecision.REMOVE));
        List<TemplateLeftover> leftovers = mapping.leftovers().stream()
                .map(leftover -> paragraphs.contains(leftover.paragraph()) ? leftover.decided(decision) : leftover)
                .toList();
        return kept(read, mapping.withLeftovers(leftovers), retag ? files.read(read.getOriginalStorageKey()) : null,
                new Change(userId, "leftovers-decided", httpRequest).detail("decision", decision.value()));
    }

    /**
     * Level names lowest first, one per column where a mark shows the level. Each band must end above the one before
     * it and below 10: a score on a boundary takes the higher level.
     */
    public ReportTemplateResponse changeRating(UUID userId, UUID workspaceId, UUID templateId,
                                               TemplateRatingChangeRequest request, HttpServletRequest httpRequest) {
        ReportTemplateVersion read = readable(workspaceId, templateId, request.version());
        TemplateRating rating = read.getMapping().rating();
        if (rating == null) {
            throw ApiException.of(ErrorCode.NOT_FOUND);
        }
        List<String> levels = request.levels() == null ? rating.levels()
                : request.levels().stream().map(level -> level == null ? "" : level.strip()).toList();
        boolean named = levels.stream().noneMatch(String::isEmpty);
        if (request.levels() != null && (levels.stream().allMatch(String::isEmpty)
                || (rating.style() == RatingStyle.WORD && !named)
                || levels.stream().anyMatch(level -> level.length() > LONGEST_LEVEL))) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "levels",
                    rating.style() == RatingStyle.WORD ? "Name each level, in up to " + LONGEST_LEVEL + " characters"
                            : "Name the levels, each in up to " + LONGEST_LEVEL + " characters");
        }
        if (rating.style() == RatingStyle.COLUMN_MARK && levels.size() != rating.levelCells().size()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "levels",
                    "Give one level for each column the template marks");
        }
        List<BigDecimal> bands = request.bands();
        boolean ordered = bands.size() == levels.size() - 1;
        for (int band = 0; ordered && band < bands.size(); band++) {
            BigDecimal from = bands.get(band);
            ordered = from != null && from.signum() > 0 && from.compareTo(BigDecimal.TEN) < 0
                    && (band == 0 || from.compareTo(bands.get(band - 1)) > 0);
        }
        if (!ordered) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "bands",
                    "Each band must end above the one before it, and below 10");
        }
        TemplateMapping next = read.getMapping().withRating(rating.confirmedWith(levels, List.copyOf(bands),
                request.examples()));
        return kept(read, next, request.examples() != rating.examples()
                ? files.read(read.getOriginalStorageKey()) : null, new Change(userId, "rating-changed", httpRequest));
    }

    private ReportTemplateVersion readable(UUID workspaceId, UUID templateId, long readVersion) {
        ReportTemplate template = service.templateOf(workspaceId, templateId);
        ReportTemplateVersion version = service.currentOf(template);
        if (version.changeToken() != readVersion) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
        }
        if (version.isBeingRead()) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_BEING_READ);
        }
        if (version.getMapping() == null) {
            throw ApiException.of(ErrorCode.REPORT_TEMPLATE_NOT_READY);
        }
        return version;
    }

    /**
     * Tags {@code original} again where a tag moves (it is null where none does), writes the new copy, and keeps both
     * under the row's lock only if the row is still the one read; the copy no row names any more is deleted after. A
     * published template the change leaves something to confirm in goes back to draft, as a new reading would.
     */
    private ReportTemplateResponse kept(ReportTemplateVersion read, TemplateMapping next, byte @Nullable [] original,
                                        Change change) {
        String newKey = null;
        TemplateMapping mapping = next;
        if (original != null) {
            TaggedTemplate tagged = reader.taggedAsChanged(original, next);
            mapping = tagged.mapping();
            newKey = files.keep(read.getWorkspaceId(), "tagged", tagged.tagged());
        }
        String written = newKey;
        TemplateMapping changed = mapping;
        try {
            boolean[] unpublished = {false};
            ReportTemplateResponse response = transactions.execute(status -> {
                ReportTemplate template = templates.findLockedByIdAndWorkspaceId(read.getTemplateId(),
                        read.getWorkspaceId()).orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
                ReportTemplateVersion version = versions.findLockedByIdAndWorkspaceId(read.getId(),
                                read.getWorkspaceId())
                        .orElseThrow(() -> ApiException.of(ErrorCode.NOT_FOUND));
                if (version.getVersion() != read.getVersion() || !read.getId().equals(template.getCurrentVersionId())) {
                    throw ApiException.of(ErrorCode.REPORT_TEMPLATE_STALE);
                }
                if (written == null) {
                    version.remapped(changed);
                } else {
                    version.retagged(changed, written);
                }
                versions.saveAndFlush(version);
                if (template.isReady() && changed.unconfirmed() > 0) {
                    service.backToDraft(template, version);
                    unpublished[0] = true;
                }
                return service.responseOf(template, version);
            });
            service.recordChange(change.userId(), read.getWorkspaceId(), read.getTemplateId(), change.kind(),
                    change.details(), unpublished[0], change.httpRequest());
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

    /** A field of a repeat fills a part only inside that repeat; outside it would print nothing. */
    private static void refuseOutsideItsRepeat(@Nullable ReportTemplateField field, TemplatePart part,
                                               TemplateMapping mapping, DocxOutline outline) {
        if (field == null || field.repeat() == null) {
            return;
        }
        TemplateRanges ranges = TemplateRanges.of(outline);
        boolean inside = mapping.repeats().stream().anyMatch(repeat -> repeat.field() == field.repeat()
                && ranges.contains(repeat.from(), repeat.to(), part.paragraph()));
        if (!inside) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "That field belongs inside its repeated block: pick it for a part there");
        }
    }

    private static void refuseWhatCannotFill(TemplatePartKind kind, @Nullable ReportTemplateField field,
                                             @Nullable String label, @Nullable String instruction, TemplatePart part,
                                             DocxOutline outline) {
        if (kind.fills() && field == null) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field", "Pick what fills this part");
        }
        if (kind.fills() && !TemplateMapChecks.fits(kind, field)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "That field cannot fill this kind of part");
        }
        if (kind == TemplatePartKind.IMAGE && outline.paragraph(part.paragraph())
                .filter(OutlineParagraph::picture).isEmpty()) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "kind",
                    "Only a picture in the template can be replaced by one");
        }
        if (field == ReportTemplateField.CUSTOM && (label == null || instruction == null)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "instruction",
                    "Give the part a label and say what the AI should write");
        }
        if (field == ReportTemplateField.CUSTOM
                && SensitiveAsks.asksWhatIsNeverWritten(outline, part, label, instruction)) {
            throw ApiException.withField(ErrorCode.VALIDATION_FAILED, "field",
                    "A person's age, family, nationality, gender, religion, health or ethnicity is never written by "
                            + "the AI: pick its field, or keep the part as it is");
        }
    }

    /** Who changed the reading and how, for the audit trail. */
    private record Change(UUID userId, String kind, HttpServletRequest httpRequest, Map<String, String> details) {

        Change(UUID userId, String kind, HttpServletRequest httpRequest) {
            this(userId, kind, httpRequest, Map.of());
        }

        Change detail(String key, String value) {
            return new Change(userId, kind, httpRequest, Map.of(key, value));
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
