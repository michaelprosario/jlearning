package com.jlearning.web.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class RequestSizeLimitFilterTest {

    private final RequestSizeLimitConfiguration.RequestSizeLimitFilter filter =
            new RequestSizeLimitConfiguration.RequestSizeLimitFilter(100, new ObjectMapper());

    private static MockHttpServletRequest post(int bytes) {
        MockHttpServletRequest request =
                new MockHttpServletRequest("POST", RequestSizeLimitConfiguration.OPML_PREVIEW_PATH);
        request.setContent(new byte[bytes]);
        return request;
    }

    @Test
    void passesRequestsWithinTheLimit() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(post(100), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void refusesOversizedRequestsWithAnApiResult() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(post(101), response, chain);

        assertThat(chain.getRequest()).isNull();
        assertThat(response.getStatus()).isEqualTo(413);
        assertThat(response.getContentAsString())
                .contains("\"success\":false")
                .contains("\"errorType\":\"VALIDATION\"")
                .contains("Paste at most 1 MB");
    }
}
