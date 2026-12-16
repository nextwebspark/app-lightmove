package app.lightmove.api.report.service;

import app.lightmove.api.candidate.dto.CandidateCompensationDto;
import app.lightmove.api.candidate.dto.CandidateResponse;
import app.lightmove.api.common.constant.BaseSalaryMode;
import app.lightmove.api.common.constant.BonusBasis;
import app.lightmove.api.common.location.service.Countries;
import app.lightmove.api.core.security.rbac.ProjectAudience;
import app.lightmove.api.position.dto.CompensationDto;
import app.lightmove.api.report.dto.CompensationBandDto;
import app.lightmove.api.report.dto.DisclosureDto;
import app.lightmove.api.report.dto.LocalNationalPayDto;
import app.lightmove.api.report.dto.RemunerationDto;
import app.lightmove.api.report.model.ExecutiveRow;
import app.lightmove.api.report.model.ReportSources;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Chapter three. The brief's band is annualised and widened into a package band the way the brief
 * itself quotes it — bonus on its basis, the incentive as stated — and set beside every executive
 * who disclosed a base salary in the same currency. No conversion: a figure in another currency is
 * counted out loud rather than converted at a rate nobody chose.
 */
@Component
class RemunerationReporter {

    /** The fewest disclosures a side of the local-national comparison needs before its median is shown. */
    static final int RELIABLE_FROM = 5;

    private static final int MONTHS_PER_YEAR = 12;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    RemunerationDto report(ReportSources sources, ProjectAudience audience) {
        CompensationDto brief = sources.compensation();
        CompensationBandDto fixedBand = fixedBandOf(brief);
        CompensationBandDto packageBand = fixedBand == null ? null : packageBandOf(brief, fixedBand);

        List<DisclosureDto> disclosures = new ArrayList<>();
        List<Long> gccPackages = new ArrayList<>();
        List<Long> notLocalPackages = new ArrayList<>();
        int otherCurrency = 0;
        for (ExecutiveRow row : sources.executives()) {
            CandidateResponse executive = row.executive();
            if (!Packages.isDisclosed(executive.compensation())) {
                continue;
            }
            if (!Packages.isInCurrency(executive.compensation(), brief.currency())) {
                otherCurrency++;
                continue;
            }
            disclosures.add(disclosure(row));
            if (row.localNational() != null) {
                (row.localNational().gcc() ? gccPackages : notLocalPackages)
                        .add(Packages.totalOf(executive.compensation()));
            }
        }
        // A client seat reads every disclosure by name, and a median of an odd count is one of them: staff only.
        return new RemunerationDto(brief.currency(), fixedBand, packageBand, disclosures, otherCurrency,
                audience == ProjectAudience.STAFF ? localNationalPayOf(gccPackages, notLocalPackages) : null);
    }

    /** GCC nationals against those confirmed as no local national; the unconfirmed are on neither side. */
    private static LocalNationalPayDto localNationalPayOf(List<Long> gccPackages, List<Long> notLocalPackages) {
        boolean reliable = gccPackages.size() >= RELIABLE_FROM && notLocalPackages.size() >= RELIABLE_FROM;
        return new LocalNationalPayDto(gccPackages.size(), notLocalPackages.size(), RELIABLE_FROM,
                reliable ? Packages.medianOf(gccPackages) : null,
                reliable ? Packages.medianOf(notLocalPackages) : null);
    }

    static CompensationBandDto fixedBandOf(CompensationDto brief) {
        if (brief.salaryMin() == null && brief.salaryMax() == null) {
            return null;
        }
        long low = annual(brief.salaryMin() != null ? brief.salaryMin() : brief.salaryMax(), brief.baseSalaryMode());
        long high = annual(brief.salaryMax() != null ? brief.salaryMax() : brief.salaryMin(), brief.baseSalaryMode());
        return new CompensationBandDto(Math.min(low, high), Math.max(low, high));
    }

    static CompensationBandDto packageBandOf(CompensationDto brief, CompensationBandDto fixedBand) {
        long incentive = brief.incentiveAmount() == null ? 0 : brief.incentiveAmount();
        return new CompensationBandDto(
                fixedBand.low() + bonusOn(fixedBand.low(), brief) + incentive,
                fixedBand.high() + bonusOn(fixedBand.high(), brief) + incentive);
    }

    private static long annual(long figure, BaseSalaryMode mode) {
        return mode == BaseSalaryMode.MONTHLY ? figure * MONTHS_PER_YEAR : figure;
    }

    /**
     * The target bonus on one edge of the band, in the brief's unit. A share of <i>total fixed</i> is computed on base
     * alone, as the brief states no allowance sum; once it does, {@code PERCENT_OF_TOTAL_FIXED} needs its own arm.
     */
    private static long bonusOn(long annualBase, CompensationDto brief) {
        BigDecimal value = brief.bonusValue();
        BonusBasis basis = brief.bonusBasis();
        if (value == null || basis == null) {
            return 0;
        }
        BigDecimal base = BigDecimal.valueOf(annualBase);
        BigDecimal bonus = switch (basis) {
            case PERCENT_OF_BASE, PERCENT_OF_TOTAL_FIXED -> base.multiply(value).divide(HUNDRED, RoundingMode.HALF_UP);
            case MONTHS_OF_BASE -> base.multiply(value).divide(BigDecimal.valueOf(MONTHS_PER_YEAR), RoundingMode.HALF_UP);
            case FIXED_AMOUNT -> value;
        };
        return bonus.setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    private static DisclosureDto disclosure(ExecutiveRow row) {
        CandidateResponse executive = row.executive();
        CandidateCompensationDto compensation = executive.compensation();
        return new DisclosureDto(executive.id(), executive.fullName(), row.employerName(), executive.title(),
                Countries.nameOf(executive.locationCountry()), executive.status(), executive.statusLabel(),
                Packages.fixedOf(compensation), Packages.totalOf(compensation));
    }
}
