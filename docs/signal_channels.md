# Signal channels

The generated SignalChannelsApi handles publishing channels and notices, public discovery, offers,
codes, subscriptions, and delivery inspection. The SDK live signal history and WebSocket
subscriptions read events produced by a live run.

Keep webhook URLs and newly minted codes secret. A delayed delivery omits the notice source and
data until its due time. See the [Signal channels API guide](https://www.qtsurfer.com/docs/developers/api/signals)
for publisher and subscriber workflows.

A notice ref is idempotent on its channel only until its `expiresAtMs`. Retrying after expiry
creates a fresh notice. Redeeming a code for a channel already subscribed to returns
`ALREADY_SUBSCRIBED` without consuming the code. Renew an expired subscription with a code for
the same offer. For a live run's delivery history across its subscriptions, use
`getLiveRunDeliveries` and its continuation helper.


For generated notice publishing, wrap a text, number or boolean with `NoticeDataValue`.
Use `new NoticeDataValue("v2")`, `new NoticeDataValue(BigDecimal.valueOf(72))` or
`new NoticeDataValue(true)`. The platform preserves key case and returns every value as
text. Use text when the exact representation matters, for example `"72.0"`.
