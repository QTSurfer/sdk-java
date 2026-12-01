package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.LiveRunDetail;

/**
 * An owned live-run read and its cache validator.
 *
 * @param notModified whether the API confirmed that the supplied validator is current
 * @param etag server validator, or null when the API supplies none
 * @param run live-run detail, or null for a not-modified response
 */
public record LiveRunSnapshot(boolean notModified, String etag, LiveRunDetail run) {}
