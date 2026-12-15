package app.lightmove.api.candidate.service;

import app.lightmove.api.candidate.constant.ErasedHolding;
import app.lightmove.api.candidate.dto.PersonErasureConfirmationResponse;
import app.lightmove.api.candidate.model.ErasureConfirmation;
import app.lightmove.api.core.export.service.ZipArchiveWriter;
import app.lightmove.api.core.storage.model.EncodedImage;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.web.util.HtmlUtils;

/**
 * The letter an admin sends a person whose data they erased (Art. 12(3), 17): in the firm's voice, what went, what is
 * kept and why, and what Uncava cannot reach, under the firm's own logo where it has one and never Uncava's. One
 * composition, drawn as a self-contained page and as plain text; every value escaped on the page, since the names in it
 * are whatever someone typed.
 */
final class PersonErasureLetter {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH);

    private static final String STYLE = """
            body{margin:0;background:#fff;color:#1d2330;font:15px/1.6 Georgia,"Times New Roman",serif}
            main{max-width:680px;margin:0 auto;padding:48px 24px 64px}
            h1{font-size:22px;margin:0 0 20px}h2{font-size:16px;margin:28px 0 6px}
            dl{display:grid;grid-template-columns:max-content 1fr;gap:2px 16px;margin:0 0 24px;color:#5d6577}
            dt{font-weight:600}dd{margin:0}ul{padding-left:22px;margin:0}li{margin:2px 0}
            .logo{display:block;max-height:48px;max-width:200px;margin:0 0 24px}
            """;

    private PersonErasureLetter() {}

    /** The firm's logo is drawn into the page itself, so the file opens offline and asks no server for anything. */
    static PersonErasureConfirmationResponse of(ErasureConfirmation confirmation, Optional<EncodedImage> logo) {
        Letter letter = compose(confirmation);
        String fileName = "deletion-confirmation-" + ZipArchiveWriter.slugOf(confirmation.personName(), "person") + "-"
                + confirmation.erasedOn() + ".html";
        return new PersonErasureConfirmationResponse(fileName, html(letter, logo), text(letter));
    }

    private record Fact(String label, String value) {}

    private record Section(String heading, List<String> lines) {}

    private record Letter(String firm, String title, List<Fact> facts, String opening, List<Section> sections,
                          String questions, String closing) {}

    private static Letter compose(ErasureConfirmation confirmation) {
        String firm = confirmation.controllerName();
        String erasedOn = DAY.format(confirmation.erasedOn());
        List<Fact> facts = new ArrayList<>(List.of(new Fact("To", confirmation.personName()), new Fact("From", firm),
                new Fact("Date", erasedOn)));
        if (confirmation.request().receivedOn() != null) {
            facts.add(new Fact("Your request", "received " + DAY.format(confirmation.request().receivedOn())));
        }
        if (confirmation.request().reference() != null) {
            facts.add(new Fact("Our reference", confirmation.request().reference()));
        }
        String opening = "On " + erasedOn + ", " + firm + " permanently deleted the personal data it held about you"
                + " in Uncava, the system it uses for executive search"
                + (confirmation.request().receivedOn() == null ? "." : ", as you asked.")
                + " This letter confirms what was deleted and what remains.";

        List<String> kept = new ArrayList<>();
        if (confirmation.suppressed()) {
            kept.add("So that you are not added again: a one-way code made from your LinkedIn profile address and email"
                    + " addresses. It cannot be turned back into them, and is used only to recognise them.");
        }
        kept.add("A record that this deletion took place, with its date and how much was deleted, but not your name.");
        kept.add("Copies in Uncava's backups. They are never restored, and are removed as the backups expire.");

        List<Section> sections = List.of(
                new Section("What was deleted", deletedLines(confirmation)),
                new Section("What we keep", kept),
                new Section("Outside Uncava", List.of(
                        "Emails exchanged with you may also remain in our consultants' own mailboxes.",
                        "Providers of professional profiles hold their own records about you, and answer for them"
                                + " themselves.")));
        String questions = confirmation.privacyContactEmail() == null
                ? "If you have any questions about this letter, reply to the person who sent it to you."
                : "If you have any questions about this letter, write to " + confirmation.privacyContactEmail() + ".";
        String closing = "Deleted by " + confirmation.erasedBy() + ", for " + firm + ".";
        return new Letter(firm, "Your personal data has been deleted", facts, opening, sections, questions, closing);
    }

    private static List<String> deletedLines(ErasureConfirmation confirmation) {
        List<String> lines = new ArrayList<>(List.of("Your profile: your name, role and career history, contact"
                + " details, photo, and the record of activity on it"));
        long positions = count(confirmation, ErasedHolding.POSITIONS);
        if (positions > 0) {
            lines.add(counted(positions, "position", "positions") + " you were considered for, with our assessment"
                    + " of you for each");
        }
        long notes = count(confirmation, ErasedHolding.NOTES);
        if (notes > 0) {
            lines.add(counted(notes, "note", "notes") + " our team wrote");
        }
        long documents = count(confirmation, ErasedHolding.DOCUMENTS);
        if (documents > 0) {
            long files = count(confirmation, ErasedHolding.FILES);
            lines.add(counted(documents, "document", "documents")
                    + (files > 0 ? " (" + counted(files, "file", "files") + ")" : ""));
        }
        long emails = count(confirmation, ErasedHolding.EMAILS);
        long scheduled = count(confirmation, ErasedHolding.OUTREACH_RUNS);
        if (emails > 0) {
            lines.add(counted(emails, "email", "emails") + " exchanged with you"
                    + (scheduled > 0 ? ", and any we had planned to send you" : ""));
        } else if (scheduled > 0) {
            lines.add("The emails we had planned to send you");
        }
        long meetings = count(confirmation, ErasedHolding.MEETINGS);
        if (meetings > 0) {
            lines.add(counted(meetings, "meeting", "meetings") + " with you");
        }
        long recordings = count(confirmation, ErasedHolding.RECORDINGS);
        if (recordings > 0) {
            lines.add(counted(recordings, "call recording", "call recordings") + ", with "
                    + (recordings == 1 ? "its transcript" : "their transcripts"));
        }
        long tasks = count(confirmation, ErasedHolding.TASKS);
        if (tasks > 0) {
            lines.add(counted(tasks, "task", "tasks") + " our team set about you");
        }
        return lines;
    }

    private static String html(Letter letter, Optional<EncodedImage> logo) {
        StringBuilder page = new StringBuilder(4096)
                .append("<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\">")
                .append("<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">")
                .append("<title>").append(escape(letter.title())).append("</title>")
                .append("<style>").append(STYLE).append("</style></head><body><main>");
        logo.ifPresent(image -> page.append("<img class=\"logo\" alt=\"").append(escape(letter.firm()))
                .append("\" src=\"data:").append(escape(image.contentType())).append(";base64,")
                .append(Base64.getEncoder().encodeToString(image.content())).append("\">"));
        page.append("<h1>").append(escape(letter.title())).append("</h1><dl>");
        letter.facts().forEach(fact -> page.append("<dt>").append(escape(fact.label())).append("</dt><dd>")
                .append(escape(fact.value())).append("</dd>"));
        page.append("</dl><p>").append(escape(letter.opening())).append("</p>");
        for (Section section : letter.sections()) {
            page.append("<h2>").append(escape(section.heading())).append("</h2><ul>");
            section.lines().forEach(line -> page.append("<li>").append(escape(line)).append("</li>"));
            page.append("</ul>");
        }
        return page.append("<p>").append(escape(letter.questions())).append("</p><p>")
                .append(escape(letter.closing())).append("</p></main></body></html>").toString();
    }

    private static String text(Letter letter) {
        StringBuilder text = new StringBuilder(2048).append(letter.title()).append("\n\n");
        letter.facts().forEach(fact -> text.append(fact.label()).append(": ").append(fact.value()).append('\n'));
        text.append('\n').append(letter.opening()).append('\n');
        for (Section section : letter.sections()) {
            text.append('\n').append(section.heading()).append('\n');
            section.lines().forEach(line -> text.append("- ").append(line).append('\n'));
        }
        return text.append('\n').append(letter.questions()).append("\n\n").append(letter.closing()).append('\n')
                .toString();
    }

    private static long count(ErasureConfirmation confirmation, ErasedHolding holding) {
        return confirmation.holdings().getOrDefault(holding, 0L);
    }

    private static String counted(long count, String one, String many) {
        return count + " " + (count == 1 ? one : many);
    }

    private static String escape(String value) {
        return HtmlUtils.htmlEscape(value);
    }
}
