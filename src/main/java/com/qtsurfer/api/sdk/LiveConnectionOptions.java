package com.qtsurfer.api.sdk;

import com.qtsurfer.api.client.model.LiveSignal;

import java.net.URI;
import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;

/** Configuration and callbacks for one live-run WebSocket subscription. */
public final class LiveConnectionOptions {
    public static final URI DEFAULT_URL = URI.create("wss://rt.qtsurfer.net/connection/websocket");

    private final URI url;
    private final Duration connectTimeout;
    private final Consumer<LiveSignal> onSignal;
    private final Consumer<Throwable> onError;
    private final Consumer<LiveRunChange> onRunChange;
    private final Runnable onRunSubscribed;

    private LiveConnectionOptions(Builder builder) {
        url = builder.url;
        connectTimeout = builder.connectTimeout;
        onSignal = builder.onSignal;
        onError = builder.onError;
        onRunChange = builder.onRunChange;
        onRunSubscribed = builder.onRunSubscribed;
    }

    public URI url() { return url; }
    public Duration connectTimeout() { return connectTimeout; }
    public Consumer<LiveSignal> onSignal() { return onSignal; }
    public Consumer<Throwable> onError() { return onError; }

    /** Return the optional callback for owner-only run changes. */
    public Consumer<LiveRunChange> onRunChange() { return onRunChange; }

    /** Return the optional callback for the initial and subsequent run subscriptions. */
    public Runnable onRunSubscribed() { return onRunSubscribed; }

    /** Start configuring a subscription; the signal callback is required. */
    public static Builder builder(Consumer<LiveSignal> onSignal) {
        return new Builder(onSignal);
    }

    public static final class Builder {
        private URI url = DEFAULT_URL;
        private Duration connectTimeout = Duration.ofSeconds(20);
        private final Consumer<LiveSignal> onSignal;
        private Consumer<Throwable> onError;
        private Consumer<LiveRunChange> onRunChange;
        private Runnable onRunSubscribed;

        private Builder(Consumer<LiveSignal> onSignal) {
            this.onSignal = Objects.requireNonNull(onSignal, "onSignal");
        }

        /** Override the staging WebSocket endpoint. */
        public Builder url(URI url) {
            this.url = Objects.requireNonNull(url, "url");
            return this;
        }

        public Builder url(String url) { return url(URI.create(url)); }

        /** Limit the initial connect-and-subscribe wait. */
        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = Objects.requireNonNull(connectTimeout, "connectTimeout");
            return this;
        }

        /** Receive transport, subscription, and signal-decoding errors after connection. */
        public Builder onError(Consumer<Throwable> onError) {
            this.onError = Objects.requireNonNull(onError, "onError");
            return this;
        }

        /** Subscribe to owner-only run change notifications in addition to signals. */
        public Builder onRunChange(Consumer<LiveRunChange> onRunChange) {
            this.onRunChange = Objects.requireNonNull(onRunChange, "onRunChange");
            return this;
        }

        /** Perform a REST refresh after every subscription to the run change channel. */
        public Builder onRunSubscribed(Runnable onRunSubscribed) {
            this.onRunSubscribed = Objects.requireNonNull(onRunSubscribed, "onRunSubscribed");
            return this;
        }

        public LiveConnectionOptions build() {
            String scheme = url.getScheme();
            if (!"ws".equals(scheme) && !"wss".equals(scheme)) {
                throw new IllegalArgumentException("Live connection URL must use ws or wss");
            }
            if (connectTimeout.isNegative() || connectTimeout.isZero()) {
                throw new IllegalArgumentException("connectTimeout must be positive");
            }
            return new LiveConnectionOptions(this);
        }
    }
}
