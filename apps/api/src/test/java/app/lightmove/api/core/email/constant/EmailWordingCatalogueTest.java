package app.lightmove.api.core.email.constant;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.wording.WordingCatalogueFiles;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** {@code wording/email.catalogue.json} is written from {@link EmailWording}, so the console lists what emails say. */
class EmailWordingCatalogueTest {

    @Test
    @DisplayName("the email catalogue matches EmailWording (UPDATE_WORDING_CATALOGUE=1 rewrites it)")
    void catalogueMatchesTheEmailWording() {
        WordingCatalogueFiles.assertWrittenFrom(Path.of("src/main/resources/wording/email.catalogue.json"),
                Arrays.stream(EmailWording.values()).map(text -> new WordingCatalogueFiles.Entry(text.key(),
                        EmailWording.PAGE, text.area(), "email", text.maxLength(), text.shippedText())).toList());
    }

    @Test
    @DisplayName("every key is an email's, and no two texts share one")
    void keysAreEmailsAndUnique() {
        assertThat(Arrays.stream(EmailWording.values()).map(EmailWording::key))
                .allMatch(key -> key.startsWith("emails."))
                .doesNotHaveDuplicates();
    }
}
