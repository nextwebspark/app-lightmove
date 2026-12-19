package app.lightmove.api.core.wording.model;

import java.util.List;

/** A {@code wording/*.catalogue.json} file as written: the web one is generated from the SPA's wording modules. */
public record WordingCatalogueFile(List<WordingCatalogueFileEntry> entries, List<NeverOnScreenWord> neverOnScreen) {
}
