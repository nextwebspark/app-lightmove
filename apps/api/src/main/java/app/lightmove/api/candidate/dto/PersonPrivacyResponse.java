package app.lightmove.api.candidate.dto;

import java.time.Instant;
import java.util.List;

/**
 * The drawer's Privacy row (#923). {@code lawfulBasis} is the basis in force, a {@code LawfulBasis} wire token, and
 * {@code basisIsDefault} says it is the workspace's rather than one recorded on the person. {@code noticeChannel} is
 * a {@code PrivacyNoticeChannel} wire token; both notice fields are null for someone never told. {@code optedOutAt} is
 * when their own stop link set the do not contact that stands now. {@code consents} are the purposes they were asked
 * about (#1267), and {@code consentWarning} says their basis is consent with no consent to keep them on file, or for a
 * position, in force — a warning, never a block. {@code noticeVersion} is the firm's notice version they were last told
 * under and {@code currentNoticeVersion} the one in force now (#1474): a firm on Uncava's standard notice is under its
 * edition ({@code StandardNoticeEdition}, V285), and either is null only where the firm had its own link and no version.
 * {@code standing} is their consent colour and when the retention review lists them from (#1475); null outside
 * consent mode, where nothing draws it.
 */
public record PersonPrivacyResponse(
        String lawfulBasis,
        boolean basisIsDefault,
        String basisSetByName,
        Instant basisSetAt,
        Instant notifiedAt,
        String noticeChannel,
        String noticeVersion,
        String currentNoticeVersion,
        Instant optedOutAt,
        List<PersonConsentResponse> consents,
        boolean consentWarning,
        ConsentStandingResponse standing
) {}
