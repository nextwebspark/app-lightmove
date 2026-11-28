package app.lightmove.api.dataimport.service;

import static app.lightmove.api.dataimport.constant.ImportTargetField.*;

import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.candidate.dto.SaveCandidateRequest;
import app.lightmove.api.customcolumn.constant.CustomColumnTarget;
import app.lightmove.api.dataimport.constant.ImportTargetField;
import app.lightmove.api.triagecompany.dto.CaptureCompanyRequest;
import app.lightmove.api.triagecompany.dto.EditTriageCompanyRequest;
import app.lightmove.api.triagecompany.dto.TriageCompanyResponse;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Component;

/** Builds the Companies drawer's own requests from one spreadsheet row, laid over what is stored. */
@Component
class ImportRequestBuilder {

    CaptureCompanyRequest captureRequestFor(String companyName, RowFields fields) {
        return new CaptureCompanyRequest(
                RowValues.text(companyName, 200),
                // Its own door, so the Source badge says the figure came from a spreadsheet.
                "csv",
                "inUniverse",
                RowValues.text(fields.field(COMPANY_INDUSTRY), 200),
                RowValues.text(fields.field(COMPANY_COUNTRY), 100),
                RowValues.text(fields.field(COMPANY_CITY), 100),
                RowValues.integer(fields.field(COMPANY_EMPLOYEES)),
                RowValues.number(fields.field(COMPANY_REVENUE)),
                foundedYearOf(fields),
                RowValues.text(fields.field(COMPANY_WEBSITE), 500),
                RowValues.linkedinCompany(fields.field(COMPANY_LINKEDIN)),
                RowValues.text(fields.field(COMPANY_DESCRIPTION), 2000),
                null,
                companyNoteOf(fields),
                fields.customValues(CustomColumnTarget.COMPANY));
    }

    String companyNoteOf(RowFields fields) {
        return RowValues.text(fields.field(COMPANY_NOTE), 2000);
    }

    /** An edit replaces a company whole, so a blank cell restates the stored value rather than clearing it. */
    EditTriageCompanyRequest editRequestFor(TriageCompanyResponse held, String companyName, RowFields fields) {
        return new EditTriageCompanyRequest(
                firstOf(RowValues.text(companyName, 200), held.companyName()),
                firstOf(RowValues.text(fields.field(COMPANY_INDUSTRY), 200), held.industry()),
                firstOf(RowValues.text(fields.field(COMPANY_COUNTRY), 100), held.companyCountry()),
                firstOf(RowValues.text(fields.field(COMPANY_CITY), 100), held.companyCity()),
                firstOf(RowValues.integer(fields.field(COMPANY_EMPLOYEES)), held.numEmployees()),
                firstOf(RowValues.number(fields.field(COMPANY_REVENUE)), held.annualRevenue()),
                firstOf(foundedYearOf(fields), held.foundedYear()),
                firstOf(RowValues.text(fields.field(COMPANY_WEBSITE), 500), held.website()),
                firstOf(RowValues.linkedinCompany(fields.field(COMPANY_LINKEDIN)), held.companyLinkedinUrl()),
                firstOf(RowValues.text(fields.field(COMPANY_DESCRIPTION), 2000), held.shortDescription()),
                fields.customValues(CustomColumnTarget.COMPANY));
    }

    /** The same overlay for a person; {@code held} is null when creating. */
    SaveCandidateRequest candidateRequestFor(CandidateResponse held, UUID triageCompanyId,
                                             String companyName, String personName, RowFields fields) {
        return new SaveCandidateRequest(
                triageCompanyId,
                overlay(RowValues.text(personName, 200), held, CandidateResponse::fullName),
                overlay(RowValues.text(fields.field(CANDIDATE_TITLE), 200), held, CandidateResponse::title),
                overlay(RowValues.seniority(fields.field(CANDIDATE_SENIORITY)), held, CandidateResponse::seniority),
                // Never from the file: a spreadsheet's "status" is its sender's pipeline, not this mandate's.
                storedOf(held, CandidateResponse::status),
                overlay(RowValues.text(companyName, 200), held, CandidateResponse::companyName),
                // Only the file's contacts: the ledger keeps what the person already holds.
                RowValues.email(fields.field(CANDIDATE_EMAIL)),
                RowValues.text(fields.field(CANDIDATE_PHONE), 50),
                null,
                null,
                overlay(RowValues.linkedinProfile(fields.field(CANDIDATE_LINKEDIN)), held, CandidateResponse::linkedinUrl),
                overlay(RowValues.text(fields.field(CANDIDATE_COUNTRY), 100), held, CandidateResponse::locationCountry),
                overlay(RowValues.text(fields.field(CANDIDATE_CITY), 100), held, CandidateResponse::locationCity),
                overlay(RowValues.text(fields.field(CANDIDATE_NATIONALITY), 100), held, CandidateResponse::nationality),
                overlay(RowValues.gender(fields.field(CANDIDATE_GENDER)), held, CandidateResponse::gender),
                overlay(yearsExperienceOf(fields), held, CandidateResponse::yearsExperience),
                overlay(RowValues.text(fields.field(CANDIDATE_SUMMARY), 4000), held, CandidateResponse::summary),
                // Filed as a shared note, never read back: the same words are not filed twice.
                RowValues.text(fields.field(CANDIDATE_NOTE), 4000),
                compensationFor(held, fields),
                storedOf(held, CandidateResponse::career),
                storedOf(held, CandidateResponse::languages),
                held == null ? "csv" : held.source(),
                storedOf(held, CandidateResponse::sourceUrl),
                fields.customValues(CustomColumnTarget.CANDIDATE),
                null, null, null, null, null, null);
    }

    /**
     * The row's package laid over the stored one. A row in another currency is not taken while an expected package is
     * held: no column restates those figures, and the row's currency would relabel them.
     */
    private static CandidateCompensationDto compensationFor(CandidateResponse held, RowFields fields) {
        CandidateCompensationDto stored = storedOf(held, CandidateResponse::compensation);
        String currency = RowValues.currency(fields.field(CANDIDATE_CURRENCY));
        boolean takesPackage = stored == null || !stored.wouldRelabelExpectations(currency);
        return new CandidateCompensationDto(
                overlay(takesPackage ? currency : null, stored, CandidateCompensationDto::currency),
                overlay(figureOf(fields, CANDIDATE_BASE_SALARY, takesPackage), stored,
                        CandidateCompensationDto::baseSalary),
                overlay(figureOf(fields, CANDIDATE_BONUS, takesPackage), stored, CandidateCompensationDto::bonus),
                overlay(figureOf(fields, CANDIDATE_ALLOWANCES, takesPackage), stored,
                        CandidateCompensationDto::allowances),
                overlay(figureOf(fields, CANDIDATE_LONG_TERM_INCENTIVE, takesPackage), stored,
                        CandidateCompensationDto::longTermIncentive),
                overlay(RowValues.noticePeriod(fields.field(CANDIDATE_NOTICE_PERIOD)), stored,
                        CandidateCompensationDto::noticePeriod),
                storedOf(stored, CandidateCompensationDto::allowanceLines),
                storedOf(stored, CandidateCompensationDto::longTermIncentiveTypes),
                storedOf(stored, CandidateCompensationDto::expectations));
    }

    private static Long figureOf(RowFields fields, ImportTargetField field, boolean takesPackage) {
        return takesPackage ? RowValues.number(fields.field(field)) : null;
    }

    /** Refused rather than truncated by the DTO's own {@code @Max}: a bad year is not a year. */
    private static Integer foundedYearOf(RowFields fields) {
        Integer year = RowValues.integer(fields.field(COMPANY_FOUNDED));
        return year == null || year < 1800 || year > 2100 ? null : year;
    }

    private static Integer yearsExperienceOf(RowFields fields) {
        Integer years = RowValues.integer(fields.field(CANDIDATE_YEARS_EXPERIENCE));
        return years == null || years < 0 || years > 70 ? null : years;
    }

    private static <T> T firstOf(T fromFile, T stored) {
        return fromFile != null ? fromFile : stored;
    }

    private static <S, T> T overlay(T fromFile, S held, Function<S, T> stored) {
        return firstOf(fromFile, storedOf(held, stored));
    }

    private static <S, T> T storedOf(S held, Function<S, T> stored) {
        return held == null ? null : stored.apply(held);
    }
}
