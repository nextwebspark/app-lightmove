package app.lightmove.api.notetaker.model;

import app.lightmove.api.notetaker.constant.CallSuggestionKind;
import java.time.Instant;
import org.springframework.modulith.NamedInterface;

/**
 * A change a recorded call suggests that nobody has applied or skipped yet: what it is, the words it rests on, the time
 * into the call they were said, and when the call took place.
 */
@NamedInterface(name = "api", propagate = false)
public record PendingCallSuggestion(CallSuggestionKind kind, SuggestedValue value, String said, String at,
                                    Instant callStartsAt) {}
