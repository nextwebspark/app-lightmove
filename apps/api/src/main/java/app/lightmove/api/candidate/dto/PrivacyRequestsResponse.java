package app.lightmove.api.candidate.dto;

import java.time.LocalDate;
import java.util.List;

/** The workspace's open privacy requests, soonest due first, and today in the workspace's zone to count days from. */
public record PrivacyRequestsResponse(List<PrivacyRequestResponse> requests, LocalDate today) {}
