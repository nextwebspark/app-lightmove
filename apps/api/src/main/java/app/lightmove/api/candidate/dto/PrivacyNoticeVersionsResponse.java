package app.lightmove.api.candidate.dto;

import java.util.List;

/** Every published version, newest first, and how many people were last told under one that is not current. */
public record PrivacyNoticeVersionsResponse(List<PrivacyNoticeVersionResponse> versions, long toldUnderOlder) {}
