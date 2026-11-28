package com.jlearning.web.portal;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Serves the built Angular portal from the API, for the single-container deployment
 * (docs/deploymentTechPlan.md §4.2, §4.3). Controllers take precedence; this handler only sees
 * requests no controller matched.
 */
@Configuration
@ConditionalOnProperty(prefix = "jlearning.portal", name = "enabled", havingValue = "true")
public class PortalConfiguration implements WebMvcConfigurer {

    private final PortalProperties portal;

    public PortalConfiguration(PortalProperties portal) {
        this.portal = portal;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations(portal.location())
                // No resolver cache: it never evicts, and every distinct deep link would add an entry.
                .resourceChain(false)
                .addResolver(new PortalResourceResolver());
    }

    @Bean
    FilterRegistrationBean<PortalCacheControlFilter> portalCacheControl() {
        FilterRegistrationBean<PortalCacheControlFilter> registration =
                new FilterRegistrationBean<>(new PortalCacheControlFilter());
        registration.addUrlPatterns("/*");
        // Before Spring Security, so its default no-store header sees ours and leaves it alone.
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE + 10);
        return registration;
    }
}
