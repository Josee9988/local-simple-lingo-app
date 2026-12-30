package com.simplelingo.stats;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The learner profiles earned so far and the day each was first earned (the profiles themselves are worked out in the browser). */
@RestController
@RequestMapping("/api/profiles")
@Tag(name = "Stats")
public class PersonaController {

    private static final Pattern ID = Pattern.compile("[A-Za-z]{2,40}");

    public record Earned(String id, LocalDate earnedOn) {
    }

    public record Claim(List<String> ids) {
    }

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public PersonaController(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    @GetMapping
    @Operation(summary = "The profiles earned so far", description = "Oldest first, each with the day it was first earned.")
    public List<Earned> earned() {
        return jdbc.query("SELECT id, earned_on FROM earned_persona ORDER BY earned_on, id",
                (rs, n) -> new Earned(rs.getString(1), rs.getObject(2, LocalDate.class)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.OK)
    @Transactional
    @Operation(summary = "Record the profiles you have just earned", description = "Ones already earned keep their first day. Returns every profile earned.")
    public List<Earned> claim(@RequestBody Claim claim) {
        LocalDate today = LocalDate.now(clock);
        for (String id : claim.ids() == null ? List.<String>of() : claim.ids().stream().distinct().limit(100).toList()) {
            if (id != null && ID.matcher(id).matches()) {
                jdbc.update("INSERT INTO earned_persona (id, earned_on) VALUES (?, ?) ON CONFLICT (id) DO NOTHING", id, today);
            }
        }
        return earned();
    }
}
