package app.lightmove.api.core.persistence.model;

import app.lightmove.api.core.migration.service.ImportContext;
import java.util.EnumSet;
import org.hibernate.engine.spi.SharedSessionContractImplementor;
import org.hibernate.generator.BeforeExecutionGenerator;
import org.hibernate.generator.EventType;
import org.hibernate.generator.EventTypeSets;

/** Stamps an inserted row with {@link ImportContext#writeTime()}; outside an import that is now. */
public class ImportAwareCreationTimestampGeneration implements BeforeExecutionGenerator {

    @Override
    public Object generate(SharedSessionContractImplementor session, Object owner, Object currentValue,
                           EventType eventType) {
        return ImportContext.writeTime();
    }

    @Override
    public EnumSet<EventType> getEventTypes() {
        return EventTypeSets.INSERT_ONLY;
    }
}
