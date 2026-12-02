package com.evolveum.polygon.connector.msgraphapi;

import org.identityconnectors.common.security.GuardedString;
import org.identityconnectors.framework.common.exceptions.ConfigurationException;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class TransportConfigurationTest {

    public void usesApprovedHttpDefaults() {
        MSGraphConfiguration configuration = configuration();
        Assert.assertFalse(configuration.isHttp2AutoEnabled());
        Assert.assertEquals(configuration.getConnectTimeoutMillis(), 10_000);
        Assert.assertEquals(configuration.getConnectionRequestTimeoutMillis(), 10_000);
        Assert.assertEquals(configuration.getResponseTimeoutMillis(), 60_000);
        Assert.assertEquals(configuration.getMaxHttpConnections(), 32);
        Assert.assertEquals(configuration.getMaxHttpConnectionsPerRoute(), 16);
        Assert.assertEquals(configuration.getConnectionTimeToLiveMillis(), 300_000);
        Assert.assertEquals(configuration.getIdleConnectionEvictionMillis(), 60_000);
        Assert.assertEquals(configuration.getValidateAfterInactivityMillis(), 2_000);
        Assert.assertEquals(configuration.getFallbackKeepAliveMillis(), 30_000);
        Assert.assertEquals(configuration.getMaxResponseBodyBytes(), 10 * 1024 * 1024);
        Assert.assertEquals(configuration.getMaxAsyncConcurrentRequests(), 32);
        Assert.assertEquals(configuration.getMaxAsyncConcurrentRequestsPerRoute(), 16);
        Assert.assertEquals(configuration.getMaxAsyncPendingRequests(), 64);
    }

    public void rejectsUnsafeHttpValues() {
        MSGraphConfiguration configuration = configuration();
        configuration.setResponseTimeoutMillis(0);
        Assert.expectThrows(ConfigurationException.class, configuration::validate);

        configuration = configuration();
        configuration.setMaxAsyncPendingRequests(-1);
        Assert.expectThrows(ConfigurationException.class, configuration::validate);

        configuration = configuration();
        configuration.setMaxAsyncConcurrentRequests(8);
        configuration.setMaxAsyncConcurrentRequestsPerRoute(9);
        Assert.expectThrows(ConfigurationException.class, configuration::validate);

        configuration = configuration();
        configuration.setThrottlingRetryWait("Infinity");
        Assert.expectThrows(ConfigurationException.class, configuration::validate);

        configuration = configuration();
        configuration.setThrottlingRetryWait("NaN");
        Assert.expectThrows(ConfigurationException.class, configuration::validate);
    }

    private static MSGraphConfiguration configuration() {
        MSGraphConfiguration configuration = new MSGraphConfiguration();
        configuration.setClientId("test-client");
        configuration.setTenantId("test-tenant");
        configuration.setClientSecret(new GuardedString("test-secret".toCharArray()));
        return configuration;
    }
}
