package com.jlearning.web.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jlearning.core.shared.ErrorType;
import com.jlearning.web.api.ApiResult;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * ADM-04: refuses an oversized OPML paste from its Content-Length, before the body is read into
 * memory. The use case enforces the same limit on the text itself, which also covers chunked bodies.
 * Registered after Spring Security, so unauthenticated callers still get 401 first.
 */
@Configuration
public class RequestSizeLimitConfiguration {

    static final String OPML_PREVIEW_PATH = "/api/v1/admin/content-sources/preview-opml";
    /** 1 MB of OPML text, with room for JSON escaping. */
    static final long MAX_OPML_REQUEST_BYTES = 2L * 1024 * 1024;

    @Bean
    FilterRegistrationBean<RequestSizeLimitFilter> opmlRequestSizeLimit(ObjectMapper json) {
        FilterRegistrationBean<RequestSizeLimitFilter> registration =
                new FilterRegistrationBean<>(new RequestSizeLimitFilter(MAX_OPML_REQUEST_BYTES, json));
        registration.addUrlPatterns(OPML_PREVIEW_PATH);
        return registration;
    }

    static final class RequestSizeLimitFilter extends OncePerRequestFilter {

        private final long maxBytes;
        private final ObjectMapper json;

        RequestSizeLimitFilter(long maxBytes, ObjectMapper json) {
            this.maxBytes = maxBytes;
            this.json = json;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getContentLengthLong() > maxBytes) {
                response.setStatus(HttpStatus.PAYLOAD_TOO_LARGE.value());
                response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                json.writeValue(response.getOutputStream(), ApiResult.error(ErrorType.VALIDATION,
                        "The OPML is too large. Paste at most 1 MB at a time."));
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
