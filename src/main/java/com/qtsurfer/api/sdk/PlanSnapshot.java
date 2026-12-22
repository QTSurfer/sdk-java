package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.PlanList;

/**
 * A public plan catalogue read and the validator for reading it again.
 *
 * @param notModified whether the API confirmed that the earlier representation is current
 * @param etag the validator, or null when none was supplied
 * @param data the returned plans, or null when the response was not modified
 */
public record PlanSnapshot(boolean notModified, String etag, PlanList data) {}
