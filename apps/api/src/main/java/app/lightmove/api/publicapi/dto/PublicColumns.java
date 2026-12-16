package app.lightmove.api.publicapi.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(name = "Columns", description = "A position's own columns, in the order the grid shows them")
public record PublicColumns(@Schema(description = "The columns") List<PublicColumn> columns) {}
