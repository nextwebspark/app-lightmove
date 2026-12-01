package app.lightmove.api.migration;

import static org.assertj.core.api.Assertions.assertThat;

import app.lightmove.api.core.security.constant.UserKind;
import app.lightmove.api.core.security.model.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FormerColleagueUserTest {

    @Test
    @DisplayName("a former colleague has their name, no password and an address no mail reaches")
    void aPlaceholderCannotSignIn() {
        User user = User.formerColleague("  Jane Former ");

        assertThat(user.getFullName()).isEqualTo("Jane Former");
        assertThat(user.getKind()).isEqualTo(UserKind.FORMER_COLLEAGUE);
        assertThat(user.getPasswordHash()).isNull();
        assertThat(user.getEmail()).endsWith("@" + User.FORMER_COLLEAGUE_DOMAIN);
        assertThat(user.isPerson()).isFalse();
        assertThat(user.isServiceAccount()).isFalse();
    }

    @Test
    @DisplayName("two placeholders of the same name never share an address")
    void addressesAreUnique() {
        assertThat(User.formerColleague("Sam").getEmail()).isNotEqualTo(User.formerColleague("Sam").getEmail());
    }

    @Test
    @DisplayName("a blank name reads as a former member, and a long one is cut without splitting a character")
    void namesFitTheColumn() {
        assertThat(User.formerColleague(" ").getFullName()).isEqualTo(User.FORMER_MEMBER_NAME);
        String name = User.formerColleague("😀".repeat(200)).getFullName();
        assertThat(name.codePointCount(0, name.length())).isEqualTo(User.MAX_FULL_NAME);
        assertThat(Character.isHighSurrogate(name.charAt(name.length() - 1))).isFalse();
    }
}
