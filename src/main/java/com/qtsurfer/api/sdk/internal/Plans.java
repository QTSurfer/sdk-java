package com.qtsurfer.api.sdk.internal;

import com.qtsurfer.api.client.api.AccountApi;
import com.qtsurfer.api.sdk.PlanSnapshot;

/** Adapts the generated plan read to the SDK's conditional-read API. */
public final class Plans {
    private Plans() {}

    /** Read the public plan catalogue, optionally with a cache validator. */
    public static PlanSnapshot read(AccountApi account, String ifNoneMatch) {
        var result = PaperReads.read("getPlans", ifNoneMatch, () -> account.listPlansWithHttpInfo(ifNoneMatch));
        return new PlanSnapshot(result.notModified(), result.etag(), result.data());
    }
}
