package com.simplelingo.review;

import com.simplelingo.review.ReviewService.Outcome;
import com.simplelingo.review.ReviewService.Submission;
import com.simplelingo.review.domain.Direction;
import com.simplelingo.review.domain.ExerciseLevel;
import com.simplelingo.review.domain.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/reviews")
@Tag(name = "Reviews", description = "Record how a card went")
public class ReviewController {

    @Schema(description = "Cards to reveal send `result`; typing cards send `answer` and the server decides the result. A card to reveal may also be answered by typing: send `answer` instead of `result`")
    public record Request(
            @NotNull Long entryId,
            @Schema(description = "STRUGGLED, REMEMBERED or EASY; notes and images also accept HARD (\"half understood\")") Result result,
            @Schema(description = "The typed answer: required for typing cards, optional on cards to reveal (instead of `result`)") String answer,
            @Schema(description = "Client-generated id: sending the same one twice counts once, so a retry after a "
                    + "dropped connection is safe") UUID clientRef,
            @Schema(description = "How long the answer took, in milliseconds (optional): it feeds the study-time statistics") Integer durationMs,
            @Schema(description = "The side that was on screen, as `direction` of the card said. Optional, but send it: the card may have changed since (another tab), and the answer is judged against what was asked") Direction direction,
            @Schema(description = "How it was asked, as `exercise` of the card said (optional, like `direction`)") ExerciseLevel exercise,
            @Schema(description = "How long ago it was answered, in milliseconds, when the answer had to wait for the connection (optional)") Long agoMs) {
    }

    private final ReviewService service;

    public ReviewController(ReviewService service) {
        this.service = service;
    }

    @PostMapping
    @Operation(summary = "Submit a review",
            description = "An answer is judged against the `direction` and `exercise` sent (the ones of the card shown) or, without them, those of the entry's schedule. "
                    + "For typing cards (and for cards to reveal answered by typing) the answer is compared tolerantly (case, accents and small typos): "
                    + "a clean answer counts as REMEMBERED, a typo as HARD and a wrong one as STRUGGLED. "
                    + "The response says what happens next.")
    @ApiResponse(responseCode = "400", description = "A card to reveal needs a result or an answer")
    @ApiResponse(responseCode = "404", description = "No such entry")
    public Outcome submit(@Valid @RequestBody Request request) {
        return service.submit(new Submission(request.entryId(), request.result(), request.answer(), request.clientRef(), request.durationMs(),
                request.direction(), request.exercise(), request.agoMs()));
    }
}
