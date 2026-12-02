package com.evolveum.polygon.connector.msgraphapi;

import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;

import com.evolveum.polygon.connector.msgraphapi.authentication.TokenProvider;
import com.evolveum.polygon.connector.msgraphapi.transport.AsyncGraphTransport;
import com.sun.net.httpserver.HttpServer;
import org.apache.hc.client5.http.classic.methods.HttpGet;
import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.identityconnectors.framework.common.exceptions.ConnectorException;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class GraphEndpointThrottlingTest {

    public void invalidRetryAfterFailsWithoutAnotherSubmission() throws Exception {
        try (ThrottlingServer server = new ThrottlingServer("not-a-number")) {
            GraphEndpoint endpoint = endpoint("10");
            try {
                Assert.expectThrows(ConnectorException.class,
                        () -> endpoint.executeRequest(new HttpGet(server.url()), true));
                Assert.assertEquals(server.requestCount(), 1);
            } finally {
                endpoint.close();
            }
        }
    }

    public void retryAfterAboveConfiguredCapFailsWithoutSleepingOrRetrying() throws Exception {
        try (ThrottlingServer server = new ThrottlingServer("2")) {
            GraphEndpoint endpoint = endpoint("1");
            try {
                Assert.expectThrows(ConnectorException.class,
                        () -> endpoint.executeRequest(new HttpGet(server.url()), true));
                Assert.assertEquals(server.requestCount(), 1);
            } finally {
                endpoint.close();
            }
        }
    }

    public void throttledWriteIsNeverRetried() throws Exception {
        try (ThrottlingServer server = new ThrottlingServer("0")) {
            GraphEndpoint endpoint = endpoint("10");
            try {
                Assert.expectThrows(ConnectorException.class,
                        () -> endpoint.executeRequest(new HttpPost(server.url()), true));
                Assert.assertEquals(server.requestCount(), 1);
            } finally {
                endpoint.close();
            }
        }
    }

    private static GraphEndpoint endpoint(String maximumWaitSeconds) {
        MSGraphConfiguration configuration = new MSGraphConfiguration();
        configuration.setThrottlingRetryCount(3);
        configuration.setThrottlingRetryWait(maximumWaitSeconds);
        AsyncGraphTransport transport = new AsyncGraphTransport(configuration, null);
        TokenProvider tokenProvider = new TokenProvider() {
            @Override
            public String acquireToken(String scope) {
                return "test-token";
            }

            @Override
            public String reacquireToken(String scope) {
                return "refreshed-test-token";
            }
        };
        return new GraphEndpoint(configuration, tokenProvider, transport);
    }

    private static final class ThrottlingServer implements AutoCloseable {
        private final HttpServer server;
        private final AtomicInteger requests = new AtomicInteger();

        private ThrottlingServer(String retryAfter) throws Exception {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/graph", exchange -> {
                requests.incrementAndGet();
                exchange.getResponseHeaders().add("Retry-After", retryAfter);
                exchange.sendResponseHeaders(429, -1);
                exchange.close();
            });
            server.start();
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
