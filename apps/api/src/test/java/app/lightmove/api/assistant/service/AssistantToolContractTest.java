package app.lightmove.api.assistant.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import app.lightmove.api.assistant.tool.CandidateTools;
import app.lightmove.api.assistant.tool.ChangeProposalTools;
import app.lightmove.api.assistant.tool.CompanyDetailTools;
import app.lightmove.api.assistant.tool.CompanyDiscoveryTools;
import app.lightmove.api.assistant.tool.CompanySearchTools;
import app.lightmove.api.assistant.tool.HandoffTools;
import app.lightmove.api.assistant.tool.MandateTools;
import app.lightmove.api.assistant.tool.NamedCompanyTools;
import app.lightmove.api.assistant.tool.ProposalTools;
import app.lightmove.api.assistant.tool.SectorTools;
import app.lightmove.api.assistant.tool.TurnRecorder;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.execution.DefaultToolCallResultConverter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * What the assistant's model is told about each of its own tools, held still at {@code docs/assistant/tools.json}:
 * name, description and input schema, writes on. A change to what the model reads is reviewed in the PR that makes it,
 * and a refactor proves it changed nothing. After a deliberate change, rerun with
 * {@code UPDATE_ASSISTANT_TOOLS_SNAPSHOT=true} and commit the file; under {@code CI} that variable fails the test.
 * The playbook and question tools are left out: their text is the playbooks' own and the library's.
 *
 * <p>What each tool answers is held the same way at {@code docs/assistant/tool-results.json}: a sample of every
 * tool's return type, built from its record components, as Spring AI's own converter writes it for the model.
 */
class AssistantToolContractTest {

    private static final Path SNAPSHOT = repositoryRoot().resolve(Path.of("docs", "assistant", "tools.json"));
    private static final Path RESULTS_SNAPSHOT = repositoryRoot().resolve(
            Path.of("docs", "assistant", "tool-results.json"));
    private static final List<Class<?>> TOOL_CLASSES = List.of(MandateTools.class, CompanySearchTools.class,
            NamedCompanyTools.class, CompanyDiscoveryTools.class, SectorTools.class, ProposalTools.class,
            CandidateTools.class, CompanyDetailTools.class, ChangeProposalTools.class, HandoffTools.class);
    private static final Set<String> NOT_OURS = Set.of(AssistantSkills.TOOL_NAME, "AskUserQuestionTool");

    private final ObjectMapper json = new ObjectMapper();

    @Test
    @DisplayName("every tool the assistant offers matches the committed snapshot")
    void matchesTheSnapshot() throws Exception {
        AssistantToolset toolset = new AssistantToolset(AssistantSkills.fromClasspath(), json,
                mock(MandateTools.class), mock(CompanySearchTools.class), mock(NamedCompanyTools.class),
                mock(CompanyDiscoveryTools.class), mock(SectorTools.class), mock(ProposalTools.class),
                mock(CandidateTools.class), mock(CompanyDetailTools.class),
                Optional.of(mock(ChangeProposalTools.class)), Optional.of(mock(HandoffTools.class)));
        List<JsonNode> tools = toolset.forAsk(new TurnRecorder(step -> { })).stream()
                .map(tool -> tool.getToolDefinition())
                .filter(definition -> !NOT_OURS.contains(definition.name()))
                .sorted(Comparator.comparing(definition -> definition.name()))
                .map(definition -> {
                    ObjectNode tool = json.createObjectNode();
                    tool.put("name", definition.name());
                    tool.put("description", definition.description());
                    tool.set("inputSchema", json.readTree(definition.inputSchema()));
                    return (JsonNode) tool;
                })
                .toList();
        String generated = json.writerWithDefaultPrettyPrinter().writeValueAsString(tools) + "\n";

        if ("true".equals(System.getenv("UPDATE_ASSISTANT_TOOLS_SNAPSHOT"))) {
            assertThat(System.getenv("CI")).as("UPDATE_ASSISTANT_TOOLS_SNAPSHOT is refused under CI").isNull();
            Files.createDirectories(SNAPSHOT.getParent());
            Files.writeString(SNAPSHOT, generated, StandardCharsets.UTF_8);
        }

        assertThat(SNAPSHOT).as("docs/assistant/tools.json — rerun with UPDATE_ASSISTANT_TOOLS_SNAPSHOT=true").exists();
        assertThat(json.readTree(Files.readString(SNAPSHOT, StandardCharsets.UTF_8)))
                .as("what the assistant's model is told changed; review it, then rerun with "
                        + "UPDATE_ASSISTANT_TOOLS_SNAPSHOT=true")
                .isEqualTo(json.readTree(generated));
    }

    @Test
    @DisplayName("what every tool answers the model is written as the committed snapshot")
    void answersAsTheSnapshot() throws Exception {
        DefaultToolCallResultConverter converter = new DefaultToolCallResultConverter();
        Map<String, JsonNode> results = new TreeMap<>();
        for (Class<?> toolClass : TOOL_CLASSES) {
            for (Method method : toolClass.getDeclaredMethods()) {
                Tool tool = method.getAnnotation(Tool.class);
                if (tool == null) {
                    continue;
                }
                String name = tool.name().isEmpty() ? method.getName() : tool.name();
                Type returned = method.getGenericReturnType();
                results.put(name, json.readTree(converter.convert(sampleOf(returned, 0), returned)));
            }
        }
        assertThat(results).hasSize(18);
        String generated = json.writerWithDefaultPrettyPrinter().writeValueAsString(results) + "\n";

        if ("true".equals(System.getenv("UPDATE_ASSISTANT_TOOLS_SNAPSHOT"))) {
            assertThat(System.getenv("CI")).as("UPDATE_ASSISTANT_TOOLS_SNAPSHOT is refused under CI").isNull();
            Files.writeString(RESULTS_SNAPSHOT, generated, StandardCharsets.UTF_8);
        }

        assertThat(RESULTS_SNAPSHOT)
                .as("docs/assistant/tool-results.json — rerun with UPDATE_ASSISTANT_TOOLS_SNAPSHOT=true").exists();
        assertThat(json.readTree(Files.readString(RESULTS_SNAPSHOT, StandardCharsets.UTF_8)))
                .as("what a tool answers the model changed; review it, then rerun with "
                        + "UPDATE_ASSISTANT_TOOLS_SNAPSHOT=true")
                .isEqualTo(json.readTree(generated));
    }

    /** One value of every component, so each field the model could be sent is written once. */
    private static Object sampleOf(Type type, int depth) throws Exception {
        if (depth > 8) {
            throw new IllegalStateException("A tool result nests deeper than eight records: " + type);
        }
        if (type instanceof ParameterizedType parameterized) {
            Class<?> raw = (Class<?>) parameterized.getRawType();
            Type[] arguments = parameterized.getActualTypeArguments();
            if (List.class.isAssignableFrom(raw) || Collection.class.equals(raw)) {
                return List.of(sampleOf(arguments[0], depth + 1));
            }
            if (Set.class.isAssignableFrom(raw)) {
                return Set.of(sampleOf(arguments[0], depth + 1));
            }
            if (Map.class.isAssignableFrom(raw)) {
                return Map.of(sampleOf(arguments[0], depth + 1), sampleOf(arguments[1], depth + 1));
            }
            if (Optional.class.equals(raw)) {
                return Optional.of(sampleOf(arguments[0], depth + 1));
            }
            throw new IllegalStateException("No sample for " + type);
        }
        Class<?> raw = (Class<?>) type;
        if (raw == String.class) {
            return "text";
        }
        if (raw == int.class || raw == Integer.class) {
            return 3;
        }
        if (raw == long.class || raw == Long.class) {
            return 4L;
        }
        if (raw == double.class || raw == Double.class) {
            return 2.5;
        }
        if (raw == boolean.class || raw == Boolean.class) {
            return true;
        }
        if (raw == BigDecimal.class) {
            return new BigDecimal("12.50");
        }
        if (raw == UUID.class) {
            return UUID.fromString("00000000-0000-0000-0000-000000000001");
        }
        if (raw == Instant.class) {
            return Instant.parse("2026-12-15T09:00:00Z");
        }
        if (raw == LocalDate.class) {
            return LocalDate.parse("2026-12-15");
        }
        if (raw.isEnum()) {
            return raw.getEnumConstants()[0];
        }
        if (raw.isRecord()) {
            RecordComponent[] components = raw.getRecordComponents();
            Object[] values = new Object[components.length];
            for (int index = 0; index < components.length; index++) {
                values[index] = sampleOf(components[index].getGenericType(), depth + 1);
            }
            Class<?>[] types = Arrays.stream(components).map(RecordComponent::getType).toArray(Class<?>[]::new);
            var constructor = raw.getDeclaredConstructor(types);
            constructor.setAccessible(true);
            return constructor.newInstance(values);
        }
        throw new IllegalStateException("No sample for " + type);
    }

    private static Path repositoryRoot() {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            if (Files.isDirectory(dir.resolve(Path.of("apps", "api")))) {
                return dir;
            }
        }
        throw new IllegalStateException("No apps/api above " + Path.of("").toAbsolutePath());
    }
}
