package app.lightmove.api.core.security.apikey;

import app.lightmove.api.common.constant.ApiValueEnum;
import com.fasterxml.jackson.annotation.JsonValue;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What a key may read or change, and {@link #MCP_USE}, where it may reach it from. V250's CHECK lists the same tokens.
 * A write scope is a key's alone for now: an OAuth client is offered only {@link #oauthScopes()}, the reads.
 */
public enum ApiKeyScope implements ApiValueEnum {

    PROJECTS_READ("projects:read"),
    COMPANIES_READ("companies:read"),
    CANDIDATES_READ("candidates:read"),

    /** Executives' emails and phone numbers — personal data, so never implied by {@link #CANDIDATES_READ}. */
    CANDIDATE_CONTACTS_READ("candidates.contacts:read"),

    /** Executives' packages — personal data, so never implied by {@link #CANDIDATES_READ}. */
    CANDIDATE_COMPENSATION_READ("candidates.compensation:read"),

    /**
     * Executives' local-national status, nationality and gender as the team recorded them — nationality can reveal
     * ethnic origin (Art. 9), so never implied by {@link #CANDIDATES_READ} (#922, #1468).
     */
    CANDIDATE_DEMOGRAPHICS_READ("candidates.demographics:read"),

    /** Opens positions and sets their target date. Implies {@link #PROJECTS_READ}. */
    PROJECTS_WRITE("projects:write"),

    /** A position's executives: their status and stage. Implies {@link #CANDIDATES_READ}, nothing personal. */
    CANDIDATES_WRITE("candidates:write"),

    /** A position's companies: their stage. Implies {@link #COMPANIES_READ}. */
    COMPANIES_WRITE("companies:write"),

    /** The tasks on a position's executives: what is due, for whom. Staff work, never a client's. */
    TASKS_READ("tasks:read"),

    /** Plans tasks and marks them done or open again. Implies {@link #TASKS_READ}. */
    TASKS_WRITE("tasks:write"),

    /**
     * The documents filed on a position's executives, their files included: CVs are personal data, so never implied by
     * {@link #CANDIDATES_READ}, and every download is audited as the screens' is.
     */
    DOCUMENTS_READ("documents:read"),

    /** Files a document on an executive. Implies {@link #DOCUMENTS_READ}. */
    DOCUMENTS_WRITE("documents:write"),

    /**
     * The notes the team keeps on a position's companies and executives: staff work, and personal data about the
     * executives, so never implied by {@link #CANDIDATES_READ} or {@link #COMPANIES_READ}.
     */
    NOTES_READ("notes:read"),

    /** Adds a note on a company or an executive. Implies {@link #NOTES_READ}. */
    NOTES_WRITE("notes:write"),

    /** The workspace's tags for its talent pool. */
    PEOPLE_READ("people:read"),

    /** Tags and untags the talent pool's people. Implies {@link #PEOPLE_READ}. */
    PEOPLE_WRITE("people:write"),

    /**
     * Lets a key register its own webhook subscriptions (V288) for the events its reads cover, and reads nothing by
     * itself: an event of a type the key cannot read is never sent to it.
     */
    WEBHOOKS_SUBSCRIBE("webhooks:subscribe"),

    /**
     * Opens the MCP server to a key, opt-in, and reads nothing by itself. Never an OAuth scope: an MCP client's token is
     * for the MCP server already.
     */
    MCP_USE("mcp:use");

    private static final List<ApiKeyScope> DATA_SCOPES = Arrays.stream(values())
            .filter(scope -> scope != MCP_USE && scope != WEBHOOKS_SUBSCRIBE)
            .toList();

    /** What the consent screen draws today; a scope it cannot name is never offered, so never granted unseen. */
    private static final List<ApiKeyScope> OAUTH_SCOPES = List.of(PROJECTS_READ, COMPANIES_READ, CANDIDATES_READ,
            CANDIDATE_CONTACTS_READ, CANDIDATE_COMPENSATION_READ, CANDIDATE_DEMOGRAPHICS_READ);

    private final String value;

    ApiKeyScope(String value) {
        this.value = value;
    }

    @Override
    @JsonValue
    public String value() {
        return value;
    }

    public boolean isWrite() {
        return value.endsWith(":write");
    }

    /** The read a write implies, as a restricted key's write implies its read; empty for a read. */
    public Optional<ApiKeyScope> impliedRead() {
        return switch (this) {
            case PROJECTS_WRITE -> Optional.of(PROJECTS_READ);
            case CANDIDATES_WRITE -> Optional.of(CANDIDATES_READ);
            case COMPANIES_WRITE -> Optional.of(COMPANIES_READ);
            case TASKS_WRITE -> Optional.of(TASKS_READ);
            case DOCUMENTS_WRITE -> Optional.of(DOCUMENTS_READ);
            case NOTES_WRITE -> Optional.of(NOTES_READ);
            case PEOPLE_WRITE -> Optional.of(PEOPLE_READ);
            default -> Optional.empty();
        };
    }

    /** The scopes that read or change something: everything but {@link #MCP_USE} and {@link #WEBHOOKS_SUBSCRIBE}. */
    public static List<ApiKeyScope> dataScopes() {
        return DATA_SCOPES;
    }

    /** What an OAuth client may ask for and a consent may grant: the reads the consent screen draws. */
    public static List<ApiKeyScope> oauthScopes() {
        return OAUTH_SCOPES;
    }
}
