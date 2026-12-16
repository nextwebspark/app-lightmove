package app.lightmove.api.core.persistence.model;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.hibernate.annotations.ValueGenerationType;

/** {@code @CreationTimestamp}, except that a row a migration writes keeps the source's time (F2). */
@ValueGenerationType(generatedBy = ImportAwareCreationTimestampGeneration.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD})
public @interface ImportAwareCreationTimestamp {
}
