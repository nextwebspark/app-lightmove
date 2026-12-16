package app.lightmove.api.candidate.model;

import java.util.UUID;
import org.springframework.modulith.NamedInterface;

/** One line of the consent register: a consent a person was asked for, or their objection to being contacted. */
@NamedInterface(name = "api", propagate = false)
public sealed interface ConsentRegisterLine permits ConsentRegisterRow, ObjectionRegisterRow {

    UUID personId();

    String personName();
}
