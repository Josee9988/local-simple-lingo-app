package com.simplelingo.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.simplelingo.config.SimpleLingoProperties;
import org.junit.jupiter.api.Test;

class RobotsControllerTest {

    @Test
    void aPublicDemoCanOptIntoIndexingButNeverExposesTheApi() {
        var controller = new RobotsController(new SimpleLingoProperties(null, null, new SimpleLingoProperties.Seo(true), null));
        assertThat(controller.robots().getBody()).contains("Allow: /", "Disallow: /api/", "Disallow: /actuator/");
    }
}
