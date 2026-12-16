package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.dto.ReportDraftLimits;
import app.lightmove.api.confidentialreport.model.DraftEntry;
import app.lightmove.api.confidentialreport.model.DraftWrittenPart;
import app.lightmove.api.confidentialreport.model.ReportDraft;
import app.lightmove.api.confidentialreport.model.ReportRole;
import app.lightmove.api.confidentialreport.model.TemplateMapping;
import app.lightmove.api.confidentialreport.model.TemplateOutline;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.confidentialreport.model.TemplatePartJob;
import app.lightmove.api.confidentialreport.model.TemplateRating;
import app.lightmove.api.confidentialreport.model.TemplateRepeat;
import app.lightmove.api.confidentialreport.model.WrittenPart;
import app.lightmove.api.confidentialreport.model.WrittenPlace;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * The parts a firm's own template asks the AI to write, laid over a draft: once at the top, or once per employer, role,
 * school or course where the part sits in that repeat. Only a part the tagged copy draws is placed: never one in a
 * layout the template drops, nor one in the competency rows.
 */
final class TemplateWrittenParts {

    private TemplateWrittenParts() {
    }

    /** Where each part is written: its tag in the tagged copy, and the repeat it is written once per. */
    record Place(String tag, String label, String instruction, @Nullable ReportTemplateField per) {

        WrittenPlace stored() {
            return new WrittenPlace(tag, label, per);
        }
    }

    static List<Place> placesOf(TemplateMapping mapping, TemplateOutline outline) {
        TemplateRanges ranges = new TemplateRanges(outline);
        Map<String, String> tags = TemplateTagger.customTags(mapping, ranges);
        Set<String> removed = TemplateTagger.removedParagraphs(mapping, ranges);
        TemplateRating rating = mapping.rating();
        List<Place> places = new ArrayList<>();
        for (TemplatePart part : mapping.parts()) {
            if (part.field() != ReportTemplateField.CUSTOM || !part.fills() || !tags.containsKey(part.id())
                    || removed.contains(part.paragraph())
                    || rating != null && ranges.contains(rating.from(), rating.to(), part.paragraph())) {
                continue;
            }
            ReportTemplateField per = mapping.repeats().stream()
                    .filter(repeat -> ranges.contains(repeat.from(), repeat.to(), part.paragraph()))
                    .min(Comparator.comparingInt(repeat -> ranges.paragraphsOf(repeat.from(), repeat.to()).size()))
                    .map(TemplateRepeat::field)
                    .orElse(null);
            if (per == ReportTemplateField.COMPETENCIES) {
                continue;
            }
            places.add(new Place(tags.get(part.id()), part.label() == null ? part.asks() : part.label(),
                    part.instruction() == null ? "" : part.instruction(), per));
        }
        return places;
    }

    static List<WrittenPlace> storedOf(List<Place> places) {
        return places.stream().map(Place::stored).toList();
    }

    /**
     * Every part in its place: a part already written in the same place keeps its words, any other waits to be
     * written. The draft keeps the places, so a template changed since is noticed.
     */
    static ReportDraft placed(ReportDraft draft, List<WrittenPlace> places) {
        return draft.withPlaces(places).withWritten(
                topParts(draft.written(), places),
                draft.career().stream().map(entry -> entry.withWritten(
                        entryParts(entry, entry, ReportTemplateField.CAREER, places))).toList(),
                draft.education().stream().map(entry -> entry.withWritten(
                        entryParts(entry, entry, ReportTemplateField.EDUCATION, places))).toList(),
                draft.training().stream().map(entry -> entry.withWritten(
                        entryParts(entry, entry, ReportTemplateField.TRAINING, places))).toList());
    }

    /**
     * The parts {@code entry} asks for, each carried from {@code before} where it held the same part, for a role the
     * same role by its title (and dates, where two share a title), never by where the role sits among the others.
     */
    static List<DraftWrittenPart> entryParts(DraftEntry entry, @Nullable DraftEntry before,
                                             ReportTemplateField per, List<WrittenPlace> places) {
        List<DraftWrittenPart> was = before == null ? List.of() : before.written();
        List<DraftWrittenPart> parts = new ArrayList<>();
        places.stream().filter(place -> place.per() == per)
                .forEach(place -> parts.add(carried(was, place, null, null)));
        if (per == ReportTemplateField.CAREER) {
            List<ReportRole> roles = CareerLines.read(entry.text());
            List<Integer> wasRoles = before == null ? null : rolesBefore(CareerLines.read(before.text()), roles);
            for (int role = 0; role < roles.size(); role++) {
                Integer from = wasRoles == null ? null : wasRoles.get(role);
                int at = role;
                places.stream().filter(place -> place.per() == ReportTemplateField.ROLES)
                        .forEach(place -> parts.add(carried(was, place, at, from)));
            }
        }
        return parts.stream().limit(ReportDraftLimits.MOST_WRITTEN_PARTS).toList();
    }

    private static List<DraftWrittenPart> topParts(List<DraftWrittenPart> was, List<WrittenPlace> places) {
        return places.stream().filter(place -> place.per() == null)
                .map(place -> carried(was, place, null, null))
                .limit(ReportDraftLimits.MOST_WRITTEN_PARTS)
                .toList();
    }

    private static DraftWrittenPart carried(List<DraftWrittenPart> was, WrittenPlace place, @Nullable Integer role,
                                            @Nullable Integer wasRole) {
        if (role != null && wasRole == null) {
            return DraftWrittenPart.unwritten(place.tag(), place.label(), role);
        }
        return was.stream()
                .filter(part -> part.tag().equals(place.tag()) && Objects.equals(part.role(), wasRole))
                .findFirst()
                .map(part -> part.placedAt(place.label(), role))
                .orElseGet(() -> DraftWrittenPart.unwritten(place.tag(), place.label(), role));
    }

    /** For each role now, the index it had before: the same title and dates first, then the same title. */
    private static List<Integer> rolesBefore(List<ReportRole> before, List<ReportRole> now) {
        Integer[] from = new Integer[now.size()];
        Set<Integer> used = new HashSet<>();
        for (boolean byDates : new boolean[] {true, false}) {
            for (int role = 0; role < now.size(); role++) {
                if (from[role] != null) {
                    continue;
                }
                for (int old = 0; old < before.size(); old++) {
                    if (!used.contains(old) && sameRole(before.get(old), now.get(role), byDates)) {
                        from[role] = old;
                        used.add(old);
                        break;
                    }
                }
            }
        }
        return Arrays.asList(from);
    }

    private static boolean sameRole(ReportRole before, ReportRole now, boolean byDates) {
        return folded(before.title()).equals(folded(now.title()))
                && (!byDates || folded(before.dates()).equals(folded(now.dates())));
    }

    private static String folded(@Nullable String words) {
        return words == null ? "" : words.strip().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** What the model is asked to write: one job a part and place, its id saying where the answer goes. */
    static List<TemplatePartJob> jobsOf(ReportDraft draft, List<Place> places) {
        List<TemplatePartJob> jobs = new ArrayList<>();
        draft.written().forEach(part -> jobs.add(job("t", part, places, null)));
        for (int entry = 0; entry < draft.career().size(); entry++) {
            DraftEntry employer = draft.career().get(entry);
            List<ReportRole> roles = CareerLines.read(employer.text());
            for (DraftWrittenPart part : employer.written()) {
                String forItem = part.role() == null
                        ? "Employer: " + employer.title() + spanOf(roles)
                        : roleOf(roles, part.role()).map(role -> "Role: " + role.title() + datesOf(role.dates())
                                + " at " + employer.title()).orElse("Employer: " + employer.title());
                jobs.add(job("c" + entry + (part.role() == null ? "" : ".r" + part.role()), part, places, forItem));
            }
        }
        addStudies(jobs, "e", draft.education(), places, "School or course");
        addStudies(jobs, "x", draft.training(), places, "Course or certificate");
        return jobs;
    }

    /** The draft with what the model wrote in each part it answered. */
    static ReportDraft written(ReportDraft draft, Map<String, WrittenPart> answers) {
        if (answers.isEmpty()) {
            return draft;
        }
        return draft.withWritten(
                fill(draft.written(), "t", answers),
                fillEntries(draft.career(), "c", answers),
                fillEntries(draft.education(), "e", answers),
                fillEntries(draft.training(), "x", answers));
    }

    private static void addStudies(List<TemplatePartJob> jobs, String prefix, List<DraftEntry> entries,
                                   List<Place> places, String kind) {
        for (int entry = 0; entry < entries.size(); entry++) {
            DraftEntry study = entries.get(entry);
            for (DraftWrittenPart part : study.written()) {
                jobs.add(job(prefix + entry, part, places, kind + ": " + study.title()));
            }
        }
    }

    private static TemplatePartJob job(String where, DraftWrittenPart part, List<Place> places,
                                       @Nullable String forItem) {
        String instruction = places.stream().filter(place -> place.tag().equals(part.tag())).findFirst()
                .map(Place::instruction).orElse("");
        return new TemplatePartJob(where + ":" + part.tag(), part.label(), instruction, forItem);
    }

    private static List<DraftWrittenPart> fill(List<DraftWrittenPart> parts, String where,
                                               Map<String, WrittenPart> answers) {
        return parts.stream().map(part -> {
            String id = where + (part.role() == null ? "" : ".r" + part.role()) + ":" + part.tag();
            WrittenPart answer = answers.get(id);
            return answer == null ? part : part.written(answer);
        }).toList();
    }

    private static List<DraftEntry> fillEntries(List<DraftEntry> entries, String prefix,
                                                Map<String, WrittenPart> answers) {
        List<DraftEntry> filled = new ArrayList<>();
        for (int entry = 0; entry < entries.size(); entry++) {
            filled.add(entries.get(entry).withWritten(fill(entries.get(entry).written(), prefix + entry, answers)));
        }
        return filled;
    }

    private static Optional<ReportRole> roleOf(List<ReportRole> roles, int index) {
        return index < roles.size() ? Optional.of(roles.get(index)) : Optional.empty();
    }

    private static String spanOf(List<ReportRole> roles) {
        String span = CareerLines.spanOf(roles);
        return span == null || span.isBlank() ? "" : " (" + span + ")";
    }

    private static String datesOf(String dates) {
        return dates == null || dates.isBlank() ? "" : " (" + dates + ")";
    }
}
