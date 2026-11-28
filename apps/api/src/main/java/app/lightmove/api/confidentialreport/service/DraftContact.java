package app.lightmove.api.confidentialreport.service;

import static app.lightmove.api.confidentialreport.service.NullSafe.joined;
import static app.lightmove.api.confidentialreport.service.NullSafe.withoutNulls;

import app.lightmove.api.candidate.constant.ContactKind;
import app.lightmove.api.candidate.dto.CandidateContactsDto;
import app.lightmove.api.candidate.dto.CandidateEmailDto;
import app.lightmove.api.candidate.dto.CandidatePhoneDto;
import java.util.Comparator;
import org.springframework.util.StringUtils;

/**
 * A report's contact line: a personal email and a personal phone from the record, the primary first. Never a work one,
 * since the report goes to a prospective employer, nor one of no known kind, which may be a work one.
 */
final class DraftContact {

    private static final String SEPARATOR = " · ";

    private DraftContact() {
    }

    static String of(CandidateContactsDto contacts) {
        if (contacts == null) {
            return null;
        }
        String email = withoutNulls(contacts.emails()).stream()
                .filter(candidate -> isPersonal(candidate.kind()) && StringUtils.hasText(candidate.address()))
                .sorted(Comparator.comparing(CandidateEmailDto::primary).reversed())
                .map(CandidateEmailDto::address)
                .findFirst().orElse(null);
        String phone = withoutNulls(contacts.phones()).stream()
                .filter(candidate -> isPersonal(candidate.kind()))
                .sorted(Comparator.comparing(CandidatePhoneDto::primary).reversed())
                .map(candidate -> StringUtils.hasText(candidate.international()) ? candidate.international()
                        : candidate.number())
                .filter(StringUtils::hasText)
                .findFirst().orElse(null);
        return joined(SEPARATOR, email, phone);
    }

    private static boolean isPersonal(String kind) {
        return ContactKind.fromValue(kind) == ContactKind.PERSONAL;
    }
}
