package app.lightmove.api.workspace.model;

import app.lightmove.api.workspace.constant.WorkspaceMode;

/** How a workspace presents itself on a document it sends out: its name, who it hires for, and its logo's address. */
public record FirmBrand(String name, WorkspaceMode mode, String logoUrl) {}
