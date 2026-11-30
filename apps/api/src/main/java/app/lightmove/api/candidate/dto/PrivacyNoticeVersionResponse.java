package app.lightmove.api.candidate.dto;

import java.time.Instant;

/** One published version of the firm's privacy notice (#1474); {@code current} is the one tellings record now. */
public record PrivacyNoticeVersionResponse(String version, String noticeUrl, Instant publishedAt,
                                           String publishedByName, boolean current) {}
