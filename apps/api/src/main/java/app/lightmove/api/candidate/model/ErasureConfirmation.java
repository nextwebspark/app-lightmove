package app.lightmove.api.candidate.model;

import app.lightmove.api.candidate.constant.ErasedHolding;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** What the letter confirming an erasure says, read before the person's rows went. */
public record ErasureConfirmation(String personName, String controllerName, @Nullable String privacyContactEmail,
                                  String erasedBy, Instant erasedAt, DataRequest request,
                                  Map<ErasedHolding, Long> holdings, boolean suppressed) {}
