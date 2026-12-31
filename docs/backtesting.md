# Backtests and parameter sweeps

Examples assume an authenticated `QTSurfer qts`; see [auth.md](auth.md) for setup and token ownership.

## Backtest workflow

Managed-exchange preparation accepts the cadences included in the account's plan, and a request can
name one: see [Cadence](#cadence). DEX venues are not direct backtest sources: import history as a
dataset first, then use `exchangeId=user`.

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
and optional stage timeouts, and waits out a `429` (see [Rate limits while
polling](#rate-limits-while-polling)).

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

### Cadence

`cadence` is the width of the bars the data is prepared at, and so the width of the bars the
strategy reads, such as `"1m"`, `"15m"` or `"1h"`. Set it on `BacktestRequest` or `SweepRequest`, and
the SDK sends it with the prepare. A kline run reads bars of exactly that width.

```java
BacktestRequest request = BacktestRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-04-13T00:00:00Z")
        .to("2026-04-14T00:00:00Z")
        .cadence("15m")
        .build();

Strategy strategy = qts.compile(request).join();
Backtest job = strategy.executeBacktest(request).join();
String effective = job.cadence();           // "15m": what the prepare answered
ResultMap result = job.await().join();

Sweep sweep = qts.sweep(SweepRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-01-01T00:00:00Z")
        .to("2026-02-01T00:00:00Z")
        .param("rsiPeriod", ParamAxis.range(7, 28, 1))
        .cadence("1h")
        .build()).join();
String sweepCadence = sweep.getCadence();   // "1h"
```

- **Default.** Without `cadence` nothing is sent, and the platform prepares at a default that
  depends on the account: the finest cadence the plan includes for a managed exchange, and the
  dataset's own cadence for a user dataset (`exchangeId=user`). Two accounts that send the same
  request can therefore run at different cadences. See the API's
  [cadences by plan](https://www.qtsurfer.com/docs/developers/api/backtest_execute#cadences-by-plan)
  table.
- **The effective cadence is the one that counts.** It is the cadence the prepare answered, and the
  one the run reads. Read it from `Backtest.cadence()` or `Sweep.getCadence()` instead of assuming
  the default; it is `null` only when the platform did not report one. A handle exists only once
  the platform has accepted the run, so use the decomposed API above to read it:
  `executeBacktest(request)` on `QTSurfer` completes with a `ResultMap`, which does not carry it.
- **A named cadence is never replaced.** A managed exchange accepts the cadences its plan includes;
  another one fails the prepare with `402 PlanRequiredError`, which is not retryable (inspect
  `QTSError.getUpgradeUrl()` when provided), and a label the platform does not serve is `400`.
  The SDK does not check the label. A blank `cadence` is refused when the request is built.
- **User datasets.** The plan does not limit cadence there: an explicit cadence must be equal to the
  dataset's own or a coarser exact multiple of it, and a finer one is `400`.
- **Sweep groups.** `SweepGroupRequest` has no `cadence`: the platform prepares each of your
  datasets at its own cadence.
- It is part of the run. The same request at another cadence is another job or sweep.

### Rate limits while polling

An HTTP `429` while the SDK is polling (the prepare status, a backtest, a sweep or a sweep group)
does not end the run. The platform, or a gateway in front of it, asked for fewer requests, so the
SDK waits and reads again; the job itself has not changed. The status alone is enough to recognize
it: a response with no `Retry-After` and no JSON body is waited out the same way.

- **How long.** The `Retry-After` of the response, in whole seconds, and never less than the poll
  interval, so a `Retry-After: 0` gives the next regular poll. Any other value of the header, a date
  for instance, is ignored, and a value above one hour is cut to one hour. Without a usable
  `Retry-After` the wait is 1 s, then 2 s, 4 s, 8 s and 16 s, then 30 s while the `429`s go on; it
  starts again from 1 s after a read that is answered.
- **The timeout still bounds the stage.** The wait counts against the stage `timeout`. When the next
  wait does not fit in what is left of it, the stage fails at once with `QTSTimeoutError`, and the
  `429` is its cause (`getStatusCode()` is `429`). With no `timeout` the poll keeps waiting for as
  long as the `429`s go on, so set one when that bound matters.
- **Cancellation.** Interrupting the polling thread ends the wait and the stage with
  `QTSCanceledError`.
- **What is not waited out.** A `429` on a submission (prepare, execute, a sweep or a group) is the
  platform refusing new work, and it fails as it always has. So does a `429` whose JSON body says
  `retryable: false`, such as a limit of the account's plan: waiting would not clear it.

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

## Retained execution history

```java
var query = new BacktestHistoryQuery(BacktestKind.SWEEP, strategyId, 20, null);
var page = qts.getBacktests(query);
for (var run : page.getBacktests()) {
    System.out.println(run.getId() + " " + run.getStatus());
}
var next = query.next(page);
if (next.isPresent()) {
    var nextPage = qts.getBacktests(next.get());
}
```

Use `BacktestHistoryQuery.defaults()` to list all kinds and strategies. History only includes
your retained jobs and is ordered newest first. Each item's `_links.result.href` identifies
its result. `next` preserves your filters and extracts the server's opaque cursor.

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

## Notice data for the strategy

Live, a strategy can read `data` that a notice carries when it attaches. A backtest or a sweep has
no notice, so it takes the same text from its request. `attachContext` is a flat map of text to
text, and the strategy reads it in `onAttach` through `getData`, `hasData`, `getDataCount` and
`getDataKey`. Set it one entry at a time, or all at once, on `BacktestRequest` and `SweepRequest`:

```java
ResultMap result = qts.executeBacktest(BacktestRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-04-13T00:00:00Z")
        .to("2026-04-14T00:00:00Z")
        .attachContext("risk.score", "72")
        .attachContext("risk.band", "medium")
        .build()).join();

Map<String, String> given = result.getAttachContext(); // what the strategy was given, as sent

SweepRequest sweepRequest = SweepRequest.builder()
        .strategy(source)
        .exchangeId("binance")
        .instrument("BTC/USDT")
        .from("2026-01-01T00:00:00Z")
        .to("2026-02-01T00:00:00Z")
        .param("maxRisk", ParamAxis.range(40, 90, 10))
        .attachContext(Map.of("risk.score", "72"))
        .build();
```

- `attachContext(String key, String value)` adds or replaces one entry. `attachContext(Map)`
  replaces every entry set so far. A `null` key, value or map is rejected with
  `NullPointerException`. The request holds an immutable copy.
- The platform sets the limits, and the SDK does not check them: up to 32 entries, each key lower
  case, starting with a letter and made of letters, digits and `_` with parts separated by `.`
  (`risk.score`), at most 64 characters, and each value a string of 1 to 256 characters with no
  control characters. A number is sent as text (`"72"`). A map outside the limits fails the submit
  with a `QTSError` for HTTP `400` and the platform's message, and nothing is created.
- No entries is the same as never calling it: nothing is sent, the run is the one the request
  would be without the field, and the result has no `attachContext` (`null`).
- It is part of the run. The same request with another `attachContext` is another job or sweep,
  and the same entries in another order are the same one.
- A sweep takes one map for the whole sweep: every vector reads the same data, and so does every
  offset and every fold. It cannot be an axis. To compare two scores, submit two sweeps.
- The echo is on `ResultMap.getAttachContext()` for a backtest, and on
  `sweep.getAccepted().getAttachContext()` and `ExecuteSweepResult.getAttachContext()` for a sweep.
- A sweep over several datasets does not take it: `SweepGroupRequest` has no such setting.

Every result also says what produced it in `getRunInfo()`: the same block on a backtest result,
on every view of a sweep result, and on a group result. A field that does not apply is `null`.

## Sweeps over several datasets

`executeSweepGroup(request)` runs one parameter sweep over several of your own datasets and ranks
each parameter vector by how it did across all of them, not on one. Each dataset gets an ordinary
sweep with the same grid, the same seed and the same `baseConfig`, over the whole span of its
current version. Name the datasets with a collection, optionally less some of its datasets, or
with the datasets themselves:

```java
SweepGroupRequest request = SweepGroupRequest.builder()
        .strategy(source)
        .collectionId("dc_3f9a1c2e7b0d4a5f")
        .excludeDatasetIds(List.of("ds_c41d07ab9e5f2638"))
        .param("rsiPeriod", ParamAxis.range(7, 28, 1))
        .param("useTrendFilter", ParamAxis.of(true, false))
        .objective(SweepObjective.SHARPE)
        .seed(487221L)
        .build();

SweepGroup group = qts.executeSweepGroup(request, SweepGroupOptions.builder()
        .rank(SweepGroupRank.PROFIT_RATIO)
        .onProgress(event -> System.out.println(event.stage() + " " + event.percent()))
        .build()).join();

// What acceptance already answers, before any run has finished.
ExecuteSweepGroupAccepted accepted = group.getAccepted();
System.out.println(group.getId() + ": " + accepted.getTotalRuns() + " runs over "
        + accepted.getDatasets().size() + " datasets, seed " + accepted.getSeed()
        + (accepted.getQueued() ? "" : ", an identical group already existed"));

ExecuteSweepGroupResult result = group.await().join();
if (result.getStatus() == ExecuteSweepGroupResult.StatusEnum.PARTIAL) {
    result.getFailed().forEach(failed ->
            System.out.println(failed.getDatasetId() + " did not complete: " + failed.getReason()));
}
for (SweepGroupVector vector : result.getLeaderboard()) {
    System.out.println(vector.getRank() + " " + vector.getParams()
            + " entries=" + vector.getEntries() + "/" + vector.getDatasets()
            + " winRate=" + vector.getWinRate()
            + " profitRatio=" + vector.getProfitRatio()
            + " total=" + vector.getTotalPnlPct());
}

// The same vectors in another order: a read, not a new run.
ExecuteSweepGroupResult byTotal = group.getResult(SweepGroupRank.TOTAL);

// Stop it. await() then resolves with the datasets that had already finished.
boolean asked = group.cancel();
```

A list of datasets is named the same way, with at least two: `.datasetIds(List.of("ds_a", "ds_b"))`.
Exactly one of `collectionId` and `datasetIds` is set; the request refuses both, neither, a
`datasetIds` with fewer than two datasets, and `excludeDatasetIds` without `collectionId`, before
anything is sent.

### Request

| Builder method | Meaning and default |
| --- | --- |
| `strategy` | Required. Strategy source, compiled once and reused by every trial of every dataset. |
| `collectionId` | Run the datasets of this collection that have not been deleted. Mutually exclusive with `datasetIds`. An unknown collection, or one that is not yours, is `404`. |
| `excludeDatasetIds` | Datasets of the collection to leave out. Only with `collectionId`. Default none. An id that is not in the collection is `400`, so a typo is not taken for an exclusion. |
| `datasetIds` | The datasets to run, at least two. Mutually exclusive with `collectionId`. |
| `param`, `params` | The grid: one axis per strategy property, the same for every dataset. At least one. |
| `sampler`, `samples` | How the grid becomes the vectors run. Default: the platform's default, the full cross product. `samples` is how many vectors `RANDOM` and `LHS` draw and is ignored by `GRID`. |
| `seed` | Reproducibility seed, shared by every dataset. Default: the platform generates one, so each submit is a new group. Send the seed in `group.getAccepted().getSeed()` to repeat a group. |
| `objective` | The metric each dataset's own sweep optimizes. Default: the platform's. It does not order the group leaderboard; `SweepGroupRank` does. |
| `equityCurve` | Which trials keep curves in each dataset's sweep. Default: the platform's. |
| `baseConfig` | Execution settings shared by every trial of every dataset, the execution emulator included. Default: the platform's. |
| `type` | `DataSourceType.TICKER` by default, or `KLINE`. A kline group needs every dataset to hold candles; a ticker group takes either. The type applies to the submit, the polls, the reads and the cancel. |
| `offsets` | Run every vector at each of 2 to 16 attach offsets on every dataset. Mutually exclusive with `offset`. |
| `offset`, `attachDelay` | Attach late, as for a single sweep. The same offset or timestamp applies to every dataset, and an attach outside the data of any dataset is `400`. `attachDelay` defaults to zero. |

A group has no `exchangeId`, `instrument`, `from` or `to`: its data is your datasets, each over its
whole current version. It does not take `walkForward` or `attachContext`; the platform
answers `400`, and the request has no setting for them. Submit a `SweepRequest` of one dataset for
those. `minTradeFloor` and `shards` are left to the platform and are not exposed.

Use `qts.validateSweepGroup(request).join()` to check the resolved datasets, grid size, total
runs and any out-of-range dataset/offset pairs before submitting. Validation compiles the strategy
and queues no runs. For quote-currency funding, pass
`new SweepBaseConfig().initialFunding(InitialFunding.byCurrency(Map.of("USDT", 1_000, "BTC", 1)))`
to `baseConfig`. Use `InitialFunding.of(1_000)` for a single amount. Read resolved funding from
each dataset on the group response when currencies differ. Set entry size with
`SweepBaseConfig.entryPct(double)`.

### Options

| `SweepGroupOptions` builder method | Meaning and default |
| --- | --- |
| `rank` | Order of the leaderboard `await()` resolves with: `WIN_RATE`, `PROFIT_RATIO` or `TOTAL`. Default: the platform's order, `WIN_RATE`; no `rank` parameter is sent. The result's `getRank()` says the order it is in. |
| `rankMetrics` | Comma-separated ranking metrics, most important first, such as `totalPnlPct,winRate`. Set this or `rank`. |
| `pollInterval`, `maxPollInterval` | Exponential backoff between reads. Default 2 seconds, growing to 15 seconds. |
| `timeout` | Bound on the SDK's wait for the group to end. Default none. |
| `onProgress` | Called on each stage change and after each poll with a `SweepGroupProgressEvent`. |

A group has two stages, `COMPILING` and `EXECUTING`. It has no prepare stage: the platform prepares
each dataset itself once it accepts the submit, so a progress event never reports `PREPARING`. The
event's `percent` is runs finished out of the runs of the whole group; `snapshot` carries the
platform's counts, in datasets and in runs, which are not interchangeable.

### Ranking

- `WIN_RATE` (the default): `winRate`, then `profitRatio`, then `totalPnlPct`, each descending.
- `PROFIT_RATIO`: `profitRatio`, then `winRate`, then `totalPnlPct`.
- `TOTAL`: `totalPnlPct`, then `winRate`, then `profitRatio`.

In every order a vector with at least one entry comes before one with none, a vector that aborted
on any dataset comes after all the others, and `gridIx` ascending settles a tie. A `profitRatio`
that is absent because no entry lost counts as the highest value.

### Reading the leaderboard

Use `group.getResult("totalPnlPct,winRate", "90m")` to re-read a multi-offset group at a
single offset. Pass `null` for the offset to read all offsets. In that view, group cells represent
dataset–offset pairs and report their offset. For a single-dataset sweep, set
`SweepOptions.builder().rank("winRate,totalPnlPct")` or call
`sweep.getResults(null, null, null, "winRate,totalPnlPct")` to order the robust results across
offsets. The returned sweep rows include the metrics in `acrossOffsets`.

- `entries` is the number of datasets where the vector closed at least one trade and did not
  abort. A position still open when the data ends is not counted. `wins` is the number of entries
  whose `pnlPct` is above zero.
- `winRate` is `wins / entries`, the share of datasets where the vector gained, not the share of
  trades that won. It is absent (`null`) when `entries` is `0`.
- `profitRatio` is the sum of the gains over the absolute value of the sum of the losses across the
  entries. It is absent (`null`) when no entry lost, because there is nothing to divide by, and then
  the vector ranks as the best. It is also absent when `entries` is `0`. Read `getEntries()` to tell
  the two apart.
- Every `byDataset` cell carries `entered`. With `entered` false the cell's `pnlPct` and `pnl` are
  not a gain or a loss of the vector: it did not trade on that dataset, or its run aborted.
- `totalPnlPct` and every ratio are built from `pnlPct`, never from `pnl`: a collection mixes
  instruments, and only a percentage adds up across them. Read `pnl` one dataset at a time.
- The default view is capped. When `getTruncated()` is `true` the leaderboard holds fewer vectors
  than `getLeaderboardSize()`.

### Statuses and the end of the wait

| `getStatus()` | Meaning | `await()` and `getState()` |
| --- | --- | --- |
| `RUNNING` | At least one dataset's sweep has not ended. The leaderboard counts only the datasets that have, so it is partial and its order can change. | The only status the poll keeps waiting on. State `EXECUTING`. |
| `COMPLETED` | Every dataset's sweep completed. | Resolves. State `COMPLETED`. |
| `PARTIAL` | Every dataset's sweep has ended and at least one did not complete. `getFailed()` names each with its reason, and the leaderboard still counts what they produced. | Terminal: resolves normally, it is not an error. State `COMPLETED`. |
| `CANCELLED` | The group was cancelled. The platform reports it at once, so there is no wait for runs to drain. The datasets that had finished stay in the leaderboard. | Terminal: resolves normally with that leaderboard. State `CANCELED`. |

`await()` completes exceptionally only for a transport failure, an HTTP error or the `timeout`.
Read `getStatus()` to tell the three terminal statuses apart.

A group counts as one of your running executions, however many datasets it holds, until a read
shows that it ended or it is cancelled. Let the poll run to its end, or call `cancel()`, rather
than abandoning the handle. `cancel()` is best effort and returns `true` when it asked the
platform to stop; it does not raise if the platform cannot be reached, and the poll then keeps
reading until the group ends. A `timeout` bounds the SDK's wait only: `await()` fails with
`QTSTimeoutError` and the handle becomes `FAILED`, while the group keeps running on the platform.
`group.getResult()` still reads it.

### Errors

A rejected submit fails the returned future with `QTSExecutionError` and the platform's message:
`400` for an invalid selection, grid, attach or dataset, or a group over the platform's limits for
one; `404` for an unknown collection or one that is not yours; `402` and `409` as for a single
sweep (a plan that does not allow it; a compiled strategy incompatible with the current engine,
which you compile again and resubmit); and `429` when sweep capacity or your concurrency limit is
reached. `group.getResult(...)` is a read: its failure is a plain `QTSError` and never fails the
group.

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

## Validate a sweep before submitting it

Pass the same `SweepRequest` and `SweepOptions` to `validateSweep` as to `sweep`.
The SDK compiles and prepares the input, then returns the grid size, projected runs,
shards and every out-of-range offset. Validation does not queue a sweep. Submission
checks remaining capacity separately. `QTSError.getField()` exposes a rejected field's
path when the platform provides one. A sweep that has already ended keeps its
original status when cancelled. Read the terminal result for the outcome counts.

Both request builders accept numbers and booleans in `attachContext`. The library
normalizes them to the text read by the strategy. Keys retain their original case.
Use strings when leading or trailing characters or decimal precision are meaningful.
`storeSignals` has no effect on a sweep. Select `topN` or `topPct` to retain equity curves.
