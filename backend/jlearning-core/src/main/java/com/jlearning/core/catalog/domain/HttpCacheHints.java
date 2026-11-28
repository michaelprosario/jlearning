package com.jlearning.core.catalog.domain;

/** Values for conditional HTTP requests ({@code ETag} and {@code Last-Modified}) (ING-03). */
public record HttpCacheHints(String etag, String lastModified) {

    public static HttpCacheHints none() {
        return new HttpCacheHints(null, null);
    }
}
