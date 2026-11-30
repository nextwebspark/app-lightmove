package app.lightmove.api.migration.model;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/** What the firm's workspace offers a mapping: its live statuses, its active staff and its live tags. */
public record FirmCatalogue(List<FirmStatus> statuses, List<FirmMember> members, List<String> tags) {

    public Optional<FirmStatus> status(String key) {
        return statuses.stream().filter(status -> status.key().equals(key)).findFirst();
    }

    public Optional<FirmStatus> statusLabelled(String label) {
        return statuses.stream().filter(status -> status.label().equalsIgnoreCase(label.strip())).findFirst();
    }

    public Optional<FirmMember> member(UUID userId) {
        return members.stream().filter(member -> member.userId().equals(userId)).findFirst();
    }

    public Optional<FirmMember> memberWithEmail(String email) {
        String wanted = email.strip().toLowerCase(Locale.ROOT);
        return members.stream().filter(member -> member.email().toLowerCase(Locale.ROOT).equals(wanted)).findFirst();
    }

    public Optional<String> tagLabelled(String label) {
        return tags.stream().filter(tag -> tag.equalsIgnoreCase(label.strip())).findFirst();
    }
}
