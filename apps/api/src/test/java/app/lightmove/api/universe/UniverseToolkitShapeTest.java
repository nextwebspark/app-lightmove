package app.lightmove.api.universe;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import app.lightmove.api.strategy.service.IndustryAdjacency;
import app.lightmove.api.universe.model.AdjacentIndustries;
import app.lightmove.api.universe.model.UniverseToolContext;
import app.lightmove.api.universe.service.CompanyDetailToolkit;
import app.lightmove.api.universe.service.CompanyDiscoveryToolkit;
import app.lightmove.api.universe.service.CompanyProposalToolkit;
import app.lightmove.api.universe.service.CompanySearchToolkit;
import app.lightmove.api.universe.service.MappedExecutiveToolkit;
import app.lightmove.api.universe.service.NamedCompanyToolkit;
import app.lightmove.api.universe.service.SectorToolkit;
import app.lightmove.api.universe.service.UniverseToolListener;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.stereotype.Service;

/**
 * The universe's boundary: it names neither door nor the request's own scope, and each toolkit is a stateless
 * service whose operations take the context their door built first.
 */
class UniverseToolkitShapeTest {

    private static final List<Class<?>> TOOLKITS = List.of(CompanySearchToolkit.class, SectorToolkit.class,
            NamedCompanyToolkit.class, CompanyDiscoveryToolkit.class, CompanyDetailToolkit.class,
            MappedExecutiveToolkit.class, CompanyProposalToolkit.class);

    private static final List<String> FORBIDDEN_REFERENCES = List.of(
            "app.lightmove.api.assistant", "app.lightmove.api.mcp", "app.lightmove.api.publicapi",
            "org.springframework.ai", "org.springaicommunity", "io.modelcontextprotocol",
            "TenantContext", "WorkspaceScope", "AuthPrincipal", "SecurityContextHolder");

    private static final List<Class<?>> PER_CALL_STATE =
            List.of(UniverseToolContext.class, UniverseToolListener.class, Collection.class, Map.class);

    private static final String ASSISTANT_CONTEXT = "app/lightmove/api/assistant/tool/AssistantToolContext.java";
    private static final String UNIVERSE_CONTEXT = "app/lightmove/api/universe/model/UniverseToolContext.java";

    @Test
    @DisplayName("no universe source names a door, a model library or the request's own scope")
    void importsNeitherDoorNorTheRequestScope() throws IOException {
        Path universe = mainSources().resolve(Path.of("app", "lightmove", "api", "universe"));
        List<String> toolkitFiles = new ArrayList<>();
        Map<String, List<String>> offenders = new TreeMap<>();
        try (Stream<Path> sources = Files.walk(universe)) {
            for (Path source : sources.filter(path -> path.toString().endsWith(".java")).toList()) {
                String fileName = source.getFileName().toString();
                if (fileName.endsWith("Toolkit.java")) {
                    toolkitFiles.add(fileName);
                }
                String text = Files.readString(source);
                List<String> named = FORBIDDEN_REFERENCES.stream().filter(text::contains).toList();
                if (!named.isEmpty()) {
                    offenders.put(universe.relativize(source).toString().replace('\\', '/'), named);
                }
            }
        }

        assertThat(toolkitFiles).as("the walk found the toolkits")
                .containsExactlyInAnyOrderElementsOf(TOOLKITS.stream()
                        .map(toolkit -> toolkit.getSimpleName() + ".java")
                        .toList());
        assertThat(offenders)
                .as("universe sources naming a door or the request's scope: take what is needed from the "
                        + "UniverseToolContext a door built, and keep the door's own types in the door")
                .isEmpty();
    }

    @Test
    @DisplayName("every toolkit is a service whose operations take the context first and never a bare id")
    void everyOperationTakesTheContextFirst() throws ClassNotFoundException {
        List<Class<?>> toolkits = toolkits();
        List<String> operations = new ArrayList<>();
        List<String> notServices = new ArrayList<>();
        List<String> contextNotFirst = new ArrayList<>();
        List<String> takesAnId = new ArrayList<>();
        for (Class<?> toolkit : toolkits) {
            if (!toolkit.isAnnotationPresent(Service.class)) {
                notServices.add(toolkit.getSimpleName());
            }
            for (Method operation : operationsOf(toolkit)) {
                String name = toolkit.getSimpleName() + "." + operation.getName();
                operations.add(name);
                Class<?>[] parameters = operation.getParameterTypes();
                if (parameters.length == 0 || parameters[0] != UniverseToolContext.class) {
                    contextNotFirst.add(name);
                }
                if (Arrays.stream(operation.getGenericParameterTypes()).map(Type::getTypeName)
                        .anyMatch(type -> type.contains(UUID.class.getName()))) {
                    takesAnId.add(name);
                }
            }
        }

        assertThat(toolkits).as("the toolkits in app.lightmove.api.universe")
                .containsExactlyInAnyOrderElementsOf(TOOLKITS);
        assertThat(operations).as("the scan found the operations").contains("SectorToolkit.adjacentIndustries");
        assertThat(notServices).as("toolkits that are not a @Service").isEmpty();
        assertThat(contextNotFirst).as("operations not taking UniverseToolContext first").isEmpty();
        assertThat(takesAnId)
                .as("operations taking a UUID: the workspace, position and acting user come from the context")
                .isEmpty();
    }

    @Test
    @DisplayName("a toolkit holds its collaborators and settings only, never a call's context, listener or rows")
    void holdsNoStatePerCall() throws ClassNotFoundException {
        List<Class<?>> toolkits = toolkits();
        List<String> stateful = new ArrayList<>();
        for (Class<?> toolkit : toolkits) {
            for (Field field : toolkit.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers()) || field.isSynthetic()) {
                    continue;
                }
                boolean perCall = PER_CALL_STATE.stream().anyMatch(type -> type.isAssignableFrom(field.getType()));
                if (perCall || !Modifier.isFinal(field.getModifiers())) {
                    stateful.add(toolkit.getSimpleName() + "." + field.getName());
                }
            }
        }

        assertThat(toolkits).as("the scan found the toolkits").isNotEmpty();
        assertThat(stateful)
                .as("toolkit fields that are not final, or hold a call's context, listener or rows: operations of "
                        + "one round run side by side on the same bean")
                .isEmpty();
    }

    @Test
    @DisplayName("the listener has no default methods, so every implementation hears every event")
    void listenerHasNoDefaults() {
        List<Method> events = Arrays.stream(UniverseToolListener.class.getDeclaredMethods())
                .filter(method -> !method.isSynthetic() && !Modifier.isStatic(method.getModifiers()))
                .toList();

        assertThat(events).filteredOn(Method::isDefault).as("listener methods with a default").isEmpty();
        assertThat(events).as("the events a toolkit reports").extracting(Method::getName)
                .containsExactlyInAnyOrder("startStep", "finishStep", "found", "researched", "operates",
                        "countVendorSearches");
    }

    @Test
    @DisplayName("only the assistant's own context builds the context of an assistant ask")
    void onlyTheAssistantMakesAnAssistantContext() throws IOException {
        Path main = mainSources();
        List<String> builders;
        try (Stream<Path> sources = Files.walk(main)) {
            builders = sources.filter(path -> path.toString().endsWith(".java"))
                    .filter(source -> read(source).contains("forAssistantAsk"))
                    .map(source -> main.relativize(source).toString().replace('\\', '/'))
                    .filter(source -> !source.equals(UNIVERSE_CONTEXT))
                    .toList();
        }

        assertThat(builders).as("main sources building an assistant ask's UniverseToolContext")
                .containsExactly(ASSISTANT_CONTEXT);
    }

    @Test
    @DisplayName("a toolkit runs with nobody listening")
    void runsWithNoListener() {
        IndustryAdjacency adjacency = mock(IndustryAdjacency.class);
        when(adjacency.neighboursOf("Retail")).thenReturn(List.of("consumer goods", "hospitality"));

        AdjacentIndustries answer = new SectorToolkit(adjacency).adjacentIndustries(
                UniverseToolContext.forAssistantAsk(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()),
                "Retail", UniverseToolListener.NONE);

        assertThat(answer.adjacent()).containsExactly("consumer goods", "hospitality");
    }

    /** Every type named like a toolkit, interface or switched-off class included: a plain scan drops those unseen. */
    private static List<Class<?>> toolkits() throws ClassNotFoundException {
        ClassPathScanningCandidateComponentProvider scanner = new ClassPathScanningCandidateComponentProvider(false) {
            @Override
            protected boolean isCandidateComponent(MetadataReader reader) {
                return reader.getClassMetadata().getClassName().endsWith("Toolkit");
            }

            @Override
            protected boolean isCandidateComponent(AnnotatedBeanDefinition definition) {
                return true;
            }
        };
        List<Class<?>> toolkits = new ArrayList<>();
        for (BeanDefinition definition : scanner.findCandidateComponents("app.lightmove.api.universe")) {
            toolkits.add(Class.forName(definition.getBeanClassName()));
        }
        return toolkits;
    }

    private static List<Method> operationsOf(Class<?> toolkit) {
        return Arrays.stream(toolkit.getDeclaredMethods())
                .filter(method -> Modifier.isPublic(method.getModifiers()))
                .filter(method -> !Modifier.isStatic(method.getModifiers()) && !method.isSynthetic())
                .toList();
    }

    private static String read(Path source) {
        try {
            return Files.readString(source);
        } catch (IOException unreadable) {
            throw new IllegalStateException("Could not read " + source, unreadable);
        }
    }

    private static Path mainSources() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path sources = dir.resolve(Path.of("apps", "api", "src", "main", "java"));
            if (Files.isDirectory(sources)) {
                return sources;
            }
        }
        throw new IllegalStateException("No apps/api/src/main/java above " + Path.of("").toAbsolutePath());
    }
}
