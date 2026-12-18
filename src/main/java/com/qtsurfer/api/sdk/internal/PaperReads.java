package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.client.invoker.ApiException;
import com.qtsurfer.api.client.invoker.ApiResponse;
import com.qtsurfer.api.sdk.PaperSnapshot;
import com.qtsurfer.api.sdk.errors.QTSError;

import java.util.function.Function;

/** Decodes conditional paper reads and hides generated transport wrappers. */
public final class PaperReads {
    private PaperReads() {}

    /** Read a typed snapshot and transform its decoded body. */
    public static <Wire, Result> PaperSnapshot<Result> read(
            String operation, String ifNoneMatch, ApiCalls.ApiCall<ApiResponse<Wire>> call,
            Function<Wire, Result> body) {
        try {
            ApiResponse<Wire> response = call.invoke();
            String etag = response.getHeaders().entrySet().stream()
                    .filter(header -> header.getKey().equalsIgnoreCase("ETag"))
                    .flatMap(header -> header.getValue().stream())
                    .findFirst().orElse(null);
            return new PaperSnapshot<>(false, etag, body.apply(response.getData()));
        } catch (ApiException e) {
            if (e.getCode() == 304) {
                String etag = e.getResponseHeaders() == null ? ifNoneMatch
                        : e.getResponseHeaders().firstValue("ETag").orElse(ifNoneMatch);
                return new PaperSnapshot<>(true, etag, null);
            }
            throw new QTSError(operation + " call failed: " + ApiCalls.describe(e), e);
        }
    }

    /** Read a typed snapshot whose decoded body needs no transformation. */
    public static <T> PaperSnapshot<T> read(
            String operation, String ifNoneMatch, ApiCalls.ApiCall<ApiResponse<T>> call) {
        return read(operation, ifNoneMatch, call, Function.identity());
    }
}
