package com.evolveum.polygon.connector.msgraphapi.transport;

import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.nio.entity.AbstractBinAsyncEntityConsumer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

final class BoundedByteArrayConsumer extends AbstractBinAsyncEntityConsumer<byte[]> {
    private final int maximum;
    private ByteArrayOutputStream output;

    BoundedByteArrayConsumer(int maximum) { this.maximum = maximum; }
    @Override protected void streamStart(ContentType contentType) { output = new ByteArrayOutputStream(); }
    @Override protected int capacityIncrement() { return 8192; }
    @Override protected void data(ByteBuffer source, boolean endOfStream) throws IOException {
        int length = source.remaining();
        if (length > maximum - output.size()) { throw new ResponseTooLargeException(); }
        byte[] chunk = new byte[length]; source.get(chunk); output.write(chunk);
    }
    @Override protected byte[] generateContent() { return output == null ? new byte[0] : output.toByteArray(); }
    @Override public void releaseResources() { if (output != null) { output.reset(); output = null; } }

    int bufferedByteCount() {
        return output == null ? 0 : output.size();
    }
}
