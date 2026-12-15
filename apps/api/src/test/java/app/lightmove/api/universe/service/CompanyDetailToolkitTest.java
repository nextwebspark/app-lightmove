package app.lightmove.api.universe.service;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.triagecompany.constant.TriageCompanyStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** How a read of the mandate's companies understands the stage it is asked for. */
class CompanyDetailToolkitTest {

    @Test
    @DisplayName("a stage is understood however the model spells it, and the universe is the default")
    void readsTheStageLeniently() {
        assertThat(CompanyDetailToolkit.stageOf("in universe")).isEqualTo(TriageCompanyStatus.IN_UNIVERSE);
        assertThat(CompanyDetailToolkit.stageOf("SHORTLISTED")).isEqualTo(TriageCompanyStatus.SHORTLISTED);
        assertThat(CompanyDetailToolkit.stageOf("declined")).isEqualTo(TriageCompanyStatus.DECLINED);
        assertThat(CompanyDetailToolkit.stageOf(null)).isEqualTo(TriageCompanyStatus.IN_UNIVERSE);
        assertThat(CompanyDetailToolkit.stageOf("the best ones")).isEqualTo(TriageCompanyStatus.IN_UNIVERSE);
    }
}
