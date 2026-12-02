package com.evolveum.polygon.connector.msgraphapi.transport;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.InetSocketAddress;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import javax.net.ssl.SSLHandshakeException;

import com.evolveum.polygon.connector.msgraphapi.MSGraphConfiguration;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.core5.http.ConnectionClosedException;
import org.apache.hc.core5.http.HttpVersion;
import org.apache.hc.core5.http.NoHttpResponseException;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class AsyncGraphTransportRetryTest {

    public void retriesGetAndHeadButNeverWrites() throws Exception {
        try (SequenceServer server = new SequenceServer(503, 200);
                AsyncGraphTransport transport = transport(2)) {
            ConnectorResponseResult result = transport.execute(SimpleRequestBuilder.get(server.url()).build());
            Assert.assertEquals(result.getStatusCode(), 200);
            Assert.assertEquals(server.requestCount(), 2);
        }

        try (SequenceServer server = new SequenceServer(503, 200);
                AsyncGraphTransport transport = transport(2)) {
            ConnectorResponseResult result = transport.execute(SimpleRequestBuilder.head(server.url()).build());
            Assert.assertEquals(result.getStatusCode(), 200);
            Assert.assertEquals(server.requestCount(), 2);
        }

        assertWriteIsNotRetried("POST");
        assertWriteIsNotRetried("PUT");
        assertWriteIsNotRetried("PATCH");
        assertWriteIsNotRetried("DELETE");
    }

    public void retryBudgetIsBounded() throws Exception {
        try (SequenceServer server = new SequenceServer(503, 503, 503, 200);
                AsyncGraphTransport transport = transport(2)) {
            ConnectorResponseResult result = transport.execute(SimpleRequestBuilder.get(server.url()).build());

            Assert.assertEquals(result.getStatusCode(), 503);
            Assert.assertEquals(server.requestCount(), 3);
        }
    }

    public void retryPolicyUsesBoundedJitterAndRetryAfter() {
        TransportRetryPolicy policy = new TransportRetryPolicy(3, "10");
        Assert.assertTrue(policy.isRetryEligibleMethod("GET"));
        Assert.assertTrue(policy.isRetryEligibleMethod("head"));
        Assert.assertFalse(policy.isRetryEligibleMethod("POST"));
        Assert.assertTrue(policy.isRetryableStatus(500));
        Assert.assertTrue(policy.isRetryableStatus(502));
        Assert.assertTrue(policy.isRetryableStatus(503));
        Assert.assertTrue(policy.isRetryableStatus(504));
        Assert.assertFalse(policy.isRetryableStatus(401));
        Assert.assertFalse(policy.isRetryableStatus(429));
        Assert.assertFalse(policy.isRetryableStatus(501));
        Assert.assertEquals(policy.exponentialDelayMillis(1, 0.5), 125);
        Assert.assertEquals(policy.exponentialDelayMillis(2, 1.0), 500);

        ConnectorResponseResult response = new ConnectorResponseResult(503,
                new org.apache.hc.core5.http.Header[] {
                        new org.apache.hc.core5.http.message.BasicHeader("Retry-After", "20")
                }, new byte[0], HttpVersion.HTTP_1_1);
        Assert.assertEquals(policy.delayMillis(1, response), 10_000);
    }

    public void retryPolicyExcludesTimeoutCancellationAndInterruptionFailures() {
        TransportRetryPolicy policy = new TransportRetryPolicy(3, "10");

        Assert.assertTrue(policy.isRetryableFailure(new NoHttpResponseException("no response")));
        Assert.assertTrue(policy.isRetryableFailure(new IOException("connection reset")));
        Assert.assertFalse(policy.isRetryableFailure(new SocketTimeoutException("socket timeout")));
        Assert.assertFalse(policy.isRetryableFailure(new InterruptedIOException("interrupted I/O")));
        Assert.assertFalse(policy.isRetryableFailure(new CancellationException("cancelled")));
        Assert.assertFalse(policy.isRetryableFailure(new TimeoutException("timed out")));
        Assert.assertFalse(policy.isRetryableFailure(new UnknownHostException("unknown host")));
        Assert.assertFalse(policy.isRetryableFailure(new ConnectException("connect failed")));
        Assert.assertFalse(policy.isRetryableFailure(new NoRouteToHostException("no route")));
        Assert.assertFalse(policy.isRetryableFailure(new SSLHandshakeException("TLS failed")));
        Assert.assertFalse(policy.isRetryableFailure(new ConnectionClosedException("closed")));
        Assert.assertFalse(policy.isRetryableFailure(
                new IOException("wrapper", new SocketTimeoutException("read timeout"))));
    }

    public void closeIsIdempotent() {
        AsyncGraphTransport transport = transport(0);
        transport.close();
        transport.close();
    }

    public void clearTextRequestsRemainHttp11WhenNegotiationIsEnabled() throws Exception {
        MSGraphConfiguration configuration = new MSGraphConfiguration();
        configuration.setHttp2AutoEnabled(true);
        configuration.setThrottlingRetryCount(0);
        try (SequenceServer server = new SequenceServer(200);
                AsyncGraphTransport transport = new AsyncGraphTransport(configuration, null)) {
            ConnectorResponseResult result =
                    transport.execute(SimpleRequestBuilder.get(server.url()).build());

            Assert.assertEquals(result.getProtocolVersion(), HttpVersion.HTTP_1_1);
        }
    }

    private static void assertWriteIsNotRetried(String method) throws Exception {
        try (SequenceServer server = new SequenceServer(503, 200);
                AsyncGraphTransport transport = transport(2)) {
            ConnectorResponseResult result = transport.execute(
                    SimpleRequestBuilder.create(method).setUri(server.url()).build());
            Assert.assertEquals(result.getStatusCode(), 503);
            Assert.assertEquals(server.requestCount(), 1);
        }
    }

    private static AsyncGraphTransport transport(int retryCount) {
        MSGraphConfiguration configuration = new MSGraphConfiguration();
        configuration.setThrottlingRetryCount(retryCount);
        configuration.setThrottlingRetryWait("0");
        return new AsyncGraphTransport(configuration, null);
    }

    private static final class SequenceServer implements AutoCloseable {
        private final HttpServer server;
        private final int[] statuses;
        private final AtomicInteger requests = new AtomicInteger();

        private SequenceServer(int... statuses) throws IOException {
            this.statuses = statuses;
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/graph", this::respond);
            server.start();
        }

        private void respond(HttpExchange exchange) throws IOException {
            int requestNumber = requests.getAndIncrement();
            int status = statuses[Math.min(requestNumber, statuses.length - 1)];
            exchange.getResponseHeaders().add("Retry-After", "0");
            exchange.sendResponseHeaders(status, -1);
            exchange.close();
        }

        private String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/graph";
        }

        private int requestCount() {
            return requests.get();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
