package app.lightmove.api.workspace.model;

import app.lightmove.api.core.tenant.WorkspaceMode;
import org.springframework.modulith.NamedInterface;

/** How a workspace presents itself on a document it sends out: its name, who it hires for, and its logo's address. */
@NamedInterface(name = "api", propagate = false)
public record FirmBrand(String name, WorkspaceMode mode, String logoUrl) {}
