package app.lightmove.api.confidentialreport.model;

import java.util.UUID;

/** A report template's file waiting to be read: the worker looks once the asking transaction commits. */
public record ReportTemplateQueued(UUID versionId) {}
