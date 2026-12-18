package app.lightmove.api.core.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The root of every tunable, as immutable records: a mistyped key fails at startup, not as a
 * {@code null} at 3am. Each branch is its own {@code *Settings} record in this package.
 */
@ConfigurationProperties(prefix = "lightmove")
public record LightMoveProperties(
        AuthSettings auth,
        EmailSettings email,
        WebSettings web,
        CompanySettings company,
        PositionSettings position,
        LlmSettings llm,
        EnrichmentSettings enrichment,
        ResilienceSettings resilience,
        CustomColumnSettings customColumn,
        SpreadsheetImportSettings spreadsheetImport,
        MapboxSettings mapbox,
        TalentMapSettings talentMap,
        ExportSettings export,
        ReportSettings report,
        AssistantSettings assistant,
        OutreachSettings outreach,
        StorageSettings storage,
        PersonDocumentSettings personDocuments,
        CredentialEncryptionSettings crypto,
        RecallSettings recall,
        PublicApiSettings publicApi,
        McpSettings mcp,
        BillingSettings billing,
        NotificationSettings notifications,
        NoteSettings notes,
        RowLevelSecuritySettings rowLevelSecurity,
        AvatarSettings avatars,
        RetentionSettings retention,
        DataProtectionSettings dataProtection,
        LegalSettings legal,
        PlatformSettings platform,
        AiSettings ai,
        PdfConverterSettings pdfConverter,
        MigrationSettings migration,
        LanguageSettings languages
) {

    public LightMoveProperties {
        legal = legal == null ? LegalSettings.none() : legal;
        platform = platform == null ? PlatformSettings.defaults() : platform;
        ai = ai == null ? AiSettings.defaults() : ai;
        migration = migration == null ? MigrationSettings.defaults() : migration;
        languages = languages == null ? LanguageSettings.defaults() : languages;
    }
}
