# Authentication

The SDK exchanges an API key for a short-lived JWT and uses that JWT for API requests. API keys are
only sent to the authentication endpoint. Services that already obtain access tokens another way can
supply them instead; see [Supplying your own tokens](#supplying-your-own-tokens).

## Default authenticated session

Set `QTSURFER_APIKEY` and let the SDK manage the session:

```java
import com.qtsurfer.api.sdk.QTSurfer;
import com.qtsurfer.api.sdk.auth.AuthenticatedClient;

AuthenticatedClient qts = QTSurfer.authenticate();
```

Pass the key directly when environment configuration is unsuitable:

```java
AuthenticatedClient qts = QTSurfer.authenticate("ak_...");
```

`AuthenticatedClient` refreshes a token before it expires and retries one `401` after obtaining a
new token. An invalid, revoked, expired, or unrecognized API key raises `QTSAuthError`; the server
does not distinguish those cases in its `401` response. Where the deployment
requires scopes, a valid key with none returns `403` `apikey_without_scopes` and no token. Add at
least one resource/action scope to the key in the web app; retrying the same key will not help.
`QTSAuthError.getAuthTokenError()` retains the typed server error, including its code and message;
`getStatusCode()` reports the HTTP status. A rate limit or other API failure raises `QTSError`.

An API key may have an expiry independent of the JWT. When present, `AuthTokenResponse.getKeyExp()`
is the key's expiry in epoch seconds; `getAccount().getApiKeyExpiresAt()` exposes the same moment in
UTC. A non-expiring key has no token `key_exp` and a `null` account expiry. Rotate the key before it
expires: a token already issued continues working until its own `expires_in` elapses.

## Supplying your own tokens

When tokens come from somewhere other than an API-key exchange, for example a server-side service
that already receives QTSurfer access tokens for its users, pass a `TokenSource`. It is a
functional interface that returns an `AuthTokenResponse` and may throw.

```java
import com.qtsurfer.api.sdk.QTSurfer;
import com.qtsurfer.api.sdk.auth.AuthenticatedClient;
import com.qtsurfer.api.sdk.auth.TokenSource;

TokenSource source = () -> myIdentityService.currentToken(userId); // returns an AuthTokenResponse

AuthenticatedClient qts = QTSurfer.withTokenSource(source);
```

An overload accepts `AuthOptions` for a custom base URL, token store, HTTP client, or executor.

The source takes the place of the API-key exchange and nothing else changes. It is called once when
the session is created, again shortly before the current token's `expires_in` elapses, and once
more after a `401`, after which the failed call is retried once. Every token is also saved to the
configured `TokenStore`, and a session whose store already holds a token starts from it without
calling the source. No API key is read or sent, and the token endpoint is never called.

The returned token needs a non-blank `access_token`. `expires_in` is in seconds; when it is absent
the session assumes one hour. If the source throws, returns `null`, or returns a token without an
`access_token`, the session raises `QTSAuthError` with the original exception as its cause, as it
would for a failed API-key exchange.

`refresh()` is synchronized, so a session never has two source calls in flight at once, but the
calls can come from any thread, including one completing an asynchronous request. Keep the source
quick and thread-safe, and do not make it wait on another thread that is using the same session.

## Persisting tokens

Tokens are in memory by default. Implement `TokenStore` to keep them in a file, keychain, or secret
manager. The store owns the storage security policy.

```java
import com.qtsurfer.api.client.model.AuthTokenResponse;
import com.qtsurfer.api.sdk.QTSurfer;
import com.qtsurfer.api.sdk.auth.AuthOptions;
import com.qtsurfer.api.sdk.auth.TokenStore;

TokenStore store = new TokenStore() {
    @Override public AuthTokenResponse load() { return null; }
    @Override public void save(AuthTokenResponse token) { }
    @Override public void clear() { }
};

var qts = QTSurfer.authenticate(null, AuthOptions.builder().store(store).build());
```

`AuthOptions` also accepts `baseUrl`, `httpClient`, and `executor` for custom targets, transports,
and execution resources.

## Hand-managed JWT

Use `QTSurfer.builder()` only when the caller owns JWT refresh:

```java
import com.qtsurfer.api.sdk.QTSurfer;

QTSurfer qts = QTSurfer.builder()
        .baseUrl("https://api.qtsurfer.net/v1")
        .token(System.getenv("JWT_API_TOKEN"))
        .build();
```

This entry point does not exchange an API key or refresh the supplied token.

## Read granted scopes

`AuthTokenResponse.getScopes()` and `qts.getAccount().getScopes()` return the same map of
resource names to action lists, for example `{"backtests":["read","write","execute"],
"exchanges":["read"]}`. Names are lower case; a key with no scopes has `{}`. The API enforces the
required scope on protected operations and returns `403` with `code: insufficient_scope` and the
missing `resource:action` in `required`. Add that grant to the API key and obtain a new token; an
existing token retains the scopes it had when issued. See the
[API auth guide](https://www.qtsurfer.com/docs/developers/api/auth) for resource and action definitions.

Custom token stores must preserve the nested map when serializing `AuthTokenResponse`. If an old
persisted token has the former `scopes: []` shape, discard it and obtain a new token, or migrate
only an empty legacy list to `{}` before reading it with the current generated model.

### Rate limits

The gateway can return HTTP 429 with `Retry-After`; read it through
`QTSError.getResponseHeaders()`. The SDK waits automatically for retryable reads
within a workflow's polling budget. An operation that starts work is not
automatically retried on 429.
