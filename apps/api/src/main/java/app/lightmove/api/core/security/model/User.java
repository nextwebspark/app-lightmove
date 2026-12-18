package app.lightmove.api.core.security.model;
import app.lightmove.api.common.time.constant.DateFormatStyle;
import app.lightmove.api.common.time.constant.TimeFormatStyle;
import app.lightmove.api.core.persistence.model.BaseEntity;
import app.lightmove.api.core.security.constant.UserKind;
import app.lightmove.api.core.security.constant.UserStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A person who can sign in. Tenant-agnostic: workspaces are reached only through {@code WorkspaceMember}. */
@Entity
@Table(name = "app_lm_user")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED) // for JPA only
public class User extends BaseEntity {

    /** What a deleted account is called wherever its old rows are drawn. */
    public static final String FORMER_MEMBER_NAME = "Former member";

    /** RFC 6761's reserved domain: mail to it is never delivered, so no reset or invitation ever reaches anyone. */
    public static final String SERVICE_ACCOUNT_DOMAIN = "service.uncava.invalid";

    /** The same reserved domain for a former colleague's placeholder (V262): it blocks nobody's real address. */
    public static final String FORMER_COLLEAGUE_DOMAIN = "former.uncava.invalid";

    public static final int MAX_FULL_NAME = 160;

    /** V25's reserved source: the person's own photo, or their removal of one. No registration id may take it. */
    public static final String UPLOADED_AVATAR_SOURCE = "USER";

    @Column(nullable = false, unique = true)
    private String email;

    /** Null for a federated-only user. */
    @Column(name = "password_hash")
    private String passwordHash;

    @Setter
    @Column(name = "full_name", nullable = false, length = MAX_FULL_NAME)
    private String fullName;

    /** Descriptive only; authority is the workspace role. */
    @Setter
    @Column(length = 120)
    private String title;

    /** Shown in the person's email signature. */
    @Setter
    @Column(name = "phone", length = 40)
    private String phone;

    /** Their own LinkedIn profile, canonical {@code https://www.linkedin.com/in/<slug>}. */
    @Setter
    @Column(name = "linkedin_url", length = 255)
    private String linkedinUrl;

    @Column(name = "avatar_url")
    private String avatarUrl;

    /** An uppercased registration id, or {@link #UPLOADED_AVATAR_SOURCE}; written only with its picture. */
    @Column(name = "avatar_source", length = 32)
    private String avatarSource;

    /** A zone the person pinned, or null for Automatic (V212); read through {@code DateTimePreferenceService}. */
    @Setter
    @Column(length = 64)
    private String timezone;

    /** The zone this person's browser last reported: their clock while nothing is pinned. */
    @Column(name = "device_time_zone", length = 64)
    private String deviceTimeZone;

    @Column(name = "device_time_zone_at")
    private Instant deviceTimeZoneAt;

    /** Null keeps the workspace's. */
    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "date_format", length = 16)
    private DateFormatStyle dateFormat;

    /** Null keeps the workspace's. */
    @Setter
    @Enumerated(EnumType.STRING)
    @Column(name = "time_format", length = 4)
    private TimeFormatStyle timeFormat;

    /** Null follows the workspace's (docs/languages.md). */
    @Setter
    @Column(length = 16)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private UserStatus status = UserStatus.PENDING_VERIFICATION;

    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "kind", nullable = false, length = 16, updatable = false)
    private UserKind kind = UserKind.PERSON;

    @Column(name = "failed_login_attempts", nullable = false)
    private int failedLoginAttempts;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "terms_accepted_at")
    private Instant termsAcceptedAt;

    @Column(name = "privacy_policy_version", length = 32)
    private String privacyPolicyVersion;

    /** Where the next sign-in opens; set on explicit choices only, never by a background refresh. */
    @Column(name = "last_workspace_id")
    private UUID lastWorkspaceId;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    /**
     * Whether a provider's sign-in may supply the picture. Only the current picture's source may replace it; anyone
     * else may only fill an empty one — otherwise a photo-less account's monogram replaced a real photo. A null source
     * predates V25 and is claimed once. The person's own choice, an upload or a removal, is never replaced.
     */
    public boolean mayTakeAvatarFrom(String source) {
        if (source == null || UPLOADED_AVATAR_SOURCE.equals(source) || UPLOADED_AVATAR_SOURCE.equals(avatarSource)) {
            return false;
        }
        return avatarUrl == null || avatarUrl.isBlank() || avatarSource == null || avatarSource.equals(source);
    }

    /** The caller has decided who may supply it ({@link #mayTakeAvatarFrom}, or the person's own upload). */
    public void showAvatar(String source, String link) {
        this.avatarUrl = link;
        this.avatarSource = source;
    }

    /** Initials from now on, and no provider sign-in brings a picture back: removing it was the person's choice. */
    public void removeAvatar() {
        this.avatarUrl = null;
        this.avatarSource = UPLOADED_AVATAR_SOURCE;
    }

    /**
     * Whether the person may upload or remove their own photo. Always, for now: once a workspace can enforce its
     * identity provider's sign-in, a member of one holds the directory's photo here, in every workspace.
     */
    public boolean isAvatarEditable() {
        return true;
    }

    /**
     * A workspace key's own account (V251): changes the key makes are attributed to it. No password and an address
     * under {@code .invalid}, so it can neither sign in nor be sent a reset; it is given no membership.
     */
    public static User serviceAccountFor(String keyName) {
        User user = new User();
        user.email = "svc-" + UUID.randomUUID() + "@" + SERVICE_ACCOUNT_DOMAIN;
        user.fullName = keyName + " (workspace key)";
        user.status = UserStatus.ACTIVE;
        user.emailVerifiedAt = Instant.now();
        user.kind = UserKind.SERVICE;
        return user;
    }

    /**
     * A migration's own account (docs/data-migration.md, "Who writes into a customer's workspace"): what its loaded
     * rows name where the source names nobody. Like a key's, it cannot sign in and holds no membership.
     */
    public static User serviceAccountForMigration(String migrationRef) {
        User user = serviceAccountFor(migrationRef);
        user.fullName = "Uncava migration " + migrationRef;
        return user;
    }

    public boolean isServiceAccount() {
        return kind == UserKind.SERVICE;
    }

    /**
     * The author of migrated records who never joined (V262), under the name the source gave them: no password, an
     * address under {@code .invalid} and no membership, so nobody signs in as it or is mailed through it.
     */
    public static User formerColleague(String sourceName) {
        String name = sourceName.strip();
        if (name.isEmpty()) {
            name = FORMER_MEMBER_NAME;
        }
        if (name.codePointCount(0, name.length()) > MAX_FULL_NAME) {
            name = name.substring(0, name.offsetByCodePoints(0, MAX_FULL_NAME)).strip();
        }
        User user = new User();
        user.email = "former-" + UUID.randomUUID() + "@" + FORMER_COLLEAGUE_DOMAIN;
        user.fullName = name;
        user.status = UserStatus.ACTIVE;
        user.emailVerifiedAt = Instant.now();
        user.kind = UserKind.FORMER_COLLEAGUE;
        return user;
    }

    public boolean isFormerColleague() {
        return kind == UserKind.FORMER_COLLEAGUE;
    }

    /** A person's own account: the only kind with a mailbox, a password or a session. */
    public boolean isPerson() {
        return kind == UserKind.PERSON;
    }

    /** A placeholder's name goes with its workspace; the row stays so what it wrote still resolves. */
    public void forgetFormerColleague(Instant now) {
        this.fullName = FORMER_MEMBER_NAME;
        this.status = UserStatus.DELETED;
        this.deletedAt = now;
    }

    /** The caller hashes; the domain never sees a plaintext credential. */
    public static User registerLocal(String email, String passwordHash, String fullName,
                                     Instant termsAcceptedAt, String privacyPolicyVersion) {
        User user = new User();
        user.email = email;
        user.passwordHash = passwordHash;
        user.fullName = fullName;
        user.status = UserStatus.PENDING_VERIFICATION;
        user.termsAcceptedAt = termsAcceptedAt;
        user.privacyPolicyVersion = privacyPolicyVersion;
        return user;
    }

    /**
     * Starts verified and active: the provider has already proven the address. No picture yet — the provider's is
     * copied in once the sign-in commits.
     */
    public static User registerFederated(String email, String fullName, Instant verifiedAt,
                                         Instant termsAcceptedAt, String privacyPolicyVersion) {
        User user = new User();
        user.email = email;
        user.fullName = fullName;
        user.status = UserStatus.ACTIVE;
        user.emailVerifiedAt = verifiedAt;
        user.termsAcceptedAt = termsAcceptedAt;
        user.privacyPolicyVersion = privacyPolicyVersion;
        return user;
    }

    public boolean owesTermsAcceptance(String currentVersion) {
        return !currentVersion.equals(privacyPolicyVersion);
    }

    public void acceptTerms(String version, Instant acceptedAt) {
        this.privacyPolicyVersion = version;
        this.termsAcceptedAt = acceptedAt;
    }

    /** Whoever opened an account nobody verified ticked for themselves, not for the mailbox's owner. */
    public void forgetTermsAcceptance() {
        this.privacyPolicyVersion = null;
        this.termsAcceptedAt = null;
    }

    /** @return whether the device moved to another zone, which only then is recorded */
    public boolean reportDeviceTimeZone(String zone, Instant now) {
        if (zone.equals(deviceTimeZone)) {
            return false;
        }
        this.deviceTimeZone = zone;
        this.deviceTimeZoneAt = now;
        return true;
    }

    public boolean isTimeZoneAutomatic() {
        return timezone == null;
    }

    public boolean hasPassword() {
        return passwordHash != null;
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && lockedUntil.isAfter(now);
    }

    public void markEmailVerified(Instant now) {
        if (isEmailVerified()) {
            return;
        }
        this.emailVerifiedAt = now;
        if (status == UserStatus.PENDING_VERIFICATION) {
            this.status = UserStatus.ACTIVE;
        }
    }

    /** A fixed lock window, not escalating: an indefinite lock hands an attacker a denial of service. */
    public void recordFailedLogin(Instant now, int maxAttempts, Duration lockDuration) {
        this.failedLoginAttempts++;
        if (this.failedLoginAttempts >= maxAttempts) {
            this.lockedUntil = now.plus(lockDuration);
        }
    }

    public void recordSuccessfulLogin(Instant now) {
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = now;
    }

    public void rememberWorkspace(UUID workspaceId) {
        this.lastWorkspaceId = workspaceId;
    }

    public void changePassword(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public void discardPassword() {
        this.passwordHash = null;
    }

    /**
     * Account deletion: the row stays, so whatever names its id still resolves, but nothing on it identifies the
     * person any more. The address becomes one no mailbox answers, unique by the id, so the real one can sign up
     * afresh.
     */
    public void anonymise(Instant now) {
        this.email = "deleted-" + getId() + "@deleted.invalid";
        this.passwordHash = null;
        this.fullName = FORMER_MEMBER_NAME;
        this.title = null;
        this.phone = null;
        this.linkedinUrl = null;
        this.avatarUrl = null;
        this.avatarSource = null;
        this.status = UserStatus.DELETED;
        this.failedLoginAttempts = 0;
        this.lockedUntil = null;
        this.lastLoginAt = null;
        this.lastWorkspaceId = null;
        this.deletedAt = now;
    }

    public boolean isDeleted() {
        return status == UserStatus.DELETED;
    }

    public void attachLocalPassword(String passwordHash) {
        if (hasPassword()) {
            throw new IllegalStateException("User already has a password");
        }
        this.passwordHash = passwordHash;
    }
}
