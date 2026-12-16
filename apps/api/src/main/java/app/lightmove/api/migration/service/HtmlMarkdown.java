package app.lightmove.api.migration.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * An HTML note body (Bullhorn's, Invenias's, a synced email's) as the Markdown the note editor reads: paragraphs,
 * headings, lists, quotes, emphasis, code and web links. Everything else keeps its words and loses its markup, and
 * every character the source typed is escaped, so nothing it says is read as formatting it never had.
 */
final class HtmlMarkdown {

    /** Marks a line this converter laid out itself (a list item, a quote, code), so the line-start escape skips it. */
    private static final char OWN_LINE = '\u0000';
    private static final Set<String> BLOCKS = Set.of("p", "div", "section", "article", "header", "footer", "main",
            "aside", "nav", "figure", "address", "dl", "dt", "dd", "table", "thead", "tbody", "tfoot", "form",
            "fieldset", "center");
    private static final Set<String> DROPPED = Set.of("script", "style", "head", "noscript", "template", "iframe",
            "object", "svg", "button", "select", "input", "textarea");
    private static final Pattern LIST_LIKE_START = Pattern.compile("^(\\s*)([-+]|\\d{1,9}[.)])(\\s|$)");
    private static final Pattern MANY_BLANK_LINES = Pattern.compile("\\n{3,}");
    /** A line of dashes or equals signs alone is a rule, or makes the line above it a heading. */
    private static final Pattern RULE_OR_UNDERLINE = Pattern.compile("[-=][-= ]*");

    private HtmlMarkdown() {
    }

    static String convert(String html) {
        Document document = Jsoup.parseBodyFragment(html);
        StringBuilder out = new StringBuilder();
        renderChildren(document.body(), out);
        return tidy(out.toString()).replace(String.valueOf(OWN_LINE), "");
    }

    private static void renderChildren(Element element, StringBuilder out) {
        for (Node child : element.childNodes()) {
            render(child, out);
        }
    }

    private static void render(Node node, StringBuilder out) {
        if (node instanceof TextNode text) {
            out.append(escape(text.getWholeText().replaceAll("\\s+", " ")));
            return;
        }
        if (!(node instanceof Element element)) {
            return;
        }
        String tag = element.normalName();
        if (DROPPED.contains(tag)) {
            return;
        }
        switch (tag) {
            case "br" -> out.append("\\\n");
            case "hr" -> out.append("\n\n").append(OWN_LINE).append("---\n\n");
            case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                out.append("\n\n").append("#".repeat(tag.charAt(1) - '0')).append(' ');
                out.append(inline(element).replace('\n', ' ').strip()).append("\n\n");
            }
            case "strong", "b" -> wrap(element, out, "**");
            case "em", "i" -> wrap(element, out, "*");
            case "s", "strike", "del" -> wrap(element, out, "~~");
            case "code" -> code(element.text(), out);
            case "pre" -> pre(element.wholeText(), out);
            case "a" -> link(element, out);
            case "img" -> out.append(escape(element.attr("alt")));
            case "ul", "ol" -> list(element, out, tag.equals("ol"));
            case "blockquote" -> quote(element, out);
            case "tr" -> {
                out.append("\n");
                boolean first = true;
                for (Element cell : element.children()) {
                    if (!first) {
                        out.append(" · ");
                    }
                    out.append(inline(cell).replace('\n', ' ').strip());
                    first = false;
                }
                out.append("\\\n");
            }
            default -> {
                if (BLOCKS.contains(tag) || tag.equals("li")) {
                    out.append("\n\n");
                    renderChildren(element, out);
                    out.append("\n\n");
                } else {
                    renderChildren(element, out);
                }
            }
        }
    }

    private static String inline(Element element) {
        StringBuilder inner = new StringBuilder();
        renderChildren(element, inner);
        return inner.toString();
    }

    /** An empty or space-edged run would not render as emphasis, so the markers go round its words only. */
    private static void wrap(Element element, StringBuilder out, String marker) {
        String inner = inline(element);
        String words = inner.strip();
        if (words.isEmpty()) {
            out.append(inner);
            return;
        }
        if (Character.isWhitespace(inner.charAt(0))) {
            out.append(' ');
        }
        out.append(marker).append(words).append(marker);
        if (Character.isWhitespace(inner.charAt(inner.length() - 1))) {
            out.append(' ');
        }
    }

    private static void code(String text, StringBuilder out) {
        if (text.isBlank()) {
            out.append(text);
            return;
        }
        String fence = "`".repeat(longestRun(text, '`') + 1);
        String padding = text.startsWith("`") || text.endsWith("`") ? " " : "";
        out.append(fence).append(padding).append(text.replace('\n', ' ')).append(padding).append(fence);
    }

    private static void pre(String text, StringBuilder out) {
        String fence = "`".repeat(Math.max(3, longestRun(text, '`') + 1));
        out.append("\n\n").append(OWN_LINE).append(fence).append('\n');
        for (String line : text.strip().split("\n", -1)) {
            out.append(OWN_LINE).append(line).append('\n');
        }
        out.append(OWN_LINE).append(fence).append("\n\n");
    }

    /** Only a web or mail link is kept as one; any other scheme keeps its words and loses the link. */
    private static void link(Element element, StringBuilder out) {
        String href = element.attr("href").strip();
        String words = inline(element).strip();
        boolean usable = (href.startsWith("http://") || href.startsWith("https://") || href.startsWith("mailto:"))
                && href.chars().noneMatch(c -> c == '<' || c == '>' || Character.isWhitespace(c));
        if (!usable) {
            out.append(words);
            return;
        }
        out.append('[').append(words.isEmpty() ? escape(href) : words).append("](<").append(href).append(">)");
    }

    private static void list(Element element, StringBuilder out, boolean ordered) {
        out.append("\n\n");
        int number = 1;
        for (Element item : element.children()) {
            if (!item.normalName().equals("li")) {
                continue;
            }
            String marker = ordered ? number++ + ". " : "- ";
            String body = tidy(inline(item));
            String[] lines = body.split("\n", -1);
            out.append(OWN_LINE).append(marker).append(stripOwnLine(lines[0])).append('\n');
            for (int i = 1; i < lines.length; i++) {
                out.append(OWN_LINE).append(lines[i].isEmpty() ? "" : "    " + stripOwnLine(lines[i])).append('\n');
            }
        }
        out.append("\n\n");
    }

    private static void quote(Element element, StringBuilder out) {
        out.append("\n\n");
        for (String line : tidy(inline(element)).split("\n", -1)) {
            out.append(OWN_LINE).append(line.isEmpty() ? ">" : "> " + stripOwnLine(line)).append('\n');
        }
        out.append("\n\n");
    }

    /**
     * Joins the pieces: no space at a line's edges, at most one blank line in a row, and a line the source began with
     * "-", "+" or "1." escaped so it stays a sentence rather than becoming a list.
     */
    private static String tidy(String markdown) {
        List<String> lines = new ArrayList<>();
        List<Boolean> laidOut = new ArrayList<>();
        for (String line : markdown.split("\n", -1)) {
            if (!line.isEmpty() && line.charAt(0) == OWN_LINE) {
                lines.add(line);
                laidOut.add(true);
                continue;
            }
            String trimmed = line.strip();
            Matcher listLike = LIST_LIKE_START.matcher(trimmed);
            if (listLike.find()) {
                String marker = listLike.group(2);
                trimmed = marker.length() == 1
                        ? "\\" + trimmed
                        : marker.substring(0, marker.length() - 1) + "\\" + trimmed.substring(marker.length() - 1);
            } else if (RULE_OR_UNDERLINE.matcher(trimmed).matches()) {
                trimmed = "\\" + trimmed;
            }
            lines.add(trimmed);
            laidOut.add(false);
        }
        // A line break that ends a paragraph breaks nothing and would print as a backslash: "<div>Thanks<br></div>".
        for (int i = 0; i < lines.size(); i++) {
            boolean endsBlock = i == lines.size() - 1 || lines.get(i + 1).isBlank();
            if (!laidOut.get(i) && endsBlock && endsWithHardBreak(lines.get(i))) {
                lines.set(i, lines.get(i).substring(0, lines.get(i).length() - 1).stripTrailing());
            }
        }
        return MANY_BLANK_LINES.matcher(String.join("\n", lines)).replaceAll("\n\n").strip();
    }

    private static boolean endsWithHardBreak(String line) {
        int backslashes = 0;
        for (int i = line.length() - 1; i >= 0 && line.charAt(i) == '\\'; i--) {
            backslashes++;
        }
        return backslashes % 2 == 1;
    }

    private static String stripOwnLine(String line) {
        return line.isEmpty() || line.charAt(0) != OWN_LINE ? line : line.substring(1);
    }

    private static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ("\\`*_[]<>~#|&".indexOf(c) >= 0) {
                escaped.append('\\');
            }
            escaped.append(c);
        }
        return escaped.toString();
    }

    private static int longestRun(String text, char c) {
        int longest = 0;
        int run = 0;
        for (int i = 0; i < text.length(); i++) {
            run = text.charAt(i) == c ? run + 1 : 0;
            longest = Math.max(longest, run);
        }
        return longest;
    }
}
