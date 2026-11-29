package app.lightmove.api.confidentialreport.model;

import java.util.UUID;

/** A draft asked for, published in the asking transaction so the worker wakes once it commits. */
public record ConfidentialReportQueued(UUID reportId) {}
