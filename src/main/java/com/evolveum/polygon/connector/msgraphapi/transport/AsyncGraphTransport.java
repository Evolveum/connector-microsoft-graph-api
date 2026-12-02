package com.evolveum.polygon.connector.msgraphapi.transport;

import com.evolveum.polygon.connector.msgraphapi.MSGraphConfiguration;
import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleRequestProducer;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.config.TlsConfig;
import org.apache.hc.client5.http.impl.async.CloseableHttpAsyncClient;
import org.apache.hc.client5.http.impl.async.HttpAsyncClients;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManager;
import org.apache.hc.client5.http.impl.nio.PoolingAsyncClientConnectionManagerBuilder;
import org.apache.hc.client5.http.ssl.ClientTlsStrategyBuilder;
import org.apache.hc.core5.http.HttpHost;
import org.apache.hc.core5.http.ProtocolVersion;
import org.apache.hc.core5.http.nio.ssl.TlsStrategy;
import org.apache.hc.core5.http2.HttpVersionPolicy;
import org.apache.hc.core5.net.URIAuthority;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.identityconnectors.common.logging.Log;

import javax.net.ssl.SSLContext;

/** Lifecycle-owned asynchronous Microsoft Graph transport. */
public final class AsyncGraphTransport implements AutoCloseable {

    private static final Log LOG = Log.getLog(AsyncGraphTransport.class);
    private final PoolingAsyncClientConnectionManager connectionManager;
    private final CloseableHttpAsyncClient client;
    private final HttpVersionPolicy versionPolicy;
    private final int connectionRequestTimeoutMillis;
    private final int responseTimeoutMillis;
    private final int maximumResponseBodyBytes;
    private final TransportRetryPolicy retryPolicy;
    private final AsyncRequestAdmissionController admissionController;
    private final AtomicBoolean closed = new AtomicBoolean();

    public AsyncGraphTransport(MSGraphConfiguration configuration, SSLContext sslContext) {
        this.versionPolicy = configuration.isHttp2AutoEnabled()
                ? HttpVersionPolicy.NEGOTIATE : HttpVersionPolicy.FORCE_HTTP_1;
        this.connectionRequestTimeoutMillis = configuration.getConnectionRequestTimeoutMillis();
        this.responseTimeoutMillis = configuration.getResponseTimeoutMillis();
        this.maximumResponseBodyBytes = configuration.getMaxResponseBodyBytes();
        this.retryPolicy = new TransportRetryPolicy(configuration.getThrottlingRetryCount(),
                configuration.getThrottlingRetryWait());
        this.admissionController = new AsyncRequestAdmissionController(
                configuration.getMaxAsyncConcurrentRequests(),
                configuration.getMaxAsyncConcurrentRequestsPerRoute(),
                configuration.getMaxAsyncPendingRequests());
        ClientTlsStrategyBuilder tlsStrategyBuilder = ClientTlsStrategyBuilder.create()
                .setSslContext(sslContext == null ? systemContext() : sslContext);
        TlsStrategy tlsStrategy = tlsStrategyBuilder.buildAsync();
        connectionManager = PoolingAsyncClientConnectionManagerBuilder.create()
                .setTlsStrategy(tlsStrategy)
                .setMaxConnTotal(configuration.getMaxHttpConnections())
                .setMaxConnPerRoute(configuration.getMaxHttpConnectionsPerRoute())
                .setConnectionTimeToLive(
                        TimeValue.ofMilliseconds(configuration.getConnectionTimeToLiveMillis()))
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofMilliseconds(configuration.getConnectTimeoutMillis()))
                        .setValidateAfterInactivity(TimeValue.ofMilliseconds(
                                configuration.getValidateAfterInactivityMillis()))
                        .build())
                .setDefaultTlsConfig(TlsConfig.custom().setVersionPolicy(versionPolicy).build())
                .build();
        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(Timeout.ofMilliseconds(configuration.getConnectTimeoutMillis()))
                .setConnectionRequestTimeout(
                        Timeout.ofMilliseconds(configuration.getConnectionRequestTimeoutMillis()))
                .setResponseTimeout(Timeout.ofMilliseconds(configuration.getResponseTimeoutMillis()))
                .setConnectionKeepAlive(
                        TimeValue.ofMilliseconds(configuration.getFallbackKeepAliveMillis()))
                .setProtocolUpgradeEnabled(false)
                .setRedirectsEnabled(false)
                .build();
        org.apache.hc.client5.http.impl.async.HttpAsyncClientBuilder builder = HttpAsyncClients.custom()
                .setVersionPolicy(versionPolicy)
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(requestConfig)
                .disableRedirectHandling()
                .disableAutomaticRetries()
                .evictExpiredConnections()
                .evictIdleConnections(
                        TimeValue.ofMilliseconds(configuration.getIdleConnectionEvictionMillis()));
        if (configuration.hasProxy()) {
            builder.setProxy(new HttpHost(configuration.getProxyAddress().getHostString(),
                    configuration.getProxyAddress().getPort()));
        }
        client = builder.build();
        client.start();
    }

    public HttpVersionPolicy getVersionPolicy() { return versionPolicy; }

    public ConnectorResponseResult execute(SimpleHttpRequest request)
            throws InterruptedException, ExecutionException, TimeoutException {
        return execute(request, true);
    }

    public ConnectorResponseResult executeWithoutRetries(SimpleHttpRequest request)
            throws InterruptedException, ExecutionException, TimeoutException {
        return execute(request, false);
    }

    private ConnectorResponseResult execute(SimpleHttpRequest request, boolean retriesAllowed)
            throws InterruptedException, ExecutionException, TimeoutException {
        if (closed.get()) {
            throw new IllegalStateException("Microsoft Graph transport is closed.");
        }
        int retries = 0;
        boolean retryEligible = retriesAllowed
                && retryPolicy.isRetryEligibleMethod(request.getMethod());
        while (true) {
            ConnectorResponseResult result;
            try {
                result = executeOnce(request);
            } catch (ExecutionException e) {
                if (!retryEligible || !retryPolicy.isRetryableFailure(e.getCause())
                        || !retryPolicy.canRetry(retries)) {
                    throw e;
                }
                retries++;
                pause(retryPolicy.delayMillis(retries));
                continue;
            } catch (CancellationException e) {
                throw e;
            }
            if (LOG.isOk()) {
                LOG.ok(protocolDiagnostic(versionPolicy, result.getProtocolVersion()));
            }
            if (!retryEligible || !retryPolicy.isRetryableStatus(result.getStatusCode())
                    || !retryPolicy.canRetry(retries)) {
                return result;
            }
            retries++;
            pause(retryPolicy.delayMillis(retries, result));
        }
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        admissionController.close();
        IOException closeFailure = null;
        try {
            client.close();
        } catch (IOException e) {
            closeFailure = e;
        }
        try {
            connectionManager.close();
        } catch (RuntimeException e) {
            if (closeFailure == null) {
                throw new IllegalStateException(
                        "Failed to close Microsoft Graph connection manager.", e);
            } else {
                closeFailure.addSuppressed(e);
            }
        }
        if (closeFailure != null) {
            throw new IllegalStateException("Failed to close Microsoft Graph transport.", closeFailure);
        }
    }

    private static SSLContext systemContext() {
        try { return SSLContext.getDefault(); }
        catch (Exception e) { throw new IllegalStateException("Cannot initialize TLS context.", e); }
    }

    static String protocolDiagnostic(HttpVersionPolicy requestedPolicy,
            ProtocolVersion protocolVersion) {
        return "Requested HTTP policy: " + requestedPolicy
                + "; negotiated HTTP protocol: "
                + (protocolVersion == null ? "unknown" : protocolVersion.toString());
    }

    private ConnectorResponseResult executeOnce(SimpleHttpRequest request)
            throws InterruptedException, ExecutionException, TimeoutException {
        Future<ConnectorResponseResult> future = null;
        try (AsyncRequestAdmissionController.Admission ignored =
                admissionController.acquire(routeKey(request), connectionRequestTimeoutMillis)) {
            future = client.execute(SimpleRequestProducer.create(request),
                    new BoundedResponseConsumer(maximumResponseBodyBytes), null);
            return future.get(responseTimeoutMillis, TimeUnit.MILLISECONDS);
        } catch (TimeoutException | InterruptedException | CancellationException e) {
            if (future != null) {
                future.cancel(true);
            }
            throw e;
        } catch (RejectedExecutionException e) {
            throw new ExecutionException(e);
        }
    }

    private static String routeKey(SimpleHttpRequest request) {
        URIAuthority authority = request.getAuthority();
        String host = authority == null ? "" : authority.getHostName().toLowerCase(Locale.ROOT);
        int port = authority == null ? -1 : authority.getPort();
        return String.valueOf(request.getScheme()).toLowerCase(Locale.ROOT)
                + "://" + host + ":" + port;
    }

    private static void pause(long delayMillis) throws InterruptedException {
        if (delayMillis > 0) {
            Thread.sleep(delayMillis);
        }
    }
}
