package app.lightmove.api.core.logging;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.MethodIntrospector;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.filter.AnnotationTypeFilter;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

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

    /** Every handler, whatever its visibility, inherited or declared on an interface: Spring's own lookup. */
    static Map<Method, RequestMapping> handlersOf(Class<?> controller) {
        return MethodIntrospector.selectMethods(controller, (MethodIntrospector.MetadataLookup<RequestMapping>)
                method -> AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class));
    }
}
