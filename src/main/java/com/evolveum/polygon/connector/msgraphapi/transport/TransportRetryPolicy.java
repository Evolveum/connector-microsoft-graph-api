package com.evolveum.polygon.connector.msgraphapi.transport;

import java.io.InterruptedIOException;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.ThreadLocalRandom;

import javax.net.ssl.SSLException;

import org.apache.hc.core5.http.ConnectionClosedException;
import org.apache.hc.core5.http.Header;

final class TransportRetryPolicy {

    private static final long BASE_DELAY_MILLIS = 250;

    private final int maximumRetries;
    private final long maximumDelayMillis;

    TransportRetryPolicy(int maximumRetries, String maximumDelaySeconds) {
        this.maximumRetries = Math.max(0, maximumRetries);
        float parsedMaximumDelaySeconds = Float.parseFloat(maximumDelaySeconds);
        if (!Float.isFinite(parsedMaximumDelaySeconds)) {
            throw new IllegalArgumentException("Maximum retry delay must be finite");
        }
        this.maximumDelayMillis = Math.max(0L, (long) (parsedMaximumDelaySeconds * 1000L));
    }

    boolean isRetryEligibleMethod(String method) {
        if (method == null) {
            return false;
        }
        String normalized = method.toUpperCase(Locale.ROOT);
        return "GET".equals(normalized) || "HEAD".equals(normalized);
    }

    boolean isRetryableStatus(int statusCode) {
        return statusCode == 500 || statusCode == 502
                || statusCode == 503 || statusCode == 504;
    }

    boolean canRetry(int retriesAlreadyPerformed) {
        return retriesAlreadyPerformed < maximumRetries;
    }

    boolean isRetryableFailure(Throwable failure) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (current instanceof CancellationException
                    || current instanceof InterruptedException
                    || current instanceof InterruptedIOException
                    || current instanceof SocketTimeoutException
                    || current instanceof TimeoutException
                    || current instanceof UnknownHostException
                    || current instanceof ConnectException
                    || current instanceof NoRouteToHostException
                    || current instanceof SSLException
                    || current instanceof ConnectionClosedException) {
                return false;
            }
        }
        return failure instanceof IOException;
    }

    long delayMillis(int retryNumber, ConnectorResponseResult response) {
        Long retryAfter = retryAfterMillis(response);
        if (retryAfter != null) {
            return Math.min(retryAfter, maximumDelayMillis);
        }
        return exponentialDelayMillis(retryNumber, ThreadLocalRandom.current().nextDouble(0.5, 1.0));
    }

    long delayMillis(int retryNumber) {
        return exponentialDelayMillis(retryNumber, ThreadLocalRandom.current().nextDouble(0.5, 1.0));
    }

    long exponentialDelayMillis(int retryNumber, double jitterFactor) {
        int exponent = Math.max(0, Math.min(retryNumber - 1, 20));
        long uncapped;
        try {
            uncapped = Math.multiplyExact(BASE_DELAY_MILLIS, 1L << exponent);
        } catch (ArithmeticException e) {
            uncapped = Long.MAX_VALUE;
        }
        long capped = Math.min(uncapped, maximumDelayMillis);
        double boundedJitter = Math.max(0.5, Math.min(jitterFactor, 1.0));
        return (long) (capped * boundedJitter);
    }

    private Long retryAfterMillis(ConnectorResponseResult response) {
        if (response == null || response.getStatusCode() != 503) {
            return null;
        }
        for (Header header : response.getHeaders()) {
            if ("Retry-After".equalsIgnoreCase(header.getName())) {
                try {
                    BigDecimal seconds = new BigDecimal(header.getValue().trim());
                    if (seconds.signum() < 0) {
                        return null;
                    }
                    BigDecimal milliseconds = seconds.movePointRight(3)
                            .setScale(0, RoundingMode.FLOOR);
                    return milliseconds.min(BigDecimal.valueOf(maximumDelayMillis)).longValue();
                } catch (NumberFormatException | ArithmeticException e) {
                    return null;
                }
            }
        }
        return null;
    }
}
