package app.lightmove.api.confidentialreport.service;

import app.lightmove.api.confidentialreport.constant.ReportTemplateField;
import app.lightmove.api.confidentialreport.model.TemplatePart;
import app.lightmove.api.core.docx.model.OutlineParagraph;
import app.lightmove.api.core.docx.service.DocxOutline;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * What the AI never writes about a person: their age, family, nationality or gender, filled only from its own field,
 * and their religion, health or ethnicity, never filled at all. A template part asking for one is held to that, and
 * written text stating one, or the person's pay, is not kept, whatever the prompt was told.
 */
final class SensitiveAsks {

    private static final int LONGEST_ROW_LABEL = 80;

    private static final List<Map.Entry<Pattern, ReportTemplateField>> ASKS = List.of(
            Map.entry(Pattern.compile("(?iU)\\b(born|birth|birthday|birthdate|age|aged|ages|year of birth"
                    + "|date of birth|dob|d\\.o\\.b|wiek|urodz\\w*|geburt\\w*|geboren|(?-i:Alter(?!\\s+\\p{Ll}))|âge"
                    + "|date de naissance|né\\(?e?\\)? (le|en)|edad|fecha de nacimiento|età|data di nascita"
                    + "|العمر|تاريخ الميلاد)\\b"), ReportTemplateField.CANDIDATE_AGE),
            Map.entry(Pattern.compile("(?iU)\\b(marital|married|spouse|children|family status|civil status"
                    + "|family(?![\\s-]+(business|businesses|office|firm|firms|company|companies|owned|run))"
                    + "|stan cywilny|dzieci|familienstand|verheiratet|(?-i:Kinder)|état civil|etat civil"
                    + "|situation familiale|mariée?|enfants|estado civil|hijos|stato civile|الحالة الاجتماعية)\\b"),
                    ReportTemplateField.CANDIDATE_MARITAL_STATUS),
            Map.entry(Pattern.compile("(?iU)\\b(nationality|nationalities|citizenship|passport|narodowo\\w*"
                    + "|obywatel\\w*|staatsangehörigkeit|staatsbürgerschaft|nationalität|nationalité|citoyenneté"
                    + "|nacionalidad|nazionalità|cittadinanza|الجنسية)\\b"), ReportTemplateField.CANDIDATE_NATIONALITY),
            Map.entry(Pattern.compile("(?iU)\\b(gender|sex|płeć|geschlecht|sexe|sexo|sesso|الجنس)\\b"),
                    ReportTemplateField.CANDIDATE_GENDER));

    private static final Pattern NEVER_FILLED = Pattern.compile(
            "(?iU)\\b(religion|religious|faith|health|medical|disability|disabilities|disabled|ethnicity|ethnic|race"
                    + "|wyznanie|religia|zdrowie|konfession|gesundheit|behinderung|santé|handicap|ethnie|religión"
                    + "|salud|etnia)\\b");

    /**
     * Statements, not the words of an ask: "a Polish national", "married with two children", "aged 48". Kept narrow,
     * so a healthcare career or a family business is still written.
     */
    private static final List<Pattern> STATED = List.of(
            Pattern.compile("(?iU)\\b((aged|age of|w wieku|im alter von|âgée? de)\\s+\\d{2}"
                    + "|\\d{2}[\\s-]+years?[\\s-]+old|\\d{2} years of age|\\d{2} jahre alt|born (in|on)"
                    + "|date of birth|year of birth|urodzon\\w*|geboren|née? (le|en) \\d)\\b"),
            Pattern.compile("(?iU)\\b(married|unmarried|divorced|widowed|spouse|husband|wife|fianc[ée]e?|marital"
                    + "|pregnan\\w*|maternity|paternity|single (mother|father|parent)|(father|mother) of"
                    + "|(his|her|their|two|three|four|five|six|\\d+|young|grown-up|adult)"
                    + " (children|kids|sons|daughters)"
                    + "|żonat\\w*|zamężn\\w*|mężatk\\w*|rozwiedzion\\w*|verheiratet|geschieden|ehefrau|ehemann"
                    + "|mariée?|divorcée?|épouse|époux|célibataire)\\b"),
            Pattern.compile("(?iU)\\b(nationality|nationalities|citizenship|citizen of|passport|obywatel\\w*"
                    + "|narodowoś\\w*|staatsangehörigkeit|staatsbürger\\w*|nationalität|nationalité|citoyen\\w*)\\b"),
            Pattern.compile("(?U)\\b(an?|An?) \\p{Lu}\\p{L}+ (national|citizen)\\b"),
            Pattern.compile("(?U)\\b[Oo]f \\p{Lu}\\p{L}+ (descent|origin|heritage|extraction)\\b"),
            Pattern.compile("(?iU)\\b(gender|transgender|non-binary|nonbinary|płeć|geschlecht|sexe"
                    + "|(female|male) (candidate|executive|leader|director|manager|professional)|as a (woman|man))\\b"),
            Pattern.compile("(?iU)\\b(religi\\w*|wyznani\\w*|(his|her|their) faith|ethnicity|ethnic origin|ethnically"
                    + "|racial|diagnosed|illness|ill health|sick leave|medical condition|disability|burnout|burn-out"
                    + "|depression|(his|her|their) (illness|mental health|diagnosis)"
                    + "|(his|her) (health|condition))\\b"));

    private static final String CURRENCY = "(?:[$€£¥]|\\b(?:usd|eur|gbp|pln|chf|aed|sar|qar|kwd|zł|zl)\\b)";

    private static final Pattern FIGURE = Pattern.compile("(?iU)" + CURRENCY + "\\s?\\d|\\d[\\d,.\\s]*"
            + "(?:k|m|mn|million|thousand|tys\\.?)?\\s?" + CURRENCY + "|\\b\\d+(?:[.,]\\d+)?\\s?(?:k\\b|%)");

    private static final Pattern PAY = Pattern.compile("(?iU)\\b(salary|salaries|bonus|bonuses|remuneration"
            + "|compensation|earns|package|per annum|p\\.a|base pay|wynagrodzeni\\w*|pensj\\w*|gehalt|vergütung"
            + "|salaire|rémunération|salario|retribuzione)\\b");

    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[.!?;])\\s+|\\R");

    private SensitiveAsks() {
    }

    /** The sensitive field a template's words ask for, the first named where they name several. */
    static Optional<ReportTemplateField> asked(String asked) {
        return ASKS.stream()
                .filter(entry -> entry.getKey().matcher(asked).find())
                .map(Map.Entry::getValue)
                .findFirst();
    }

    /** Whether the words ask for a person's religion, health or ethnicity. */
    static boolean asksWhatIsNeverFilled(String asked) {
        return NEVER_FILLED.matcher(asked).find();
    }

    /**
     * A custom part written to what it asks: refused where a person's age, family, nationality or gender, or their
     * religion, health or ethnicity, is what the template, the label or the instruction asks for.
     */
    static boolean asksWhatIsNeverWritten(DocxOutline outline, TemplatePart part, @Nullable String label,
                                          @Nullable String instruction) {
        String around = outline.paragraph(part.paragraph())
                .map(paragraph -> contextOf(outline, paragraph, part.replace(), part.asks(), label, instruction))
                .orElse(part.asks() + " " + label + " " + instruction);
        return asked(around).isPresent() || asksWhatIsNeverFilled(around);
    }

    /**
     * What a part is asked for: its own words, the label and instruction it is given, the rest of its line where it
     * fills a blank in one, and the short label cells beside it in its table row.
     */
    static String contextOf(DocxOutline outline, OutlineParagraph paragraph, @Nullable String replace, String asks,
                            @Nullable String label, @Nullable String instruction) {
        StringBuilder around = new StringBuilder(asks);
        around.append(' ').append(label == null ? "" : label)
                .append(' ').append(instruction == null ? "" : instruction);
        if (replace != null) {
            around.append(' ').append(paragraph.text().replace(replace, " "));
        }
        if (paragraph.row() != null) {
            outline.paragraphsOfRow(paragraph.row()).stream()
                    .filter(id -> !id.equals(paragraph.id()))
                    .map(outline::paragraph).flatMap(Optional::stream)
                    .map(OutlineParagraph::text)
                    .filter(text -> text.length() <= LONGEST_ROW_LABEL)
                    .forEach(text -> around.append(' ').append(text));
        }
        return around.toString();
    }

    /** Whether written text states what is never written about a person, or a figure of their pay. */
    static boolean statesWhatIsNeverWritten(String text) {
        return STATED.stream().anyMatch(pattern -> pattern.matcher(text).find()) || statesPay(text);
    }

    /** A sentence naming pay with a sum or a share in it: "a base of €280k", "a 40% bonus". */
    static boolean statesPay(String text) {
        for (String sentence : SENTENCE_END.split(text)) {
            if (PAY.matcher(sentence).find() && FIGURE.matcher(sentence).find()) {
                return true;
            }
        }
        return false;
    }
}
