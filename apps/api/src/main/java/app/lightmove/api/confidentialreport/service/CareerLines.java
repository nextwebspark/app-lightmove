package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.model.ReportRole;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * An employer's roles as the review panel edits them: {@code Title · Dates}, a remit line, {@code - achievement} lines.
 * The separator is a · standing alone; what is written always reads back as the same roles.
 */
final class CareerLines {

    private static final String ROLE_SEPARATOR = " · ";
    private static final String ACHIEVEMENT = "- ";
    private static final Pattern BULLET = Pattern.compile("^[-•*–]\\s*");
    private static final Pattern LONE_SEPARATOR = Pattern.compile("\\s*(?<!\\S)·(?!\\S)\\s*");
    private static final Pattern LEADING_MARKS = Pattern.compile("^[-•*–,\\s]+");
    private static final Pattern TRAILING_COMMAS = Pattern.compile("[,\\s]+$");
    private static final Pattern RANGE = Pattern.compile("^(.*?)\\s+(?:-|–|—|to)\\s+(.*)$");
    private static final Pattern LINE_BREAK = Pattern.compile("\\R");
    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+");

    /** One role as written: a blank remit is left out of its lines, blank dates leave the separator alone. */
    record Role(String title, String dates, String remit, List<String> achievements) {

        Role {
            achievements = achievements == null ? List.of() : List.copyOf(achievements);
        }
    }

    private CareerLines() {
    }

    static String write(List<Role> roles) {
        List<String> lines = new ArrayList<>();
        for (Role role : roles) {
            lines.add((plain(role.title()) + ROLE_SEPARATOR + oneLine(role.dates())).strip());
            String remit = plain(role.remit());
            if (!remit.isEmpty()) {
                lines.add(remit);
            }
            role.achievements().stream().map(CareerLines::oneLine).filter(line -> !line.isEmpty())
                    .forEach(line -> lines.add(ACHIEVEMENT + line));
        }
        return String.join("\n", lines);
    }

    static List<ReportRole> read(String text) {
        List<ReportRole> roles = new ArrayList<>();
        Draft current = null;
        for (String raw : LINE_BREAK.split(text == null ? "" : text)) {
            String line = raw.strip();
            if (line.isEmpty()) {
                continue;
            }
            Matcher bullet = BULLET.matcher(line);
            if (bullet.find() && current != null) {
                String achievement = line.substring(bullet.end()).strip();
                if (!achievement.isEmpty()) {
                    current.achievements.add(achievement);
                }
                continue;
            }
            Matcher separator = LONE_SEPARATOR.matcher(line);
            if (separator.find()) {
                current = start(roles, current, line.substring(0, separator.start()),
                        line.substring(separator.end()));
            } else if (current != null && current.remit.isEmpty() && current.achievements.isEmpty()) {
                current.remit = line;
            } else {
                current = start(roles, current, line, "");
            }
        }
        if (current != null) {
            roles.add(current.toRole());
        }
        return roles;
    }

    /**
     * The years an employer spans, from its roles newest first: the oldest role's start to the newest's end. A role's
     * dates that are not a range leave the span to whichever single role there is.
     */
    static String spanOf(List<ReportRole> roles) {
        if (roles.isEmpty()) {
            return "";
        }
        if (roles.size() == 1) {
            return roles.getFirst().dates();
        }
        Matcher newest = RANGE.matcher(roles.getFirst().dates());
        Matcher oldest = RANGE.matcher(roles.getLast().dates());
        if (!newest.matches() || !oldest.matches()) {
            return "";
        }
        return oldest.group(1).strip() + " – " + newest.group(2).strip();
    }

    private static Draft start(List<ReportRole> roles, Draft current, String title, String dates) {
        if (current != null) {
            roles.add(current.toRole());
        }
        return new Draft(title, dates);
    }

    private static String oneLine(String text) {
        return text == null ? "" : WHITESPACE_RUN.matcher(text).replaceAll(" ").strip();
    }

    /** A title or remit that reads as neither a role's separator nor a bullet. */
    private static String plain(String text) {
        String joined = LONE_SEPARATOR.matcher(oneLine(text)).replaceAll(", ");
        return TRAILING_COMMAS.matcher(LEADING_MARKS.matcher(joined).replaceFirst("")).replaceFirst("");
    }

    private static final class Draft {
        private final String title;
        private final String dates;
        private String remit = "";
        private final List<String> achievements = new ArrayList<>();

        private Draft(String title, String dates) {
            this.title = title;
            this.dates = dates;
        }

        private ReportRole toRole() {
            return new ReportRole(dates, title, remit, achievements);
        }
    }
}
