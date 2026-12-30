package com.simplelingo.config;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.filter.ShallowEtagHeaderFilter;

/**
 * The application's static files are served with {@code Cache-Control: no-cache} plus a content-based {@code ETag}: the browser keeps them
 * but asks "has this changed?" every time and gets an empty {@code 304} when not. The ETag comes from the bytes, so a rebuilt
 * app is always picked up (jar entries carry a fixed timestamp, which would make {@code Last-Modified} unreliable).
 * Pictures are the exception: they never change and carry their own year-long cache (see EntryImageController).
 */
@Configuration
class StaticCacheConfig {

    @Bean
    FilterRegistrationBean<ShallowEtagHeaderFilter> staticEtags() {
        // A weak validator ("W/...") keeps Tomcat's compression on: it never compresses a response with a strong ETag
        ShallowEtagHeaderFilter filter = new ShallowEtagHeaderFilter();
        filter.setWriteWeakETag(true);
        FilterRegistrationBean<ShallowEtagHeaderFilter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("/app/*", "/i18n/*", "/icons/*", "/screenshots/*", "/pics/*", "/sw.js", "/robots.txt");
        registration.setName("staticEtags");
        return registration;
    }
}
