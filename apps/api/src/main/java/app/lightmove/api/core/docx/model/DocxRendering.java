package app.lightmove.api.core.docx.model;

import java.util.Set;

/** A filled Word document, and the paths its tags named that the values did not hold, each left blank. */
public record DocxRendering(byte[] content, Set<String> unresolvedPaths) {

    public DocxRendering {
        unresolvedPaths = Set.copyOf(unresolvedPaths);
    }
}
