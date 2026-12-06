package app.lightmove.api.candidate.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * The person's answer on their privacy page: {@code choice}, a {@code ConsentChoice} token their request or manage link
 * offered (V280), or {@code answers} per purpose — what an older page sends, still taken for one release.
 */
public record ConsentAnswersRequest(@Size(max = 20) String choice,
                                    @Size(max = 10) List<@Valid ConsentAnswerRequest> answers) {}
