package com.qtsurfer.api.sdk;

import com.qtsurfer.api.sdk.internal.LivePageLinks;

import java.util.Map;
import java.util.Optional;

/**
 * A paper-trading read and its cache validator.
 *
 * @param notModified whether the API confirmed that the earlier representation is current
 * @param etag server validator, or null if none was supplied
 * @param data the returned paper data, or null when the response was not modified
 * @param <T> the response model
 */
public record PaperSnapshot<T>(boolean notModified, String etag, T data) {
    /** Extract an opaque continuation cursor from a paper page's HAL links. */
    public static Optional<String> nextCursor(Map<String, Object> links) {
        if (links == null || !(links.get("next") instanceof Map<?, ?> next)
                || !(next.get("href") instanceof String href)) {
            return Optional.empty();
        }
        String cursor = LivePageLinks.queryParameters(href).get("cursor");
        if (cursor == null) {
            throw new IllegalArgumentException("Paper continuation link has no cursor");
        }
        return Optional.of(cursor);
    }
}
