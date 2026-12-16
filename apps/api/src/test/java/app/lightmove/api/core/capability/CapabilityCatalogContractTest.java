package app.lightmove.api.core.capability;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.ObjectMapper;

/**
 * Every capability the API and MCP offer, with the scope, project action and risk it is gated on, held still at
 * {@code docs/public-api/capabilities.json}: a change in who may do what outside the SPA is reviewed in the PR that
 * makes it. After a deliberate change, rerun with {@code UPDATE_CAPABILITIES_SNAPSHOT=true} and commit the file;
 * under {@code CI} that variable fails the test instead.
 */
@IntegrationTest
class CapabilityCatalogContractTest {

    @Autowired CapabilityCatalog catalog;
    @Autowired ObjectMapper json;

    @Test
    @DisplayName("the capability catalog matches the committed snapshot")
    void matchesTheSnapshot() throws Exception {
        Path snapshot = repositoryRoot().resolve(Path.of("docs", "public-api", "capabilities.json"));
        String generated = json.writerWithDefaultPrettyPrinter().writeValueAsString(catalog.descriptors()) + "\n";

        if ("true".equals(System.getenv("UPDATE_CAPABILITIES_SNAPSHOT"))) {
            assertThat(System.getenv("CI")).as("UPDATE_CAPABILITIES_SNAPSHOT is refused under CI").isNull();
            Files.writeString(snapshot, generated, StandardCharsets.UTF_8);
        }

        assertThat(snapshot).as("docs/public-api/capabilities.json — rerun with UPDATE_CAPABILITIES_SNAPSHOT=true")
                .exists();
        assertThat(json.readTree(Files.readString(snapshot, StandardCharsets.UTF_8)))
                .as("who may do what outside the SPA changed; review it, then rerun with "
                        + "UPDATE_CAPABILITIES_SNAPSHOT=true")
                .isEqualTo(json.readTree(generated));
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
