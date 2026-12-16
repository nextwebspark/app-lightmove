package app.lightmove.api.position.service;

import app.lightmove.api.core.config.LightMoveProperties;
import app.lightmove.api.core.config.PositionExtractionSettings;
import app.lightmove.api.core.error.constant.ErrorCode;
import app.lightmove.api.core.error.model.ApiException;
import java.util.List;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;

/**
 * Turns an attached position description's stored bytes into plain text, through the first
 * {@link PositionDocumentFormatReader} (in {@code @Order}) that supports them.
 *
 * <p>The format is decided by the bytes' own signature, never the declared content type.
 */
@Service
@NamedInterface(name = "api", propagate = false)
public class PositionDocumentTextReader {

    private final List<PositionDocumentFormatReader> formatReaders;
    private final PositionExtractionSettings settings;

    public PositionDocumentTextReader(List<PositionDocumentFormatReader> formatReaders,
                                      LightMoveProperties properties) {
        this.formatReaders = formatReaders;
        this.settings = properties.position().extraction();
    }

    public String read(byte[] content) {
        String trimmed = textOf(content);
        if (trimmed.length() > settings.maxCharacters()) {
            // Refused whole: taking the first N characters would silently decide what mattered.
            throw ApiException.userFacing(ErrorCode.POSITION_DOCUMENT_UNREADABLE,
                    "That document has more than " + settings.maxCharacters() + " characters. "
                            + "Shorten it to the role description and attach it again.");
        }
        return trimmed;
    }

    /** The whole text, for a reader that must take contacts out before it holds the text to its share of a prompt. */
    public String readWhole(byte[] content) {
        return textOf(content);
    }

    /** The text's first {@code maxCharacters}, for a reader that holds each file to its own share of a prompt. */
    public String readUpTo(byte[] content, int maxCharacters) {
        String trimmed = textOf(content);
        return trimmed.length() <= maxCharacters ? trimmed : trimmed.substring(0, maxCharacters).strip();
    }

    private String textOf(byte[] content) {
        PositionDocumentFormatReader reader = formatReaders.stream()
                .filter(candidate -> candidate.supports(content))
                .findFirst()
                .orElseThrow(() -> ApiException.of(ErrorCode.POSITION_DOCUMENT_UNREADABLE));

        String trimmed = reader.extractText(content, settings).strip();
        if (trimmed.isEmpty()) {
            throw ApiException.userFacing(ErrorCode.POSITION_DOCUMENT_UNREADABLE,
                    "This looks like a scanned image with no text layer. "
                            + "Save it as .docx or PDF, with a text layer, and try again.");
        }
        return trimmed;
    }
}
