# Account limits and storage usage

Create an authenticated client before using either account method:

```java
import com.qtsurfer.api.sdk.QTSurfer;

QTSurfer qts = QTSurfer.builder()
        .baseUrl("https://api.qtsurfer.net/v1")
        .token(System.getenv("QTSURFER_TOKEN"))
        .build();
```

## Read tier limits

Both `QTSurfer` and API-key-authenticated `AuthenticatedClient` expose these operations. Use the
authenticated client when the application already exchanges an API key and needs automatic token
refresh; both surfaces return the same generated response types.

`getAccount()` returns the caller id, tier, and the limits that apply to the account.
Its required `scopes` is a resource-to-actions map shared with token responses; the API enforces
them on protected operations. A missing grant returns a typed `403 insufficient_scope` error. See
[auth.md](auth.md#read-granted-scopes).
When an API key has an expiry, `getApiKeyExpiresAt()` returns it in UTC. A `null` value means no
expiry applies; it is separate from the lifetime of the current JWT.

```java
import com.qtsurfer.api.client.model.Account;

Account account = qts.getAccount();
System.out.printf("%s permits %d datasets and %d bytes total%n",
        account.getTier(), account.getMaxDatasets(), account.getMaxTotalStorageBytes());
```

## Read current usage

`getAccountUsage()` returns the current dataset, strategy, signal, and aggregate storage use.

```java
import com.qtsurfer.api.client.model.AccountUsage;

AccountUsage usage = qts.getAccountUsage();
System.out.printf("Signals use %d bytes; total use is %d bytes%n",
        usage.getSignalBytesUsed(), usage.getStorageBytesUsed());
```

Datasets, registered strategies, and retained execution signals share one storage pool. Check usage
for a high-volume live run. Disable relay when no consumer needs real-time signals.
Retained REST history is available independently of relay. See [live.md](live.md) for the relay and signal-history lifecycle.

`getMaxImportRangeHours()` is the DEX range. CEX range, lookback and monthly per-market limits are
available through `getMaxCexImportRangeHours()`, `getMaxCexHistoryDays()` and
`getMaxCexImportInstrumentsPerMonth()`. `getMaxConcurrentImports()` applies to work in flight.
`getAccountUsage()` reports the month and per-market counters when the platform supplies them.

`getMaxCollections()` is the plan's collection quota when supplied. Exceeding it prevents creation,
without changing existing collections or preventing their update or deletion.

## Public plan limits

Call `QTSurfer.builder().build().getPlans()` without credentials to list plan limits.
Use `getPlans(previousEtag)` to check a cached representation. A snapshot with
`notModified()` keeps the prior data. `getAccount()` adds the authenticated account's live
run, detached-run, sandbox-duration, DEX-pool and wildcard limits.
