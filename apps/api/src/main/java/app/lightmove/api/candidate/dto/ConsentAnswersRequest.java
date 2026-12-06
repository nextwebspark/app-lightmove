package app.lightmove.api.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/** The person's answer on their privacy page (V280); {@code answers} per purpose is an older page's, kept a release. */
public record ConsentAnswersRequest(@Size(max = 20) String choice,
                                    @Size(max = 10) List<@Valid ConsentAnswerRequest> answers) {}
