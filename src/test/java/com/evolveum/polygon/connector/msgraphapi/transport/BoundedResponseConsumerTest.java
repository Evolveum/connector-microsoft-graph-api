package com.evolveum.polygon.connector.msgraphapi.transport;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.HttpVersion;
import org.apache.hc.core5.http.impl.BasicEntityDetails;
import org.apache.hc.core5.http.message.BasicHeader;
import org.apache.hc.core5.http.message.BasicHttpResponse;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class BoundedResponseConsumerTest {

    public void exactSizeBodySucceeds() throws Exception {
        RecordingCallback callback = consume(200, 4, 4, "data");

        Assert.assertEquals(callback.result.getBody(), "data".getBytes(StandardCharsets.UTF_8));
        Assert.assertNull(callback.failure);
    }

    public void limitPlusOneFails() throws Exception {
        BoundedResponseConsumer consumer = startConsumer(4, 200, -1, new RecordingCallback());

        ResponseTooLargeException failure = Assert.expectThrows(ResponseTooLargeException.class,
                () -> consumer.consume(ByteBuffer.wrap("12345".getBytes(StandardCharsets.UTF_8))));
        Assert.assertEquals(failure.getMessage(),
                "Microsoft Graph response exceeds the configured maximum size.");
        Assert.assertFalse(failure.getMessage().contains("12345"));
    }

    public void oversizedContentLengthFailsBeforeCollection() throws Exception {
        RecordingCallback callback = new RecordingCallback();
        BoundedResponseConsumer consumer = startConsumer(4, 200, 5, callback);

        Assert.assertTrue(callback.failure instanceof ResponseTooLargeException);
        Assert.assertEquals(consumer.bufferedByteCount(), 0);
    }

    public void unknownLengthBodyIsBoundedIncrementally() throws Exception {
        RecordingCallback callback = new RecordingCallback();
        BoundedResponseConsumer consumer = startConsumer(4, 200, -1, callback);
        consumer.consume(ByteBuffer.wrap("1234".getBytes(StandardCharsets.UTF_8)));

        Assert.expectThrows(ResponseTooLargeException.class,
                () -> consumer.consume(ByteBuffer.wrap(new byte[] { '5' })));
        Assert.assertEquals(consumer.bufferedByteCount(), 4);
    }

    public void boundedErrorBodyRemainsAvailable() throws Exception {
        RecordingCallback callback = consume(400, 32, -1, "{\"error\":\"bounded\"}");

        Assert.assertEquals(callback.result.getStatusCode(), 400);
        Assert.assertEquals(new String(callback.result.getBody(), StandardCharsets.UTF_8),
                "{\"error\":\"bounded\"}");
    }

    public void responseResultContainsOnlyRequiredImmutableValues() {
        byte[] body = "body".getBytes(StandardCharsets.UTF_8);
        BasicHeader[] headers = { new BasicHeader("Retry-After", "1") };
        ConnectorResponseResult result = new ConnectorResponseResult(503, headers, body, HttpVersion.HTTP_2);
        body[0] = 'x';
        headers[0] = new BasicHeader("Secret", "value");

        Assert.assertEquals(result.getStatusCode(), 503);
        Assert.assertEquals(result.getHeaders()[0].getName(), "Retry-After");
        Assert.assertEquals(new String(result.getBody(), StandardCharsets.UTF_8), "body");
        Assert.assertEquals(result.getProtocolVersion(), HttpVersion.HTTP_2);
    }

    public void releasesBufferedDataAfterSuccessFailureAndCancellation() throws Exception {
        RecordingCallback success = new RecordingCallback();
        BoundedResponseConsumer successful = startConsumer(4, 200, -1, success);
        successful.consume(ByteBuffer.wrap("data".getBytes(StandardCharsets.UTF_8)));
        successful.streamEnd(List.of());
        successful.releaseResources();
        Assert.assertEquals(successful.bufferedByteCount(), 0);

        BoundedResponseConsumer failed = startConsumer(4, 200, -1, new RecordingCallback());
        Assert.expectThrows(ResponseTooLargeException.class,
                () -> failed.consume(ByteBuffer.wrap("12345".getBytes(StandardCharsets.UTF_8))));
        failed.releaseResources();
        Assert.assertEquals(failed.bufferedByteCount(), 0);

        BoundedResponseConsumer cancelled = startConsumer(4, 200, -1, new RecordingCallback());
        cancelled.consume(ByteBuffer.wrap("12".getBytes(StandardCharsets.UTF_8)));
        cancelled.releaseResources();
        Assert.assertEquals(cancelled.bufferedByteCount(), 0);
    }

    public void protocolDiagnosticContainsProtocolOnly() {
        String diagnostic = AsyncGraphTransport.protocolDiagnostic(
                org.apache.hc.core5.http2.HttpVersionPolicy.NEGOTIATE, HttpVersion.HTTP_2);

        Assert.assertEquals(diagnostic,
                "Requested HTTP policy: NEGOTIATE; negotiated HTTP protocol: HTTP/2.0");
        Assert.assertFalse(diagnostic.contains("body"));
        Assert.assertFalse(diagnostic.contains("token"));
        Assert.assertFalse(diagnostic.contains("secret"));
        Assert.assertFalse(diagnostic.contains("http://"));
    }

    private static RecordingCallback consume(int status, int maximum, long contentLength, String body)
            throws Exception {
        RecordingCallback callback = new RecordingCallback();
        BoundedResponseConsumer consumer = startConsumer(maximum, status, contentLength, callback);
        consumer.consume(ByteBuffer.wrap(body.getBytes(StandardCharsets.UTF_8)));
        consumer.streamEnd(List.of());
        return callback;
    }

    private static BoundedResponseConsumer startConsumer(int maximum, int status, long contentLength,
            RecordingCallback callback) throws Exception {
        BoundedResponseConsumer consumer = new BoundedResponseConsumer(maximum);
        BasicHttpResponse response = new BasicHttpResponse(status);
        response.setVersion(HttpVersion.HTTP_1_1);
        response.addHeader("Content-Type", ContentType.APPLICATION_JSON.toString());
        consumer.consumeResponse(response,
                new BasicEntityDetails(contentLength, ContentType.APPLICATION_JSON), null, callback);
        return consumer;
    }

    private static final class RecordingCallback implements FutureCallback<ConnectorResponseResult> {
        private ConnectorResponseResult result;
        private Exception failure;
        private final AtomicReference<Boolean> cancelled = new AtomicReference<>(false);

        @Override
        public void completed(ConnectorResponseResult result) {
            this.result = result;
        }

        @Override
        public void failed(Exception ex) {
            this.failure = ex;
        }

        @Override
        public void cancelled() {
            cancelled.set(true);
        }
    }
}
