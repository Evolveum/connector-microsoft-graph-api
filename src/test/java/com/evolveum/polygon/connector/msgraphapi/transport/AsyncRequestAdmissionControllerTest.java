package com.evolveum.polygon.connector.msgraphapi.transport;

import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeoutException;

import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class AsyncRequestAdmissionControllerTest {

    public void boundsGlobalAndPerRouteConcurrencyWithoutAQueue() throws Exception {
        try (AsyncRequestAdmissionController controller =
                new AsyncRequestAdmissionController(2, 1, 0);
                AsyncRequestAdmissionController.Admission first =
                        controller.acquire("https://graph.microsoft.com:443", 1_000);
                AsyncRequestAdmissionController.Admission second =
                        controller.acquire("https://login.microsoftonline.com:443", 1_000)) {
            Assert.expectThrows(RejectedExecutionException.class,
                    () -> controller.acquire("https://graph.microsoft.com:443", 1_000));
            Assert.expectThrows(RejectedExecutionException.class,
                    () -> controller.acquire("https://other.example:443", 1_000));
        }
    }

    public void releaseRestoresCapacityAndCloseRejectsAdmission() throws Exception {
        AsyncRequestAdmissionController controller =
                new AsyncRequestAdmissionController(1, 1, 0);
        AsyncRequestAdmissionController.Admission admission =
                controller.acquire("https://graph.microsoft.com:443", 1_000);
        admission.close();
        admission.close();

        try (AsyncRequestAdmissionController.Admission ignored =
                controller.acquire("https://graph.microsoft.com:443", 1_000)) {
            // Capacity was returned exactly once by the idempotent admission close.
        }

        controller.close();
        controller.close();
        Assert.expectThrows(RejectedExecutionException.class,
                () -> controller.acquire("https://graph.microsoft.com:443", 1_000));
    }

    public void admittedPendingRequestHasABoundedWait() throws Exception {
        try (AsyncRequestAdmissionController controller =
                new AsyncRequestAdmissionController(1, 1, 1);
                AsyncRequestAdmissionController.Admission ignored =
                        controller.acquire("https://graph.microsoft.com:443", 1_000)) {
            Assert.expectThrows(TimeoutException.class,
                    () -> controller.acquire("https://graph.microsoft.com:443", 1));
        }
    }
}
