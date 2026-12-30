package com.simplelingo.web;

import com.simplelingo.config.SimpleLingoProperties;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SimpleLingo is a private study tool: by default nothing may be indexed. For a public demo, set
 * {@code simplelingo.seo.index=true}; the API and the operational endpoints stay out of search results either way.
 */
@RestController
class RobotsController {

    private final boolean index;

    RobotsController(SimpleLingoProperties properties) {
        this.index = properties.seo().index();
    }

    @GetMapping(value = "/robots.txt", produces = MediaType.TEXT_PLAIN_VALUE)
    ResponseEntity<String> robots() {
        String body = index
                ? "User-agent: *\nAllow: /\nDisallow: /api/\nDisallow: /actuator/\nDisallow: /swagger-ui/\n"
                : "User-agent: *\nAllow: /landing$\nDisallow: /\n"; // private, except the presentation page
        return ResponseEntity.ok(body);
    }
}
