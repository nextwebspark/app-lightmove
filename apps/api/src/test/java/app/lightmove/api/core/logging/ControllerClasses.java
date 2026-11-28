package app.lightmove.api.core.logging;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;

/** Every controller class, switched on or off: a plain scan drops a {@code @ConditionalOnProperty} one unseen. */
final class ControllerClasses {

    private ControllerClasses() {}

    static List<Class<?>> all() throws ClassNotFoundException {
        AnnotationTypeFilter controllers = new AnnotationTypeFilter(Controller.class);
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(MetadataReader reader) throws IOException {
                return controllers.match(reader, getMetadataReaderFactory());
            }
        };
        List<Class<?>> classes = new ArrayList<>();
        for (var definition : scanner.findCandidateComponents("app.lightmove.api")) {
            classes.add(Class.forName(definition.getBeanClassName()));
        }
        return classes;
    }
}
