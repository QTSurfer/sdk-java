package com.qtsurfer.api.sdk;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * An owner-only notification that a run's REST representation needs to be refreshed.
 *
 * @param v payload version
 * @param runId identifier of the changed run
 * @param changed resources affected, such as run, attachments, or deliveries
 * @param atMs notification time in epoch milliseconds
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record LiveRunChange(int v, String runId, List<String> changed, long atMs) {
    /** Copy the resource names while retaining unrecognized values for forward compatibility. */
    public LiveRunChange {
        changed = List.copyOf(changed);
    }
}
