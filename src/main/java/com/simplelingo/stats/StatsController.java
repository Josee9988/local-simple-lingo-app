package com.simplelingo.stats;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/stats")
@Tag(name = "Stats")
public class StatsController {

    private final StatsService service;

    public StatsController(StatsService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "Study statistics",
            description = "Counts per state, today's work, current streak, 30-day retention, the last 30 days, "
                    + "a 14-day forecast and the entries you fail most.")
    public StatsService.Overview overview(
            @io.swagger.v3.oas.annotations.Parameter(description = "Days the charts cover: 30 (default), 90 or 365; the previous period of the same length is returned too, to compare")
            @RequestParam(required = false, defaultValue = "30") int range,
            @io.swagger.v3.oas.annotations.Parameter(description = "Only this language (ISO 639-1); omit for all. The streak always counts every language")
            @RequestParam(required = false) String language) {
        return service.overview(range, language == null || language.isBlank() ? null : language);
    }
}
