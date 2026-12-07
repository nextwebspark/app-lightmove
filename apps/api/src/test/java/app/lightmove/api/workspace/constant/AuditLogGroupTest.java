package app.lightmove.api.workspace.constant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AuditLogGroupTest {

    @Test
    @DisplayName("no event type sits in two categories, or its line would name one and be found under both")
    void eachTypeHasOneCategory() {
        List<String> codes = Arrays.stream(AuditLogGroup.values()).flatMap(group -> group.codes().stream()).toList();

        assertThat(codes).doesNotHaveDuplicates();
    }
}
