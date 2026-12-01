package com.qtsurfer.api.sdk.errors;

import com.qtsurfer.api.client.invoker.ApiException;
import com.qtsurfer.api.client.model.ResponseError;

import java.util.OptionalLong;
import java.util.regex.Pattern;

/** Signals at a cursor's position have expired from REST retention. */
public final class QTSLiveSignalCursorExpiredError extends QTSError {
    private static final Pattern RESTART = Pattern.compile("\\bavailableSinceMs=([0-9]{1,19})\\b");

    /** Create the typed form of an HTTP 410 on retained signals. */
    public QTSLiveSignalCursorExpiredError(ApiException cause) {
        super("Live signal cursor expired", cause);
    }

    /**
     * Return the earliest retained timestamp reported by the server, when known.
     *
     * @return the new lower bound in epoch milliseconds, or empty when no bound was reported
     */
    public OptionalLong getAvailableSinceMs() {
        var match = RESTART.matcher(getResponseError().map(ResponseError::getMessage).orElse(""));
        if (!match.find()) return OptionalLong.empty();
        try {
            return OptionalLong.of(Long.parseLong(match.group(1)));
        } catch (NumberFormatException outOfRange) {
            return OptionalLong.empty();
        }
    }
}
