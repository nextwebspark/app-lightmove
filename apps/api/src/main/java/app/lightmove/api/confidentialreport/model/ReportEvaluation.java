package app.lightmove.api.confidentialreport.model;

import java.util.List;

/** The consultant's evaluation, each part a list of paragraphs (or, for what they bring, of points). */
public record ReportEvaluation(List<String> summary, List<String> brings, List<String> workingStyle,
                               List<String> motivation) {

    public ReportEvaluation {
        summary = List.copyOf(summary);
        brings = List.copyOf(brings);
        workingStyle = List.copyOf(workingStyle);
        motivation = List.copyOf(motivation);
    }

    public boolean isEmpty() {
        return summary.isEmpty() && brings.isEmpty() && workingStyle.isEmpty() && motivation.isEmpty();
    }
}
