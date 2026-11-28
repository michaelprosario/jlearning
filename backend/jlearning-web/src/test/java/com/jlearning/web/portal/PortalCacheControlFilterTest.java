package com.jlearning.web.portal;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class PortalCacheControlFilterTest {

    private final PortalCacheControlFilter filter = new PortalCacheControlFilter();

    private String cacheControlFor(String method, String uri) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(new MockHttpServletRequest(method, uri), response, chain);
        assertThat(chain.getRequest()).as("the request continues down the chain").isNotNull();
        return response.getHeader("Cache-Control");
    }

    @Test
    void hashedFilesAreCachedForAYear() throws Exception {
        assertThat(cacheControlFor("GET", "/main-MQ7DXHLF.js")).isEqualTo(PortalCacheControlFilter.IMMUTABLE);
        assertThat(cacheControlFor("GET", "/styles-EWC6GRNC.css")).isEqualTo(PortalCacheControlFilter.IMMUTABLE);
    }

    @Test
    void indexAndRoutesAreRevalidated() throws Exception {
        assertThat(cacheControlFor("GET", "/")).isEqualTo(PortalCacheControlFilter.REVALIDATE);
        assertThat(cacheControlFor("GET", "/index.html")).isEqualTo(PortalCacheControlFilter.REVALIDATE);
        assertThat(cacheControlFor("GET", "/podcasts/42")).isEqualTo(PortalCacheControlFilter.REVALIDATE);
    }

    @Test
    void leavesApiResponsesAlone() throws Exception {
        assertThat(cacheControlFor("GET", "/api/v1/podcasts/recent")).isNull();
        assertThat(cacheControlFor("POST", "/api/v1/auth/login")).isNull();
        assertThat(cacheControlFor("GET", "/actuator/health")).isNull();
    }
}
