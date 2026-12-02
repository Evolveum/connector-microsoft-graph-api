package com.evolveum.polygon.connector.msgraphapi.transport;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.List;

import org.apache.hc.core5.concurrent.FutureCallback;
import org.apache.hc.core5.http.EntityDetails;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpException;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.nio.AsyncResponseConsumer;
import org.apache.hc.core5.http.nio.CapacityChannel;
import org.apache.hc.core5.http.protocol.HttpContext;

/**
 * Collects every response through {@link BoundedByteArrayConsumer}.  In
 * particular, non-success responses use the same bound as successful ones.
 */
final class BoundedResponseConsumer implements AsyncResponseConsumer<ConnectorResponseResult> {

    private final int maximum;
    private final BoundedByteArrayConsumer entityConsumer;
    private HttpResponse response;
    private FutureCallback<ConnectorResponseResult> resultCallback;
    private boolean completed;

    BoundedResponseConsumer(int maximum) {
        this.maximum = maximum;
        this.entityConsumer = new BoundedByteArrayConsumer(maximum);
    }

    @Override
    public void consumeResponse(HttpResponse response, EntityDetails entityDetails, HttpContext context,
            FutureCallback<ConnectorResponseResult> callback) throws HttpException, IOException {
        this.response = response;
        this.resultCallback = callback;
        long contentLength = entityDetails == null ? 0 : entityDetails.getContentLength();
        if (contentLength > maximum) {
            fail(new ResponseTooLargeException());
            return;
        }
        if (entityDetails == null) {
            complete(new byte[0]);
            return;
        }
        entityConsumer.streamStart(entityDetails, new FutureCallback<byte[]>() {
            @Override
            public void completed(byte[] body) {
                complete(body);
            }

            @Override
            public void failed(Exception ex) {
                fail(ex);
            }

            @Override
            public void cancelled() {
                cancel();
            }
        });
    }

    @Override
    public void informationResponse(HttpResponse response, HttpContext context) {
        // Informational responses do not have an entity to expose to GraphEndpoint.
    }

    @Override
    public void updateCapacity(CapacityChannel capacityChannel) throws IOException {
        entityConsumer.updateCapacity(capacityChannel);
    }

    @Override
    public void consume(ByteBuffer src) throws IOException {
        entityConsumer.consume(src);
    }

    @Override
    public void streamEnd(List<? extends Header> trailers) throws HttpException, IOException {
        entityConsumer.streamEnd(trailers);
    }

    @Override
    public void failed(Exception cause) {
        entityConsumer.failed(cause);
        fail(cause);
    }

    @Override
    public void releaseResources() {
        entityConsumer.releaseResources();
        response = null;
        resultCallback = null;
    }

    private void complete(byte[] body) {
        if (completed) {
            return;
        }
        completed = true;
        FutureCallback<ConnectorResponseResult> callback = resultCallback;
        if (callback != null) {
            callback.completed(new ConnectorResponseResult(response.getCode(), response.getHeaders(), body,
                    response.getVersion()));
        }
    }

    private void fail(Exception cause) {
        if (completed) {
            return;
        }
        completed = true;
        FutureCallback<ConnectorResponseResult> callback = resultCallback;
        if (callback != null) {
            callback.failed(cause);
        }
    }

    private void cancel() {
        if (completed) {
            return;
        }
        completed = true;
        FutureCallback<ConnectorResponseResult> callback = resultCallback;
        if (callback != null) {
            callback.cancelled();
        }
    }

    int bufferedByteCount() {
        return entityConsumer.bufferedByteCount();
    }
}
