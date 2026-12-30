package com.simplelingo.i18n;

import com.simplelingo.profile.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.LocaleResolver;

@Configuration
class I18nConfig {

    @Bean
    MessageSource messageSource(UiBundles bundles) {
        return new JsonMessageSource(bundles);
    }

    /** The app speaks the learner's base language (or English when it has no translation yet), never the browser's. */
    @Bean
    LocaleResolver localeResolver(ProfileService profile, UiBundles bundles) {
        return new LocaleResolver() {
            @Override
            public Locale resolveLocale(HttpServletRequest request) {
                return Locale.forLanguageTag(bundles.resolve(profile.baseLanguage()));
            }

            @Override
            public void setLocale(HttpServletRequest request, HttpServletResponse response, Locale locale) {
                throw new UnsupportedOperationException("The language is part of the profile: PUT /api/profile");
            }
        };
    }
}
