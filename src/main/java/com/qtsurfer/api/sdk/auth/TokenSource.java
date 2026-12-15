package com.qtsurfer.api.sdk.auth;

import com.qtsurfer.api.client.model.AuthTokenResponse;

/**
 * Caller-supplied origin of access tokens for an {@link AuthenticatedClient}.
 *
 * <p>Use it when the JWT is not obtained by exchanging an API key — for
 * example a server-side integrator that already receives QTSurfer access
 * tokens for its users through its own trusted channel. Pass an implementation
 * to {@link AuthenticatedClient#withTokenSource(TokenSource, AuthOptions)} (or
 * {@link com.qtsurfer.api.sdk.QTSurfer#withTokenSource(TokenSource, AuthOptions)});
 * the session then calls {@link #fetch()} wherever an API-key session would
 * exchange its key: once when the session is created, again shortly before the
 * previous token's {@code expires_in} elapses, and once more after a
 * {@code 401}. Nothing else about the session changes.
 *
 * <p>The returned {@link AuthTokenResponse} must carry a non-blank
 * {@code access_token}. {@code expires_in} (seconds) drives the proactive
 * refresh; when it is absent the session assumes one hour. Every other field is
 * passed through untouched to {@link AuthenticatedClient#token()} and the
 * configured {@link TokenStore}.
 *
 * <p><strong>Failures.</strong> An implementation may throw any exception. The session surfaces it as a
 * {@link com.qtsurfer.api.sdk.errors.QTSAuthError} with the original exception
 * as its cause — exactly as it would a failed API-key exchange — so callers
 * have a single type to handle. Returning {@code null}, or a token without an
 * {@code access_token}, is reported the same way.
 *
 * <p><strong>Threading.</strong> The session invokes the source only from
 * {@link AuthenticatedClient#refresh()}, which is {@code synchronized}, so a
 * session never has two {@code fetch()} calls in flight at once. It does not
 * pin them to one thread, though: the call may come from whichever thread
 * issues a request, or from a thread completing an asynchronous one. The
 * session's lock is held for the duration of the call, so an implementation
 * should return promptly and must not wait on another thread that is itself
 * using the same session. When several threads find the token due at the same
 * moment they refresh one after another, so a source may be asked for two
 * tokens back to back; it should tolerate that, for instance by returning a
 * still-valid token it already holds.
 */
@FunctionalInterface
public interface TokenSource {

    /**
     * Return a currently valid access token.
     *
     * @return the token to use as the bearer credential; never {@code null}
     * @throws Exception if no token can be produced; it is reported as a
     *         {@link com.qtsurfer.api.sdk.errors.QTSAuthError}
     */
    AuthTokenResponse fetch() throws Exception;
}
