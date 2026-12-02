package com.evolveum.polygon.connector.msgraphapi.transport;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Bounds active asynchronous requests and callers waiting to submit them.
 */
final class AsyncRequestAdmissionController implements AutoCloseable {

    private final int maximumConcurrentRequests;
    private final int maximumConcurrentRequestsPerRoute;
    private final int maximumPendingRequests;
    private final ReentrantLock lock = new ReentrantLock(true);
    private final Condition capacityAvailable = lock.newCondition();
    private final Map<String, Integer> activeRequestsByRoute = new HashMap<>();
    private int activeRequests;
    private int pendingRequests;
    private boolean closed;

    AsyncRequestAdmissionController(int maximumConcurrentRequests,
            int maximumConcurrentRequestsPerRoute, int maximumPendingRequests) {
        this.maximumConcurrentRequests = maximumConcurrentRequests;
        this.maximumConcurrentRequestsPerRoute = maximumConcurrentRequestsPerRoute;
        this.maximumPendingRequests = maximumPendingRequests;
    }

    Admission acquire(String route, long timeoutMillis)
            throws InterruptedException, TimeoutException {
        lock.lockInterruptibly();
        try {
            ensureOpen();
            if (hasCapacity(route)) {
                return admit(route);
            }
            if (pendingRequests >= maximumPendingRequests) {
                throw new RejectedExecutionException(
                        "Microsoft Graph HTTP pending-request capacity is exhausted.");
            }
            pendingRequests++;
            try {
                long remainingNanos = TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
                do {
                    if (remainingNanos <= 0) {
                        throw new TimeoutException(
                                "Timed out waiting for Microsoft Graph HTTP request admission.");
                    }
                    remainingNanos = capacityAvailable.awaitNanos(remainingNanos);
                    ensureOpen();
                } while (!hasCapacity(route));
                return admit(route);
            } finally {
                pendingRequests--;
            }
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void close() {
        lock.lock();
        try {
            closed = true;
            capacityAvailable.signalAll();
        } finally {
            lock.unlock();
        }
    }

    private boolean hasCapacity(String route) {
        return activeRequests < maximumConcurrentRequests
                && activeRequestsByRoute.getOrDefault(route, 0)
                < maximumConcurrentRequestsPerRoute;
    }

    private Admission admit(String route) {
        activeRequests++;
        activeRequestsByRoute.merge(route, 1, Integer::sum);
        return new Admission(route);
    }

    private void ensureOpen() {
        if (closed) {
            throw new RejectedExecutionException("Microsoft Graph HTTP admission is closed.");
        }
    }

    final class Admission implements AutoCloseable {
        private final String route;
        private boolean released;

        private Admission(String route) {
            this.route = route;
        }

        @Override
        public void close() {
            lock.lock();
            try {
                if (released) {
                    return;
                }
                released = true;
                activeRequests--;
                int routeCount = activeRequestsByRoute.get(route) - 1;
                if (routeCount == 0) {
                    activeRequestsByRoute.remove(route);
                } else {
                    activeRequestsByRoute.put(route, routeCount);
                }
                capacityAvailable.signalAll();
            } finally {
                lock.unlock();
            }
        }
    }
}
