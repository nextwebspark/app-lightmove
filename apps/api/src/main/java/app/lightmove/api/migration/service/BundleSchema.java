package app.lightmove.api.migration.service;

import app.lightmove.api.migration.constant.BundleProblemCode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * The bundle's JSON Schema (docs/migration-bundle.md), read from the classpath and applied by {@link BundleValidator},
 * so the file is the one definition: the subset of JSON Schema it uses, plus {@code x-ref} (the entity a value points
 * at) and {@code x-ref-by} (the sibling field that names it). A keyword or format outside that subset fails the load,
 * so a schema change this class does not enforce cannot pass for one it does. Immutable once loaded, so one instance
 * serves concurrent validations.
 */
final class BundleSchema {

    static final String RESOURCE = "migration/bundle-v1.schema.json";

    /** What a check reports: problems by field, and the references and attachments a second pass resolves. */
    interface Findings {
        void problem(BundleProblemCode code, String field);

        void reference(String entity, String id, String field);

        void attachment(String sha256, long size, String field);
    }

    static final Set<String> ROOT_KEYWORDS = Set.of("$schema", "$id", "title", "description", "$defs");
    static final Set<String> KEYWORDS = Set.of("type", "enum", "required", "properties", "additionalProperties",
            "items", "minLength", "maxLength", "pattern", "format", "$ref", "description", "x-ref", "x-ref-by");
    static final Set<String> FORMATS = Set.of("date-time", "date");

    private final JsonNode root;
    private final Map<String, JsonNode> entities;
    private final Map<String, Pattern> patterns;

    private BundleSchema(JsonNode root) {
        this.root = root;
        Map<String, JsonNode> byName = new LinkedHashMap<>();
        root.path("$defs").path("entities").properties().forEach(entry -> byName.put(entry.getKey(), entry.getValue()));
        this.entities = Collections.unmodifiableMap(byName);
        Map<String, Pattern> compiled = new HashMap<>();
        for (Map.Entry<String, JsonNode> keyword : root.properties()) {
            if (!ROOT_KEYWORDS.contains(keyword.getKey())) {
                throw new IllegalStateException("The bundle schema uses " + keyword.getKey() + ", which it cannot apply");
            }
        }
        for (Map.Entry<String, JsonNode> definition : root.path("$defs").properties()) {
            JsonNode schemas = definition.getValue();
            if (definition.getKey().equals("entities")) {
                schemas.properties().forEach(entity -> requireSupported(entity.getValue(), compiled));
            } else {
                requireSupported(schemas, compiled);
            }
        }
        this.patterns = Map.copyOf(compiled);
    }

    static BundleSchema parse(JsonMapper json, String schema) {
        return new BundleSchema(json.readTree(schema));
    }

    private static void requireSupported(JsonNode schema, Map<String, Pattern> compiled) {
        for (Map.Entry<String, JsonNode> keyword : schema.properties()) {
            String name = keyword.getKey();
            JsonNode value = keyword.getValue();
            if (!KEYWORDS.contains(name)) {
                throw new IllegalStateException("The bundle schema uses " + name + ", which it cannot apply");
            }
            switch (name) {
                case "format" -> {
                    if (!FORMATS.contains(value.asString(""))) {
                        throw new IllegalStateException("The bundle schema uses format " + value.asString("")
                                + ", which it cannot apply");
                    }
                }
                case "pattern" -> compiled.computeIfAbsent(value.asString(), Pattern::compile);
                case "properties" -> value.properties().forEach(child -> requireSupported(child.getValue(), compiled));
                case "items" -> requireSupported(value, compiled);
                case "additionalProperties" -> {
                    if (value.isObject()) {
                        requireSupported(value, compiled);
                    }
                }
                default -> {
                }
            }
        }
    }

    static BundleSchema load(JsonMapper json) {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream()) {
            return new BundleSchema(json.readTree(in));
        } catch (IOException unreadable) {
            throw new UncheckedIOException("The bundle schema " + RESOURCE + " could not be read", unreadable);
        }
    }

    Set<String> entityNames() {
        return entities.keySet();
    }

    JsonNode manifest() {
        return root.path("$defs").path("manifest");
    }

    JsonNode entity(String name) {
        return entities.get(name);
    }

    void check(JsonNode value, JsonNode schema, String field, Findings findings) {
        JsonNode resolved = resolve(schema);
        if (!hasAnyType(value, resolved.path("type"))) {
            findings.problem(BundleProblemCode.WRONG_TYPE, field);
            return;
        }
        if (resolved.has("enum") && !contains(resolved.get("enum"), value)) {
            findings.problem(BundleProblemCode.NOT_ALLOWED_VALUE, field);
            return;
        }
        if (value.isString()) {
            checkString(value.asString(), resolved, field, findings);
        } else if (value.isObject()) {
            checkObject(value, resolved, field, findings);
        } else if (value.isArray() && resolved.has("items")) {
            for (int i = 0; i < value.size(); i++) {
                check(value.get(i), resolved.get("items"), field + "[" + i + "]", findings);
            }
        }
        if (isFile(schema) && value.isObject() && value.path("sha256").isString()
                && value.path("size").isIntegralNumber()) {
            findings.attachment(value.get("sha256").asString(), value.get("size").asLong(), field);
        }
    }

    private void checkObject(JsonNode value, JsonNode schema, String field, Findings findings) {
        String prefix = field.isEmpty() ? "" : field + ".";
        for (JsonNode required : schema.path("required")) {
            JsonNode present = value.get(required.asString());
            if (present == null || present.isNull()) {
                findings.problem(BundleProblemCode.MISSING_FIELD, prefix + required.asString());
            }
        }
        JsonNode properties = schema.path("properties");
        JsonNode additional = schema.path("additionalProperties");
        for (Map.Entry<String, JsonNode> entry : value.properties()) {
            String name = entry.getKey();
            JsonNode child = entry.getValue();
            JsonNode childSchema = properties.get(name);
            if (childSchema == null) {
                if (additional.isObject()) {
                    check(child, additional, prefix + name, findings);
                } else if (additional.isBoolean() && !additional.asBoolean()) {
                    findings.problem(BundleProblemCode.UNKNOWN_FIELD, prefix + name);
                }
                continue;
            }
            if (child.isNull()) {
                continue;
            }
            check(child, childSchema, prefix + name, findings);
            reference(value, child, childSchema, prefix + name, findings);
        }
    }

    private static void reference(JsonNode owner, JsonNode child, JsonNode schema, String field, Findings findings) {
        List<JsonNode> ids = new ArrayList<>();
        JsonNode target = schema;
        if (child.isArray() && schema.has("items")) {
            child.forEach(ids::add);
            target = schema.get("items");
        } else {
            ids.add(child);
        }
        String entity = target.has("x-ref") ? target.get("x-ref").asString()
                : target.has("x-ref-by") ? owner.path(target.get("x-ref-by").asString()).asString(null) : null;
        if (entity == null) {
            return;
        }
        for (JsonNode id : ids) {
            if (id.isString()) {
                findings.reference(entity, id.asString(), field);
            }
        }
    }

    private void checkString(String text, JsonNode schema, String field, Findings findings) {
        int length = text.codePointCount(0, text.length());
        if (schema.has("minLength") && length < schema.get("minLength").asInt()) {
            findings.problem(BundleProblemCode.TOO_SHORT, field);
        }
        if (schema.has("maxLength") && length > schema.get("maxLength").asInt()) {
            findings.problem(BundleProblemCode.TOO_LONG, field);
        }
        if (schema.has("pattern")) {
            Pattern pattern = patterns.get(schema.get("pattern").asString());
            if (!pattern.matcher(text).find()) {
                findings.problem(BundleProblemCode.BAD_FORMAT, field);
            }
        }
        String format = schema.path("format").asString("");
        if (!format.isEmpty() && !isFormatted(text, format)) {
            findings.problem(BundleProblemCode.BAD_FORMAT, field);
        }
    }

    /** A time carries its offset: a source's local time is converted by the extractor, which knows its zone. */
    private static boolean isFormatted(String text, String format) {
        try {
            switch (format) {
                case "date-time" -> OffsetDateTime.parse(text);
                case "date" -> LocalDate.parse(text);
                default -> {
                    return true;
                }
            }
            return true;
        } catch (DateTimeParseException malformed) {
            return false;
        }
    }

    private JsonNode resolve(JsonNode schema) {
        String pointer = schema.path("$ref").asString("");
        return pointer.startsWith("#") ? root.at(pointer.substring(1)) : schema;
    }

    private static boolean isFile(JsonNode schema) {
        return "#/$defs/file".equals(schema.path("$ref").asString(""));
    }

    private static boolean hasAnyType(JsonNode value, JsonNode type) {
        if (type.isMissingNode()) {
            return true;
        }
        if (type.isArray()) {
            for (JsonNode one : type) {
                if (hasType(value, one.asString())) {
                    return true;
                }
            }
            return false;
        }
        return hasType(value, type.asString());
    }

    private static boolean hasType(JsonNode value, String type) {
        return switch (type) {
            case "string" -> value.isString();
            case "integer" -> value.isIntegralNumber();
            case "number" -> value.isNumber();
            case "boolean" -> value.isBoolean();
            case "object" -> value.isObject();
            case "array" -> value.isArray();
            case "null" -> value.isNull();
            default -> false;
        };
    }

    private static boolean contains(JsonNode allowed, JsonNode value) {
        for (JsonNode one : allowed) {
            if (one.equals(value)) {
                return true;
            }
        }
        return false;
    }
}
