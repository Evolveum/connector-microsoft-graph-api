package com.evolveum.polygon.connector.msgraphapi.transport;

public final class ResponseTooLargeException extends RuntimeException {
    public ResponseTooLargeException() { super("Microsoft Graph response exceeds the configured maximum size."); }
}
