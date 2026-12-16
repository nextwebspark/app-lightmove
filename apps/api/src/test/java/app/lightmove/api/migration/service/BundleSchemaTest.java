package app.lightmove.api.migration.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class BundleSchemaTest {

    private final JsonMapper json = JsonMapper.builder().build();

    @Test
    @DisplayName("the shipped schema uses only what the validator enforces")
    void theShippedSchemaLoads() {
        assertThatCode(() -> BundleSchema.load(json)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("a keyword the validator cannot apply fails the load instead of passing unenforced")
    void anUnsupportedKeywordFailsTheLoad() {
        assertThatThrownBy(() -> BundleSchema.parse(json, schemaWith("{\"type\":\"number\",\"minimum\":0}")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("minimum");
        assertThatThrownBy(() -> BundleSchema.parse(json, schemaWith("{\"type\":\"string\",\"format\":\"email\"}")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("email");
        assertThatThrownBy(() -> BundleSchema.parse(json, "{\"$defs\":{},\"oneOf\":[]}"))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("oneOf");
    }

    private static String schemaWith(String field) {
        return """
                {"$defs":{"entities":{"thing":{"type":"object","required":["id"],"additionalProperties":false,
                  "properties":{"id":{"type":"string"},"value":%s}}}}}""".formatted(field);
    }
}
