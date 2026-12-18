# Backtests and parameter sweeps

Examples assume an authenticated `QTSurfer qts`; see [auth.md](auth.md) for setup and token ownership.

## Backtest workflow

Managed-exchange preparation accepts the cadences included in the account's plan; see the API's
[cadences by plan](https://www.qtsurfer.com/docs/developers/api/backtest_execute#cadences-by-plan)
table. When the high-level SDK omits cadence, the API uses that plan's default. A cadence outside the
plan returns `402 PlanRequiredError`, which is not retryable; inspect `QTSError.getUpgradeUrl()` when
provided. The accepted response's `PrepareAccepted.getCadence()` reports the cadence in effect for
direct API-client calls. The high-level backtest and sweep workflows keep that acceptance internal.
For a user dataset, the plan does not limit cadence: omission uses the dataset's own cadence, and an
explicit cadence must be equal or a coarser exact multiple. DEX venues are not direct backtest sources:
import history as a dataset first, then use `exchangeId=user`.

A kline backtest over `exchangeId: user` requires the selected ready dataset version to have
`type=klines`; its stored cadence or a coarser exact multiple is used. Prepare rejects other data
types with `400` before queueing. Upload datasets are classified from their rows when ingest reaches
`READY`, so inspect the resulting `Dataset.type` rather than assuming every upload is a ticker.

A request is a ticker run unless it says otherwise. A strategy that reads candles needs `type(DataSourceType.KLINE)`
on its `BacktestRequest` (or `SweepRequest`); the type then applies to every stage of the run, preparation,
execution, polling, cancellation, and the sweep reads. A kline strategy submitted as a ticker run ends `Failed`
with the platform's reason. To read or cancel a run from another process, address it by its type too:
`getBacktestResult(exchangeId, DataSourceType.KLINE, jobId)`; the two-argument form reads the ticker route.

```java
ResultMap result = qts.executeBacktest(BacktestRequest.builder()
        .strategy(candleStrategy)
        .exchangeId("user")
        .datasetId("ds_candles")
        .from("2026-08-01T00:00:00Z")
        .to("2026-08-01T03:00:00Z")
        .type(DataSourceType.KLINE)
        .build()).join();
```

`executeBacktest(request)` compiles the source, prepares the requested window, submits execution, polls
both asynchronous stages, and completes with `ResultMap`. Polling uses Failsafe exponential backoff
and optional stage timeouts.

Execution can return HTTP `409` when a compiled strategy is incompatible with the current engine. The
SDK exposes this as `QTSError` (including `getStatusCode()` and the server message). Register the
strategy source again to obtain a current compiled strategy, then submit the run again; do not retry
the same compiled strategy unchanged. The same conflict can occur when submitting a sweep.

Set scalar strategy properties for one execution with `param` or `params`; omit them to use the
declared defaults. A completed `ResultMap` echoes the values in `getParams()`.

Set `baseConfig` when this run needs different initial funding, fees, or position settings from the
platform defaults. It accepts the generated `SweepBaseConfig` model and is passed unchanged to the
execution request.

```java
ResultMap result = qts.executeBacktest(BacktestRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-04-13T00:00:00Z")
        .to("2026-04-14T00:00:00Z")
        .param("ema.fast.period", 9)
        .param("ema.slow.period", 21)
        .build()).join();
```

For progress, cancellation, or compiled-strategy reuse, use the decomposed API:

```java
Strategy strategy = qts.compile(request).join();
Backtest job = strategy.executeBacktest(request, BacktestOptions.builder().build()).join();
job.progress().subscribe(/* Flow.Subscriber<BacktestProgress> */);
ResultMap result = job.await().join();
```

`Backtest.cancel()` stops SDK polling and makes a best-effort backend cancellation. Cancelling the
`CompletableFuture` returned by the shortcut only stops the caller's wait; it does not cancel a
server-side run.

## Read an existing result

Use `getBacktestResult(exchangeId, jobId)` for a run submitted by another client or an earlier process.
It is a one-time state read, not a poll.

```java
import com.qtsurfer.api.sdk.BacktestOutcome;

BacktestOutcome outcome = qts.getBacktestResult("binance", jobId);
if (outcome instanceof BacktestOutcome.Completed completed) {
    System.out.println(completed.results().getPnlTotal());
}
```

A failed or cancelled run is an outcome value here, not an exception. Unknown job ids still fail.

## Equity curves

For a plain backtest, select the stored curve representation when building the request. The SDK
passes `EquityCurveOptions` through to execution; the result carries the curve inline when the
strategy emits at least one trade.

```java
import com.qtsurfer.api.client.model.EquityCurveOptions;
import com.qtsurfer.api.client.model.EquityCurveOutMode;
import com.qtsurfer.api.client.model.EquityCurveResult;

ResultMap result = qts.executeBacktest(BacktestRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-04-13T00:00:00Z")
        .to("2026-04-14T00:00:00Z")
        .equityCurve(new EquityCurveOptions()
                .resample(500)
                .differential(true)
                .outMode(EquityCurveOutMode.SHORT))
        .build()).join();

EquityCurveResult curve = result.getEquityCurve();
```

Read the returned curve according to `curve.getMeta().getOutMode()`, not the requested option: the
platform may select a compact representation. `ARRAY` supplies `getPoints()`; `SHORT` supplies
parallel `getTimestamps()` and `getEquities()` lists. The complete shared contract — transforms,
differential decoding, metadata, and the meaning of equity — is in the API's [equity-curve
guide](https://www.qtsurfer.com/docs/developers/api/equity_curves).

Sweep rows retain curves only when requested. Configure retention with `EquityCurveRequest` and
read a retained trial with `getSweepRunEquityCurve`:

For a bounded, SDK-normalized curve, prefer `getBoundedSweepRunEquityCurve`. It always asks the
server for compact differential data, restores absolute points, defaults to 1,000 points and
allows at most 10,000. The platform may apply a lower plan-specific ceiling.

```java
BoundedEquityCurve curve = qts.getBoundedSweepRunEquityCurve(
        "binance", requestId, sweepId, runIx, null);
List<EquityCurvePoint> points = curve.points();
```

The raw method remains available below when callers explicitly need the generated API shape:

```java
import com.qtsurfer.api.client.model.EquityCurveRequest;

SweepRequest request = SweepRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-01-01T00:00:00Z")
        .to("2026-02-01T00:00:00Z")
        .param("rsi.period", ParamAxis.range(7, 28, 1))
        .objective(SweepObjective.SHARPE)
        .equityCurve(new EquityCurveRequest()
                .mode(EquityCurveRequest.ModeEnum.TOP_N)
                .n(5)
                .resample(500)
                .outMode(EquityCurveOutMode.SHORT))
        .build();

EquityCurveResult curve = qts.getSweepRunEquityCurve(
        "binance", sweep.requestId(), sweep.id(), runIx,
        EquityCurveOutMode.SHORT, 500, true);
```

Only retained rows have a curve pointer; requesting another trial returns `404`. Pass `null` for a
read-time transform argument to inherit the corresponding sweep default. The returned `meta`
describes the actual response and remains authoritative.

## Parameter sweeps

`sweep(request)` follows the same compile and prepare stages, then runs one trial per parameter
vector. A repeated preparation is safe because preparing the same window is idempotent.

```java
SweepRequest request = SweepRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-01-01T00:00:00Z")
        .to("2026-02-01T00:00:00Z")
        .param("rsiPeriod", ParamAxis.range(7, 28, 1))
        .param("useTrendFilter", ParamAxis.of(true, false))
        .objective(SweepObjective.SHARPE)
        .build();

Sweep sweep = qts.sweep(request).join();
ExecuteSweepResult results = sweep.await().join();
```

The default leaderboard is plateau-ranked: it favors robust neighbourhoods over isolated objective
spikes. Request `SweepRanking.RAW` for raw objective order. `SweepOrder.NATURAL` returns every
available row in deterministic `runIx` order; the ranked view may be capped and reports that via
`getTruncated()`.

`PARTIAL` is terminal: some shards failed and their rows are absent. `Sweep.cancel()` requests a
stop between vectors, preserves completed rows, and resolves `await()` with the cancelled result.

## Walk-forward and sensitivity

`WalkForwardSpec.of(folds, trainPercent)` re-optimizes each fold on its training window and scores
the winner out of sample. Its rows identify folds, not a parameter-grid position. Use
`sweep.getSensitivity()` to inspect marginal and pairwise objective movement; pairwise heatmaps can be
capped, signalled by `getHeatmapsTruncated()`.

## Errors

All SDK failures extend `QTSError` and asynchronous workflows expose them as the cause of a
`CompletionException`. Notable subclasses are `QTSStrategyCompileError`, `QTSPreparationError`,
`QTSExecutionError`, `QTSTimeoutError`, `QTSCanceledError`, and `QTSDownloadError`.

A strategy can end its own backtest or one sweep trial by detaching its source. That is a successful
completion with results for the data processed up to the detach. Use the job status to decide when
a workflow has finished. The processed count can be smaller than the planned size. Detaching does
not close positions or cancel commands.

## Attach after the start of prepared data

With `BacktestRequest.Builder.offset("1m")` the strategy starts on the first observation at
or after one minute from the beginning of prepared data. An ISO-8601 timestamp selects an
absolute attach time. `attachDelay("5s")` adds a delay to that time. The result reports the
effective epoch-millisecond `attachedAt` when the strategy attaches. Out-of-range offsets
are rejected or fail the run when the effective range becomes known.

For a sweep, configure `SweepRequest.Builder.offsets(List.of("1m", "2m"))` to run the same grid
at 2–16 distinct durations or timestamps. These are mutually exclusive with `offset` and
`walkForward`. The expanded grid counts every vector at each offset. The default leaderboard
ranks each vector at its weakest offset. Read one offset through
`sweep.getResults(null, null, "1m")` or `sweep.getSensitivity(null, "1m")`.

An execution emulator controls simulated fills. Supply it when comparing runs that must
apply the same fill assumptions and read the actual configuration on the result.
