# Live execution

Live methods are available on `QTSurfer` (caller-managed JWT) and API-key-authenticated
`AuthenticatedClient` (proactive refresh and retry-on-401). For a long-running process, prefer the
authenticated client; see [auth.md](auth.md) for setup and token ownership.

Live execution runs a compiled strategy continuously. It is separate from a backtest: start it deliberately, poll its state, and stop it when it is no longer wanted. See [account.md](account.md) before enabling retained signals on a high-volume run.

Requests whose hostname starts with `api` retry once using the same suffix with `2` appended to the
first label after a connection failure; each new request starts at the primary host, and HTTP
responses are not retried. API-returned direct storage URLs whose host starts with `storage` behave
the same way, preserving the signed path and query.

A first run of a compiled strategy starts in `SANDBOX`. A later run starts directly in `LIVE` with
the earlier gate verdict when a run of that same compilation was promoted and none of its runs was
stopped for exceeding resource limits. Recompiled strategies start in `SANDBOX` again. Set
`sandbox(true)` on `StartLiveRequest` to repeat the trial for an eligible compilation; this is
useful when debugging because recent WebSocket `history()` is retained only for sandbox signals.

The default sandbox trial is the shortest duration allowed by the account's plan. Set
`sandboxMinutes(60)` when starting a run to request a longer trial (5–1440 minutes); the value is a
minimum, so a run that has not received enough market data can remain in the sandbox longer. A value
below the plan's minimum is refused with `429`. The effective duration is returned as
`sandboxMinutes` on the start response and live-run reads.

## Start, inspect, and stop a run

Starting a run can return HTTP `409` when another run is already active or the compiled strategy is
incompatible with the current engine. `QTSError` exposes the status and server message; use that
message to distinguish the cases. For an incompatible compiled strategy, register its source again
and retry with the new strategy id. An active-run conflict requires resolving the existing run first.

Build `StartLiveRequest` with the live-run name, optional description, visibility, sources, parameter map, and relay choice. `strategyId` identifies the compiled strategy. Sources and parameters use the generated API models so their exact fields stay aligned with the OpenAPI contract. A run starts with one source or waits for its first attachment in `WAITING`. Add further sources on the same market feed after it starts. On a CEX `LiveSourceRequest`, `instruments` may be omitted: the platform then uses the instruments declared by the compiled QTScript strategy, or all instruments in the selected exchange/segment if that strategy declares none. An explicit non-empty list still selects the requested instruments; an empty or explicit `null` list is rejected. Each DEX source is one pool address; sources on one run must use the same chain and protocol.

```java
import com.qtsurfer.api.client.model.LiveSourceRequest;
import com.qtsurfer.api.client.model.LiveRunWithStream;
import com.qtsurfer.api.client.model.StartLiveRequest;
import java.util.List;

LiveSourceRequest source = new LiveSourceRequest().venueType(LiveSourceRequest.VenueTypeEnum.CEX)
        .exchange("binance").segment("spot").type(LiveSourceRequest.TypeEnum.TICKER)
        .instruments(List.of("ETH/USDT"));
StartLiveRequest request = new StartLiveRequest().sources(List.of(source))
        .name("ETH breakout").description("Monitored execution").relay(true).sandboxMinutes(60);
LiveRunWithStream run = qts.startLive(strategyId, request);
LiveRunWithStream current = qts.getLive(strategyId);
System.out.println(current.getRunId() + " " + current.getState());
qts.stopLive(strategyId);
```

### Attach or detach a source while the run stays live

Use `attachLiveSource` to start a waiting run or add another source without stopping an active run.
Sources attached at the same time must use the same market feed: the same exchange for CEX, or the
same chain and protocol for DEX. The optional `warmFrom` applies only to the new source. Reuse a
`ref` value when retrying an ambiguous request; the server returns the existing attachment instead
of creating another one. A repeated source is also idempotent.

```java
import com.qtsurfer.api.client.model.AttachLiveSourceRequest;
import com.qtsurfer.api.client.model.LiveAttachmentAccepted;
import com.qtsurfer.api.client.model.LiveSourceRequest;

LiveSourceRequest extra = new LiveSourceRequest()
        .venueType(LiveSourceRequest.VenueTypeEnum.CEX)
        .exchange("binance").segment("spot")
        .type(LiveSourceRequest.TypeEnum.TICKER)
        .instruments(List.of("BTC/USDT"));
LiveAttachmentAccepted accepted = qts.attachLiveSource(run.getRunId(),
        new AttachLiveSourceRequest().source(extra).warmFrom(120).ref("alert-8841"));
System.out.println(accepted.getAttachmentId() + " " + accepted.getState()
        + " effective at " + accepted.getEffectiveAtMs());
```

The `202` response means the request was accepted, not that the source is already attached. Read
`getLiveRun(runId).getAttachments()` and wait for `ATTACHED` or a terminal outcome. A DEX
attachment that the platform cannot follow ends `DETACHED` with `REFUSED` or `CAPACITY`.
A second pool for a pair already read by the strategy ends with `SAME_PAIR`, and the strategy's
`onDetach` receives `REFUSED`. Poll the attachment rather than inferring its outcome from the
run state.

Use `detachLiveSource(runId, attachmentId)` to remove a source. Its accepted response is usually
`DETACHING`; inspect the same attachment until it is `DETACHED`. Detaching the last source moves the
run back to `WAITING`, releases its strategy memory, and keeps paper accounts; open positions from
that source are reported as gaps. The strategy receives `onAttach(StrategyContext)` and
`onDetach(StrategyContext)` for source changes. These callbacks are not a substitute for polling
the attachment state.

`getLive(strategyId)` and `stopLive(strategyId)` address the one live run of a strategy. `stopLive` requests a stop; inspect the returned or subsequent `LiveRun.state` before assuming execution has ended.

An operation your plan does not include fails with HTTP `402` and is not retryable until the plan
changes. `QTSError.getPlanRequiredError()` exposes the typed error and `getUpgradeUrl()` returns the
plan-change page when the environment provides one. For missing capabilities, inspect
`Strategy.requires()` after compilation; a strategy that requires `indicators.pro` can be registered
on any plan, but validation, backtests, sweeps and live runs need a plan that includes it.

### Choose a supported source

Discover `venueType` (`cex` or `dex`), exchange id and `liveSegments` with `getExchanges()`. The
platform rejects unknown combinations or catalogue segments without live data with `400`; it
normalizes accepted source values to lower case. The server still accepts legacy `cx`/`dx` inputs,
but generated requests now use `CEX`/`DEX`. CEX selection can be omitted as above; set
`instruments(null)` on a generated request to omit its default empty array.

### Read one DEX pool

Find a pool with `getPools("robinhood", "uniswap-v3")`; its `id` is the pool address, while signals
name the pair using `symbol` and carry the contract in `instrument.id`. A DEX source requires
one instrument and `kline`. Use an EVM pool address or a case-sensitive Solana mint for
`exchange=solana` and `segment=pumpfun`. Check `getExchanges()` for available live segments.

```java
var pool = qts.getPools("robinhood", "uniswap-v3").get(0);
LiveSourceRequest dex = new LiveSourceRequest().venueType(LiveSourceRequest.VenueTypeEnum.DEX)
        .exchange("robinhood").segment("uniswap-v3").type(LiveSourceRequest.TypeEnum.KLINE)
        .instruments(List.of(pool.getId()));
LiveRunWithStream poolRun = qts.startLive(klineStrategyId,
        new StartLiveRequest().sources(List.of(dex)).warmFrom(0));
```

DEX delivers one candle per second, including flat candles during seconds without trades. Warmup
can only replay data the platform received; a pool nobody else follows may have no older data.
A run started with an invalid pool or unavailable pool-following capacity ends `FAILED`. If
the run instead started in `WAITING`, refusal of a later pool attachment leaves the run waiting.
A DEX source that stops delivering can detach with reason `NO_DATA`, releasing its place in the
plan. Read the attachment's reason for the outcome.

For an additional DEX source on the same chain and protocol, omit `warmFrom` or set it to
zero. `resolveInstrument(true)` resolves the pair at the first candle. Set it to `false` to use
a stand-in immediately. Read the attachment state and reason when an extra source is refused.
A strategy can detach its own source. Find its `DETACH` record only in REST history with
`type=system` and its attachment reason `STRATEGY` in the run.

### Configure warmup

Set `warmFrom(seconds)` on `StartLiveRequest` to replay market history before the first live
event. It accepts 0–3600 seconds; `0` disables warmup. Omit it to preserve the platform's automatic warmup. The effective value is available from
`LiveRunWithStream.getWarmFrom()` and `LiveRunDetail.getWarmFrom()`; it may be absent only for a run
created before this field existed. It cannot be changed by `updateLiveParams`: stop and start a new
run to use a different warmup.

```java
LiveRunWithStream run = qts.startLive(strategyId, new StartLiveRequest()
        .sources(List.of(source))
        .name("ETH breakout")
        .warmFrom(300));
System.out.println(run.getWarmFrom());
```

### Plain WebSocket stream

Set `stream(true)` when starting a run to receive a secret plain-WebSocket URL in
`LiveRunWithStream.streamUrl`. It emits one JSON signal per text frame from sandbox onward and
also enables retained-signal relay. Treat the URL as a credential: do not log it, include it in
issues, or expose it to untrusted callers. `getLive(strategyId)` returns it while the run is active.

```java
LiveRunWithStream run = qts.startLive(strategyId, new StartLiveRequest()
        .sources(List.of(source))
        .name("ETH breakout")
        .stream(true));
URI streamUrl = run.getStreamUrl();
```

Use `getLiveRun(runId)` to inspect one owned run by its canonical identity, including
`updatedAtMs` and current optional `stats`. `rotateLiveStream(runId)` replaces the stream URL;
`revokeLiveStream(runId)` permanently disables it. A revoked stream cannot be added back to an
existing run.

### Simulate fills with paper trading

Paper trading is opt-in. Add `paper` to the start request to simulate fills, balances, open
positions, and backtest-style KPIs. It never submits orders to an exchange. Without
the `paper` block, the paper read methods return `404`.

```java
StartLiveRequest request = new StartLiveRequest()
        .sources(List.of(source))
        .name("ETH paper run")
        .relay(true)
        .paper(new LivePaperConfig()
                .initialFunding(InitialFunding.of(1_000))
                .feeRate(0.001)
                .feeLeg(LivePaperConfig.FeeLegEnum.RECEIVED)
                .entryPct(20.0)
                .output(LivePaperConfig.OutputEnum.SEPARATE));
LiveRunWithStream paperRun = qts.startLive(strategyId, request);
LivePaper snapshot = qts.getLiveRunPaper(paperRun.getRunId());
snapshot.getAccounts().forEach(account -> System.out.printf(
        "%s equity=%s openPositions=%d%n",
        account.getCurrency(), account.getEquity(), account.getOpenPositions().size()));
```

`initialFunding` defaults to `100` per account; `feeRate` defaults to `0.001` and
sets both buy/sell rates unless overridden; `feeLeg` defaults to `RECEIVED` (`QUOTE` and `BASE` are
also accepted); `entryPct` defaults to the strategy setting or 10% of remaining free
balance; `output` defaults to `SEPARATE`; `accounts` defaults to `CURRENCY`, with one shared account
per quote currency. Use `InitialFunding.byCurrency(Map.of("USDT", 1_000, "BTC", 1))` to set
amounts independently. The snapshot reports instruments with missing quote funding in
`getUnfunded()`. Each account reports unrecoverable detached positions in
`getLostPositions()`. The previous request property `percentAmountToLock` is accepted on its
own for compatibility. Set `.accounts(LivePaperConfig.AccountsEnum.INSTRUMENT)` to isolate each named
instrument in its own account; wildcard instruments are not allowed in this mode. When `output` is
`MIX`, paper events are also written into retained signals. The snapshot includes position marks,
unrealised and total PnL when the current mark is known, and per-instrument realised results. See
the [API paper-trading guide](https://www.qtsurfer.com/docs/developers/api/live_paper) for economics,
account semantics, and signal event shapes.

The authenticated session exposes the same methods and retries once on `401`:

```java
LivePaper snapshot = authenticated.getLiveRunPaper(paperRun.getRunId());
```

### Read paper-equity history

`getLiveRunPaperEquity(runId, query)` reads a lifetime paper curve oldest first. With no options it
returns a complete curve, which may be compacted by the server; inspect `meta.outMode` to choose
between `points` and the parallel `timestamps`/`equities` arrays. `resample` and `differential` use
the shared equity-curve rules. Paging is opt-in with `limit` or `cursor`, cannot be combined with
`resample`, and defaults to 100 entries (maximum 1000). The continuation helper follows the opaque
link and preserves all its filters.

```java
LivePaperEquityQuery equityQuery = LivePaperEquityQuery.builder()
        .currency("USDT")
        .instrument("BTC/USDT")
        .measure(LivePaperEquityCurve.MeasureEnum.TOTAL_PNL)
        .sinceMs(startedAtMs)
        .limit(100)
        .build();
LivePaperEquityCurve equity = qts.getLiveRunPaperEquity(paperRun.getRunId(), equityQuery);
equity.getPoints().forEach(point -> System.out.println(point.getTimestamp() + " " + point.getEquity()));
qts.getNextLiveRunPaperEquity(paperRun.getRunId(), equity)
        .ifPresent(next -> next.getPoints().forEach(System.out::println));
```

Without `instrument`, the curve is one account's equity, already including marked open positions;
`currency` selects a quote-currency account and can be omitted only for a single account. With an
instrument in the default currency-account mode, the curve is that instrument's cumulative PnL:
`REALISED_PNL` (default) or `TOTAL_PNL` (realised plus marked unrealised PnL). In instrument-account
mode, selecting `instrument` reads that isolated account's equity curve instead; `measure` is not
applicable there. `sinceMs` is inclusive; a `cursor` takes precedence over it.

The same methods are available on `AuthenticatedClient`, where each request participates in
refresh-on-401. Paper routes follow the run's access rule: its owner, or any caller when visibility
is public.

## Visibility and parameters

`updateLive(runId, request)` changes mutable run metadata. Supply only the field to change: `visibility`, `name`, or `description`.

```java
qts.updateLive(run.getRunId(), new UpdateLiveRequest()
        .visibility(UpdateLiveRequest.VisibilityEnum.PUBLIC)
        .description("Visible during the US session"));
```

`updateLiveParams(runId, request)` changes strategy parameters without opening a WebSocket. Use `UpdateLiveParamsRequestBuilder` rather than the generated `UpdateLiveParamsRequest`, whose `params` field is untyped because strategy-property names are arbitrary.

```java
LiveParamsUpdateResult changed = qts.updateLiveParams(
        run.getRunId(), UpdateLiveParamsRequestBuilder.builder()
                .param("emaFast", 12)
                .param("emaSlow", 26)
                .param("stopLoss", 0.015));
System.out.println("Active parameter version: " + changed.getParamsVersion());
```

`param(name, value)` adds or replaces one parameter. Use `params(Map<String, ?>)` when the values already exist in a map. Parameter names must match the strategy's declared properties; the builder preserves each value's Java type for the API.

Use the generated-request overload only as an advanced escape hatch for a generated-client extension.

### Send a transient command

`sendLiveCommand(runId, request)` tells a running strategy something without restarting it. The
strategy must implement the engine's `CommandRequestHandler`, and the caller must own the run. A
command is an event, not a stored parameter: it is delivered to executions behind the run at the
same market position, but replicas started later do not receive it. Use parameter updates for state
that must survive restarts.

Build the request with `LiveCommandRequestBuilder` rather than constructing an untyped `Object`
properties field directly:

```java
LiveCommandResult accepted = qts.sendLiveCommand(run.getRunId(),
        LiveCommandRequestBuilder.builder()
                .command("rebalance")
                .property("targetWeight", 0.25)
                .property("reason", "risk threshold")
                .build());
System.out.println(accepted.getCommandId() + " effective at " + accepted.getEffectiveAtMs());
```

Use `properties(Map<String, ?>)` when values already exist in a map. The `202` response means the
command was accepted, not that the strategy has completed handling it. A `503` means it was not sent
and can be retried. There is no idempotency key, so an ambiguous network failure may have delivered
the command; avoid blind retries. The same methods are available on `AuthenticatedClient` and
participate in its refresh-on-401 flow.

## Discover public runs

`listLive(cursor, limit)` lists every run owned by the account, including sandbox and stopped runs.
`listPublicLive(cursor, limit)` lists only public runs. These are distinct catalogues. `cursor`
continues a previous page and `limit` bounds its size; pass `null` for either API default. Follow the
response next link rather than synthesising cursors.

```java
PublicLiveListResponse firstPage = qts.listPublicLive(null, 25);
firstPage.getRuns().forEach(item -> System.out.println(item.getRunId()));

LiveListResponse ownedRuns = qts.listLive(null, 25);
ownedRuns.getRuns().forEach(item -> System.out.println(item.getRunId() + " " + item.getState()));
```

## Real-time signals and parameter updates

For signals as they happen, use `connectLive(runId, options)` on either `QTSurfer` or
`AuthenticatedClient`. Start the run with `relay(true)`; this is separate from reading its retained
history. The connection mints a short-lived token via the configured REST client, subscribes to
`sig:<runId>`, and completes its future only after the subscription succeeds. An authenticated
session also refreshes its JWT when token minting returns `401`.

```java
import com.qtsurfer.api.client.model.LiveParamsUpdateResult;
import com.qtsurfer.api.client.model.LiveRun;
import com.qtsurfer.api.client.model.StartLiveRequest;
import com.qtsurfer.api.sdk.LiveConnection;
import com.qtsurfer.api.sdk.LiveConnectionOptions;
import com.qtsurfer.api.sdk.QTSurfer;
import com.qtsurfer.api.sdk.UpdateLiveParamsRequestBuilder;
import com.qtsurfer.api.sdk.auth.AuthenticatedClient;

AuthenticatedClient qts = QTSurfer.authenticate();
LiveRun run = qts.startLive(strategyId, new StartLiveRequest()
        .name("ETH breakout")
        .relay(true));

LiveConnectionOptions options = LiveConnectionOptions.builder(signal ->
        System.out.println(signal.getSignalId() + " " + signal.getKind()))
        .onError(error -> System.err.println("Live connection: " + error.getMessage()))
        .build();

try (LiveConnection connection = qts.connectLive(run.getRunId(), options).join()) {
    LiveParamsUpdateResult changed = connection.updateParams(
            UpdateLiveParamsRequestBuilder.builder().param("emaFastPeriod", 12)).join();
    System.out.println("Active parameter version: " + changed.getParamsVersion());
}
```

`updateParams` also accepts `Map<String, ?>` and the generated `UpdateLiveParamsRequest`. It uses
the owner-only `live.params` WebSocket RPC and returns the same typed result as the REST parameter
update. A rejected subscription fails the `connectLive` future; an RPC error fails the
`updateParams` future with `QTSError`. `onError` reports later transport, subscription, and decoding
problems. Close the connection (or call `disconnect()`) to stop reconnecting and release its threads.
Override the default staging endpoint with `options.url("wss://...")` when targeting another
deployment; its REST base URL must mint tokens accepted by that WebSocket server.

The Centrifugo Java client negotiates the `centrifuge-protobuf` WebSocket subprotocol. Signal and
RPC data inside those frames remain JSON and are converted to the generated Java models.

The Centrifugo client reconnects and renews connection tokens automatically. A reconnect can leave
a gap in the stream: use `connection.history()` for recent sandbox signals or `getLiveSignals` for
durable retained signals in either stage. Deduplicate by `signalId` when combining history with the
WebSocket stream. The subscription itself does not promise replay.

### Read recent sandbox signals over WebSocket

`connection.history()` requests up to 300 signals that the subscribed `sig:<runId>` channel still
holds, oldest first. Each publication has its original stream `offset`; the reply also supplies
an `epoch` and the newest channel offset. Subscribe first (as `connectLive` does), then read
history and deduplicate overlapping pushed signals by `signalId`.

```java
LiveSignalHistory first = connection.history().join();
first.publications().forEach(item ->
        System.out.println(item.offset() + " " + item.signal().getSignalId()));
LiveSignalHistory later = connection.history(300, first.position()).join();
```

Keep the position from an earlier history reply, plus the last signal offset you have, to read
only later signals after reconnecting. `history(0, null)` returns the current position without
signals. `first.position()` uses the last returned publication's offset, so partially read pages
do not skip held signals; for an empty reply it uses the newest channel offset. If error `112`
reports a lost epoch, retry without a position; signals older than the
channel now holds require REST `getLiveSignals`. Error `103` means the connection is not subscribed.
Recent sandbox signals are held for a limited time. Recover older or live-stage retained signals
through REST. A request limit does not determine server retention.

A REST or WebSocket parameter update on a `WAITING` run stores the values for its first source
and returns a null `getEffectiveAtMs()`. Use the parameter version and check for a timestamp
before doing time arithmetic.

## Conditional detail and run pages

`getLiveRun(runId)` always requests the full detail. Use the overload to save a response body
when you poll for changes. Preserve the HTTP ETag verbatim, including its quoting.

```java
var first = qts.getLiveRun(runId, null);
var current = qts.getLiveRun(runId, first.etag());
var run = current.notModified() ? first.run() : current.run();
```

Attachment details include notice data when a subscription notice created the attachment and the
sequence of state transitions. Owned run summaries can include names by instrument.

```java
var deliveries = qts.getLiveRunDeliveries(runId, "ATTACHED", null, 20);
var instruments = qts.getLiveRunInstruments(runId);
var trades = qts.getLiveRunTrades(runId, null, poolId, null, 20);
qts.getNextLiveRunTrades(runId, trades)
        .ifPresent(page -> page.getTrades().forEach(System.out::println));
```

The one-argument forms read the first page with API defaults. Deliveries accept comma-separated
statuses (default page size 20, maximum 100). Instruments show active sources first (default 50,
maximum 200). Trades are newest first (default 20, maximum 500). Filter trades by symbols or by IDs,
and pass null for both to read all. Each `getNextLiveRun…` method reads the next advertised page and
returns an empty optional when the API supplies no continuation.

## Retained signal history

`getLiveSignals(runId, query)` returns one `LiveSignalPage`. Retained history works with relay off.
All fields in `LiveSignalsQuery` are optional.

- `sinceMs` is an inclusive epoch-millisecond lower bound. A cursor takes precedence.
- `instrument` accepts a symbol, a wildcard, or comma-separated symbols. Use `instrumentId`
  for exact comma-separated pool or instrument IDs instead.
- `type` filters signal types, and `kind` filters exact signal kinds.
- `order` is `asc` by default. Choose `desc` for newest-first results without waiting.
- `limit` defaults to 20 and can be up to 500. A short or empty page may still have a continuation.

```java
var query = LiveSignalsQuery.builder().instrumentId(poolId).kind("BUY").order("desc").limit(100).build();
var page = qts.getLiveSignals(runId, query);
page.getSignals().forEach(signal -> System.out.println(signal.getSignalId()));
qts.getNextLiveSignals(runId, page)
        .ifPresent(next -> next.getSignals().forEach(System.out::println));
```

Use the continuation even when the page is empty. A running run with nothing to show may briefly
hold an ascending request. Pause between empty polling reads. `getAvailableSinceMs()` is null
when no signal has been retained. When a cursor expires, catch
`QTSLiveSignalCursorExpiredError`, clear the cursor, and resume with the returned
`getAvailableSinceMs()` when present. Deduplicate by `signalId` when combining this history
with real-time delivery.

## Run change notifications

Supply `onRunChange` to subscribe to the owner-only `run:<runId>` channel on the signal socket.
A change names the resources to refresh and carries no snapshot. Read the run for `run` and
`attachments`, and page its deliveries for `deliveries`. Additional change names can be ignored.
After every successful subscription, including reconnection, refresh through REST because
notifications have no history and may be missed. Dispatch blocking reads to your own executor.

```java
try (var connection = qts.connectLive(runId, LiveConnectionOptions.builder(signal -> {})
        .onRunChange(change -> executor.execute(() -> {
            if (change.changed().contains("deliveries")) qts.getLiveRunDeliveries(runId);
            if (change.changed().contains("run") || change.changed().contains("attachments")) {
                qts.getLiveRun(runId);
            }
        }))
        .onRunSubscribed(() -> executor.execute(() -> {
            qts.getLiveRun(runId);
            qts.getLiveRunDeliveries(runId);
        }))
        .build()).join()) {
    // Keep the connection open while the application follows the run.
}
```

## Paper snapshots and attachment recordings

Conditional paper methods return a `PaperSnapshot`. Send its ETag on your next read and reuse
the cached data when `notModified()` is true. Paper totals are separated by quote currency.

```java
var summary = qts.getLiveRunPaperSummary(runId, "24h,7d", null);
var refreshed = qts.getLiveRunPaperSummary(runId, "24h,7d", summary.etag());
var data = refreshed.notModified() ? summary.data() : refreshed.data();
var curves = qts.getLiveRunPaperEquityCurves(runId, List.of("BTC/USDT", "ETH/USDT"), null);
```

Use `getLiveRunPaperInstruments` for sorted instrument metrics and `getLiveRunPaperPnl` for
interval outcomes. Across runs, use `getLivePaperRunsSummary`, `getLivePaperAccounts`, and
`getLivePaperCurvesAcrossRuns`. Pass null for defaults, and use `PaperSnapshot.nextCursor` and
the query's `withCursor` to continue a paged response.

Use `getLiveAttachmentSignals` for both Lastra downloads of an attachment from a waiting run
started with signal recording. Retained recordings consume storage. `deleteLiveAttachmentSignals`
removes their files when you no longer need them.

## Feed diagnostics

`getLiveRun` and `getLive` include `feed` when the platform supplies it, with the
sources or subscriptions that feed the run, their free places and a warning for a
waiting run without a feed. An explicitly selected pool emulator defaults to
`nextClose` when the paper run omits `landing`.
