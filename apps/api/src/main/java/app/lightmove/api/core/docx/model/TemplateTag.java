package app.lightmove.api.core.docx.model;

import app.lightmove.api.core.docx.constant.TemplateTagKind;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One {@code {{…}}} tag: its kind and the dotted path it names ({@code candidate.name}, or {@code .} for the item a
 * section is on). Anything between double braces that does not read as a tag is template text, kept as it is.
 */
public record TemplateTag(TemplateTagKind kind, String path) {

    private static final Pattern TAG = Pattern.compile("([#^/@]?)\\s*(\\.|[A-Za-z][A-Za-z0-9_]*(?:\\.[A-Za-z][A-Za-z0-9_]*)*)\\s*");

    /** The tag {@code inner} (the text between the braces) reads as, if any. */
    public static Optional<TemplateTag> parse(String inner) {
        Matcher matcher = TAG.matcher(inner);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        TemplateTagKind kind = switch (matcher.group(1)) {
            case "#" -> TemplateTagKind.SECTION;
            case "^" -> TemplateTagKind.INVERTED;
            case "/" -> TemplateTagKind.CLOSE;
            case "@" -> TemplateTagKind.IMAGE;
            default -> TemplateTagKind.VALUE;
        };
        return Optional.of(new TemplateTag(kind, matcher.group(2)));
    }

    public boolean opens() {
        return kind == TemplateTagKind.SECTION || kind == TemplateTagKind.INVERTED;
    }

    public boolean closes() {
        return kind == TemplateTagKind.CLOSE;
    }

    @Override
    public String toString() {
        String sigil = switch (kind) {
            case SECTION -> "#";
            case INVERTED -> "^";
            case CLOSE -> "/";
            case IMAGE -> "@";
            case VALUE -> "";
        };
        return "{{" + sigil + path + "}}";
    }
}
