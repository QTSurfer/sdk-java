# Strategies and validation

Examples assume an authenticated `QTSurfer qts`; see [auth.md](auth.md) for setup and token ownership.

This guide covers registering and validating source through the SDK. For the Java strategy itself —
indicators, `emitBuy`/`emitSell`, information signals, order configuration, and chart metadata —
use the API's [Coding Java strategies](https://www.qtsurfer.com/docs/strategies/java/strategy_coding) guide.
For agent-assisted authoring, install the maintained
[`qtsurfer-java-strategy`](https://github.com/QTSurfer/strategy-skills) skill.

## Compile and validate

`compile` registers the supplied strategy source and returns a `Strategy`. Validate it before
spending a backtest: validation instantiates the compiled strategy and drives a bounded synthetic
series. `Strategy.requires()` reports required plan capabilities from the compile response; for
example, `indicators.pro` means this strategy uses pro indicators. Registration is allowed even
when the current plan does not include a requirement, but running it is refused with HTTP `402`.
Read the typed refusal and optional upgrade link from `QTSError.getPlanRequiredError()` and
`QTSError.getUpgradeUrl()`.

```java
import com.qtsurfer.api.sdk.ValidationOutcome;

var strategy = qts.compile(source).join();
ValidationOutcome outcome = qts.validateStrategy(strategy.id());

if (outcome instanceof ValidationOutcome.NotQueued existing) {
    System.out.println(existing.state().getValidation());
}
```

Validation is idempotent. `Queued` means this call started work; `NotQueued` only means that no new
work was required. It is not a passed verdict: read `getStrategyState(strategyId)` and poll on your own
schedule while its validation is `PENDING`. A check can stall, so callers should use a deadline.

```java
import com.qtsurfer.api.client.model.StrategyState;

StrategyState state = qts.getStrategyState(strategy.id());
switch (state.getValidation()) {
    case PASSED -> System.out.println("Validation passed");
    case FAILED -> System.out.println(state.getDetail());
    case PENDING, NOT_VALIDATED -> System.out.println("No final verdict yet");
}
```

`PASSED` means only that the class loaded and survived the bounded check; it is not a guarantee of
trading performance or safety. Recompiling supersedes a prior verdict.

## Manage registered strategies

```java
var mine = qts.getStrategies();       // Empty when none are registered.
String source = qts.getStrategyCode(strategyId);
qts.deleteStrategy(strategyId);
```

`getStrategies()` lists active registrations. Pass `true` to include soft-deleted strategies and
their `deletedAt` timestamps when reconciling a local catalogue; the default is `false`.

```java
var all = qts.getStrategies(true);
all.stream().filter(strategy -> strategy.getDeletedAt() != null)
        .forEach(strategy -> System.out.println(strategy.getStrategyId() + " deleted " + strategy.getDeletedAt()));
```

Listing is intentionally compact and omits each strategy's validation state. `getStrategyCode` and
`deleteStrategy` return `404` for a strategy not registered by the caller. Deleting a registration
does not alter historical backtests; recompiling the same source creates a new strategy id.

The strategy list and state expose `getName()` when the source declares a name and `getLanguage()`
for Java or QTScript. Use those to label entries without reading each source.

The handle returned by compile also provides name() and language() when the response includes them.

The strategy state from `getStrategy()` and successful `validateStrategy()` can include the
latest compilation's declared properties. Each property can report its scalar type and whether
it is built in. Older compilations can omit the list or either field. Register the source again
to refresh metadata. Built-in properties are valid sweep axes.
