package app.lightmove.api.candidate.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A new version of the firm's notice: a name never used before, and the https link to it. */
public record PublishPrivacyNoticeVersionRequest(@NotBlank @Size(max = 32) String version,
                                                 @NotBlank @Size(max = 2048) String noticeUrl) {}
