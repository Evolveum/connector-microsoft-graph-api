package com.evolveum.polygon.connector.msgraphapi.transport;

import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.ProtocolVersion;

public final class ConnectorResponseResult {
    private final int statusCode;
    private final Header[] headers;
    private final byte[] body;
    private final ProtocolVersion protocolVersion;

    public ConnectorResponseResult(int statusCode, Header[] headers, byte[] body, ProtocolVersion protocolVersion) {
        this.statusCode = statusCode;
        this.headers = headers == null ? new Header[0] : headers.clone();
        this.body = body == null ? new byte[0] : body.clone();
        this.protocolVersion = protocolVersion;
    }
    public int getStatusCode() { return statusCode; }
    public Header[] getHeaders() { return headers.clone(); }
    public byte[] getBody() { return body.clone(); }
    public ProtocolVersion getProtocolVersion() { return protocolVersion; }
}
