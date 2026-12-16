package app.lightmove.api.publicapi.controller;

import app.lightmove.api.publicapi.capability.CapabilityCallers;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** The `Uncava-On-Behalf-Of` header a write route reads, documented once for every route that takes it. */
@Target({ElementType.METHOD, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Parameter(in = ParameterIn.HEADER, name = CapabilityCallers.ON_BEHALF_OF, required = false,
        description = "A workspace key only: the user id of an active staff member this change is made for. It is "
                + "checked against their own access and recorded as theirs; it never widens the key's. Required "
                + "where the change is a person's: opening a position, changing a task, a note, the talent pool.",
        schema = @Schema(type = "string", format = "uuid"))
public @interface OnBehalfOfHeader {}
