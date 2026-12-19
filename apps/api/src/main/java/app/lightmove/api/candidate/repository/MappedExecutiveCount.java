package app.lightmove.api.candidate.repository;

import java.util.UUID;

/** How many people a position maps at one of its companies, on every stage. */
public interface MappedExecutiveCount {

    UUID getTriageCompanyId();

    long getExecutives();
}
