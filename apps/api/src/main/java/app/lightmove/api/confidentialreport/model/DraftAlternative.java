package app.lightmove.api.confidentialreport.model;

import app.lightmove.api.confidentialreport.constant.ReportSource;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** One of two or more values the sources disagree on, which the researcher picks between. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record DraftAlternative(ReportSource source, String from, String value, String quote) {}
