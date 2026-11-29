package app.lightmove.api.enrichment.candidate.service;

import app.lightmove.api.candidate.constant.EvidenceSourceKind;
import app.lightmove.api.candidate.model.EvidenceSource;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A person's notes, documents and, for the assessment alone, the transcripts of the position's recorded calls, written
 * out for a prompt with emails and phone numbers already taken out. Every block carries the id a draft cites it by —
 * {@code N1}, {@code D1}, {@code T1} — and {@code sources} resolves each id sent to what it names.
 */
record MaterialText(String notes, String documents, String transcripts, int noteCount, int documentCount,
                    int transcriptCount, Map<String, EvidenceSource> sources) {

    static final String NONE_ON_FILE = "none on file";

    /** The profile's id: it is always sent, so a draft may always cite it. */
    static final String PROFILE_ID = EvidenceSourceKind.PROFILE.idPrefix();

    static final EvidenceSource PROFILE = new EvidenceSource(EvidenceSourceKind.PROFILE, null, "LinkedIn profile",
            null);

    static final MaterialText NONE = new MaterialText(NONE_ON_FILE, NONE_ON_FILE, 0, 0);

    MaterialText {
        sources = Collections.unmodifiableMap(new LinkedHashMap<>(sources));
    }

    MaterialText(String notes, String documents, int noteCount, int documentCount) {
        this(notes, documents, NONE_ON_FILE, noteCount, documentCount, 0, Map.of());
    }

    MaterialText withoutTranscripts() {
        return withTranscripts(NONE_ON_FILE, 0, Map.of());
    }

    MaterialText withTranscripts(String text, int count, Map<String, EvidenceSource> transcriptSources) {
        Map<String, EvidenceSource> kept = new LinkedHashMap<>();
        sources.forEach((id, source) -> {
            if (source.kind() != EvidenceSourceKind.TRANSCRIPT) {
                kept.put(id, source);
            }
        });
        kept.putAll(transcriptSources);
        return new MaterialText(notes, documents, text, noteCount, documentCount, count, kept);
    }

    /** Every id a draft may cite: the profile and each block sent. */
    Map<String, EvidenceSource> citable() {
        Map<String, EvidenceSource> citable = new LinkedHashMap<>();
        citable.put(PROFILE_ID, PROFILE);
        citable.putAll(sources);
        return citable;
    }

    /** Whether anything sent records behaviour seen or heard: a note or a call transcript. */
    boolean speaksToBehaviour() {
        return sources.values().stream().anyMatch(source -> source.kind().evidencesBehaviour());
    }
}
