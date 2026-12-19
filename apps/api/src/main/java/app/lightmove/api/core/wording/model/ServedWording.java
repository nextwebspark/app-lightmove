package app.lightmove.api.core.wording.model;

import app.lightmove.api.core.wording.constant.WordingSurface;
import java.util.Map;

/**
 * The live release as it serves: per surface, each edited text that can serve, by key, and the screens' bundle tag.
 * An edit whose placeholders no longer match the shipped text's is left out, so its shipped text serves.
 */
public record ServedWording(int version, Map<WordingSurface, Map<String, String>> texts, String screensTag) {
}
