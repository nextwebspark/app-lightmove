package app.lightmove.api.confidentialreport.model;

import java.util.Map;

/** A degree, course or certificate: when, where or what, a line of detail, and what a firm's template writes for it. */
public record ReportStudy(String when, String name, String detail, Map<String, String> written) {

    public ReportStudy {
        written = written == null ? Map.of() : Map.copyOf(written);
    }

    public ReportStudy(String when, String name, String detail) {
        this(when, name, detail, Map.of());
    }
}
