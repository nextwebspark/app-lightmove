package app.lightmove.api.universe.service;

import app.lightmove.api.triagecompany.model.CapturedCompanyDetails;
import java.util.Collection;
import org.jspecify.annotations.Nullable;

/**
 * Hears a universe operation as it runs. Operations of one round run side by side, so implementations are
 * thread-safe.
 */
public interface UniverseToolListener {

    UniverseToolListener NONE = new UniverseToolListener() {
        @Override
        public int startStep(String label) {
            return 0;
        }

        @Override
        public void finishStep(int index, @Nullable String detail) {
        }

        @Override
        public void found(Collection<String> apolloAccountIds) {
        }

        @Override
        public void researched(String linkedinSlug, CapturedCompanyDetails details) {
        }

        @Override
        public void operates(String companyKey, String brand) {
        }

        @Override
        public void countVendorSearches(int searches) {
        }
    };

    int startStep(String label);

    void finishStep(int index, @Nullable String detail);

    void found(Collection<String> apolloAccountIds);

    void researched(String linkedinSlug, CapturedCompanyDetails details);

    void operates(String companyKey, String brand);

    void countVendorSearches(int searches);
}
