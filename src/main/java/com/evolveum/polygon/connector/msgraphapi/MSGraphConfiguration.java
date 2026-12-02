
package com.evolveum.polygon.connector.msgraphapi;

import com.evolveum.polygon.connector.msgraphapi.util.GraphConfigurationHandler;
import org.identityconnectors.common.StringUtil;
import org.identityconnectors.common.logging.Log;
import org.identityconnectors.common.security.GuardedString;
import org.identityconnectors.framework.common.exceptions.ConfigurationException;
import org.identityconnectors.framework.spi.AbstractConfiguration;
import org.identityconnectors.framework.spi.ConfigurationProperty;
import org.identityconnectors.framework.spi.StatefulConfiguration;

import java.net.InetSocketAddress;

public class MSGraphConfiguration extends AbstractConfiguration
        implements StatefulConfiguration {

    private static final Log LOG = Log.getLog(MSGraphConfiguration.class);
    private String clientId;
    private GuardedString clientSecret = null;
    private String tenantId = null;
    private String proxyHost;
    private String proxyPort;
    private String pageSize = "300";
    private boolean http2AutoEnabled = false;
    private int connectTimeoutMillis = 10_000;
    private int connectionRequestTimeoutMillis = 10_000;
    private int responseTimeoutMillis = 60_000;
    private int maxHttpConnections = 32;
    private int maxHttpConnectionsPerRoute = 16;
    private int connectionTimeToLiveMillis = 300_000;
    private int idleConnectionEvictionMillis = 60_000;
    private int validateAfterInactivityMillis = 2_000;
    private int fallbackKeepAliveMillis = 30_000;
    private int maxResponseBodyBytes = 10 * 1024 * 1024;
    private int maxAsyncConcurrentRequests = 32;
    private int maxAsyncConcurrentRequestsPerRoute = 16;
    private int maxAsyncPendingRequests = 64;

    // invites
    private boolean inviteGuests;
    private boolean sendInviteMail;
    private String inviteRedirectUrl;
    private String inviteMessage;

    //throttling
    private String throttlingRetryWait = "10";
    private Integer throttlingRetryCount = 3;

    //cert auth
    private boolean certificateBasedAuthentication;
    private String certificatePath;
    private String privateKeyPath;

    private boolean treatNetIdAsAlreadyExists;
    private boolean validateWithFailoverTrust = true;

    private Integer postCreateReadRetryBaseDelayMs = 500;
    private Integer postCreateReadMaxRetryCount = 5;

    private GraphConfigurationHandler configHandler = new GraphConfigurationHandler();

    // Generic schema
    private boolean discoverSchema = false;
    private boolean ignorePersonalSites = true;
    private String expectedPropertyNames = "Name,Title,TitleLink";

    // Directory Extensions
    private String[] userDirectoryExtensions;
    private String[] groupDirectoryExtensions;

    @ConfigurationProperty(order = 10, displayMessageKey = "ClientId.display", helpMessageKey = "ClientId.help", required = true)

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }


    @ConfigurationProperty(order = 20, displayMessageKey = "ClientSecret.display", helpMessageKey = "ClientSecret.help",
            required = true, confidential = true)

    public GuardedString getClientSecret() {
        return clientSecret;
    }

    public void setClientSecret(GuardedString clientSecret) {
        this.clientSecret = clientSecret;
    }


    @ConfigurationProperty(order = 30, displayMessageKey = "TenantId.display",
            helpMessageKey = "TenantId.help",
            required = true)

    public String getTenantId() {
        return tenantId;
    }

    public void setTenantId(String tenantId) {
        this.tenantId = tenantId;
    }

    @HttpConfigurationProperty
    @ConfigurationProperty(order = 35, displayMessageKey = "validateWithFailoverTrust.display",
            helpMessageKey = "validateWithFailoverTrust.help")

    public boolean isValidateWithFailoverTrust() { return validateWithFailoverTrust; }

    public void setValidateWithFailoverTrust(boolean validateWithFailoverTrust) { this.validateWithFailoverTrust =
            validateWithFailoverTrust; }

    @HttpConfigurationProperty
    @ConfigurationProperty(order = 36, displayMessageKey = "pathToFailoverTrustStore.display",
            helpMessageKey = "pathToFailoverTrustStore.help")

    public String getPathToFailoverTrustStore() { return configHandler.getPathToFailoverTrustStore(); }

    public void setPathToFailoverTrustStore(String pathToFailoverTrustStore) { configHandler.setPathToFailoverTrustStore(pathToFailoverTrustStore); }

    @HttpConfigurationProperty
    @ConfigurationProperty(order = 40, displayMessageKey = "proxyHost.display",
            helpMessageKey = "proxyHost.help")

    public String getProxyHost() {
        return proxyHost;
    }

    public void setProxyHost(String proxyHost) throws ConfigurationException {
        this.proxyHost = proxyHost;
    }


    @ConfigurationProperty(order = 100, displayMessageKey = "PageSize.display", helpMessageKey = "PageSize.help")

    public String getPageSize() {
        return pageSize;
    }

    public void setPageSize(String pageSize) {
        this.pageSize = pageSize;
    }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 101, displayMessageKey = "http2AutoEnabled.display",
            helpMessageKey = "http2AutoEnabled.help")

    public boolean isHttp2AutoEnabled() { return http2AutoEnabled; }

    public void setHttp2AutoEnabled(boolean http2AutoEnabled) { this.http2AutoEnabled = http2AutoEnabled; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 102, displayMessageKey = "connectTimeoutMillis.display",
            helpMessageKey = "connectTimeoutMillis.help")

    public int getConnectTimeoutMillis() { return connectTimeoutMillis; }

    public void setConnectTimeoutMillis(int value) { connectTimeoutMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 103, displayMessageKey = "connectionRequestTimeoutMillis.display",
            helpMessageKey = "connectionRequestTimeoutMillis.help")

    public int getConnectionRequestTimeoutMillis() { return connectionRequestTimeoutMillis; }

    public void setConnectionRequestTimeoutMillis(int value) { connectionRequestTimeoutMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 104, displayMessageKey = "responseTimeoutMillis.display",
            helpMessageKey = "responseTimeoutMillis.help")

    public int getResponseTimeoutMillis() { return responseTimeoutMillis; }

    public void setResponseTimeoutMillis(int value) { responseTimeoutMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 105, displayMessageKey = "maxHttpConnections.display",
            helpMessageKey = "maxHttpConnections.help")

    public int getMaxHttpConnections() { return maxHttpConnections; }

    public void setMaxHttpConnections(int value) { maxHttpConnections = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 106, displayMessageKey = "maxHttpConnectionsPerRoute.display",
            helpMessageKey = "maxHttpConnectionsPerRoute.help")

    public int getMaxHttpConnectionsPerRoute() { return maxHttpConnectionsPerRoute; }

    public void setMaxHttpConnectionsPerRoute(int value) { maxHttpConnectionsPerRoute = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 107, displayMessageKey = "connectionTimeToLiveMillis.display",
            helpMessageKey = "connectionTimeToLiveMillis.help")

    public int getConnectionTimeToLiveMillis() { return connectionTimeToLiveMillis; }

    public void setConnectionTimeToLiveMillis(int value) { connectionTimeToLiveMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 108, displayMessageKey = "idleConnectionEvictionMillis.display",
            helpMessageKey = "idleConnectionEvictionMillis.help")

    public int getIdleConnectionEvictionMillis() { return idleConnectionEvictionMillis; }

    public void setIdleConnectionEvictionMillis(int value) { idleConnectionEvictionMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 109, displayMessageKey = "validateAfterInactivityMillis.display",
            helpMessageKey = "validateAfterInactivityMillis.help")

    public int getValidateAfterInactivityMillis() { return validateAfterInactivityMillis; }

    public void setValidateAfterInactivityMillis(int value) { validateAfterInactivityMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 110, displayMessageKey = "fallbackKeepAliveMillis.display",
            helpMessageKey = "fallbackKeepAliveMillis.help")

    public int getFallbackKeepAliveMillis() { return fallbackKeepAliveMillis; }

    public void setFallbackKeepAliveMillis(int value) { fallbackKeepAliveMillis = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 111, displayMessageKey = "maxResponseBodyBytes.display",
            helpMessageKey = "maxResponseBodyBytes.help")

    public int getMaxResponseBodyBytes() { return maxResponseBodyBytes; }

    public void setMaxResponseBodyBytes(int value) { maxResponseBodyBytes = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 112, displayMessageKey = "maxAsyncConcurrentRequests.display",
            helpMessageKey = "maxAsyncConcurrentRequests.help")

    public int getMaxAsyncConcurrentRequests() { return maxAsyncConcurrentRequests; }

    public void setMaxAsyncConcurrentRequests(int value) { maxAsyncConcurrentRequests = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 113, displayMessageKey = "maxAsyncConcurrentRequestsPerRoute.display",
            helpMessageKey = "maxAsyncConcurrentRequestsPerRoute.help")

    public int getMaxAsyncConcurrentRequestsPerRoute() { return maxAsyncConcurrentRequestsPerRoute; }

    public void setMaxAsyncConcurrentRequestsPerRoute(int value) {
        maxAsyncConcurrentRequestsPerRoute = value;
    }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 114, displayMessageKey = "maxAsyncPendingRequests.display",
            helpMessageKey = "maxAsyncPendingRequests.help")

    public int getMaxAsyncPendingRequests() { return maxAsyncPendingRequests; }

    public void setMaxAsyncPendingRequests(int value) { maxAsyncPendingRequests = value; }


    @HttpConfigurationProperty
    @ConfigurationProperty(order = 50, displayMessageKey = "proxyPort.display",
            helpMessageKey = "proxyPort.help")

    public String getProxyPort() {
        return proxyPort;
    }

    public void setProxyPort(String proxyPort) {
        this.proxyPort = proxyPort;
    }


    @ConfigurationProperty(order = 55, displayMessageKey = "DisabledPlans.display", helpMessageKey = "DisabledPlans.help")

    public String[] getDisabledPlans() {
        return configHandler.getDisabledPlans();
    }

    public void setDisabledPlans(String[] disabledPlans) {
        configHandler.setDisabledPlans(disabledPlans);
    }


    @ConfigurationProperty(order = 60, displayMessageKey = "InviteGuests.display", helpMessageKey = "InviteGuests.help")

    public boolean isInviteGuests() {
        return inviteGuests;
    }

    public void setInviteGuests(boolean inviteGuests) {
        this.inviteGuests = inviteGuests;
    }


    @ConfigurationProperty(order = 70, displayMessageKey = "SendInviteMail.display", helpMessageKey = "SendInviteMail.help")

    public boolean isSendInviteMail() {
        return sendInviteMail;
    }

    public void setSendInviteMail(boolean sendInviteMail) {
        this.sendInviteMail = sendInviteMail;
    }


    @ConfigurationProperty(order = 80, displayMessageKey = "InviteRedirectURL.display", helpMessageKey = "InviteRedirectURL.help")

    public String getInviteRedirectUrl() {
        return inviteRedirectUrl;
    }

    public void setInviteRedirectUrl(String inviteRedirectUrl) {
        this.inviteRedirectUrl = inviteRedirectUrl;
    }


    @ConfigurationProperty(order = 90, displayMessageKey = "InviteMessage.display", helpMessageKey = "InviteMessage.help")

    public String getInviteMessage() {
        return inviteMessage;
    }

    public void setInviteMessage(String inviteMessage) {
        this.inviteMessage = inviteMessage;
    }

    @HttpConfigurationProperty
    @ConfigurationProperty(order = 100, displayMessageKey = "throttlingRetryCount.display",
            helpMessageKey = "throttlingRetryCount.help")

    public Integer getThrottlingRetryCount() {
        return throttlingRetryCount;
    }

    public void setThrottlingRetryCount(Integer throttlingRetryCount) {
        this.throttlingRetryCount = throttlingRetryCount;
    }

    @HttpConfigurationProperty
    @ConfigurationProperty(order = 110, displayMessageKey = "throttlingRetryWait.display",
            helpMessageKey = "throttlingRetryWait.help")

    public String getThrottlingRetryWait() { return throttlingRetryWait; }

    public void setThrottlingRetryWait(String throttlingRetryWait) {
        this.throttlingRetryWait = throttlingRetryWait;
    }

    @ConfigurationProperty(order = 120, displayMessageKey = "CertificateBasedAuthentication.display", helpMessageKey = "CertificateBasedAuthentication.help")

    public boolean isCertificateBasedAuthentication() { return certificateBasedAuthentication; }

    public void setCertificateBasedAuthentication(boolean certificateBasedAuthentication) { this.certificateBasedAuthentication = certificateBasedAuthentication; }

    @ConfigurationProperty(order = 130, displayMessageKey = "CertificatePath.display", helpMessageKey = "CertificatePath.help")

    public String getCertificatePath() { return certificatePath; }

    public void setCertificatePath(String certificatePath) { this.certificatePath = certificatePath; }

    @ConfigurationProperty(order = 140, displayMessageKey = "PrivateKeyPath.display", helpMessageKey = "PrivateKeyPath.help")

    public String getPrivateKeyPath() { return privateKeyPath; }

    public void setPrivateKeyPath(String privateKeyPath) { this.privateKeyPath = privateKeyPath; }

    @ConfigurationProperty(order = 150, displayMessageKey = "TreatNetIdErrorAsAlreadyExists.display", helpMessageKey = "TreatNetIdErrorAsAlreadyExists.help")

    public boolean getTreatNetIdAsAlreadyExists() { return treatNetIdAsAlreadyExists; }

    public void setTreatNetIdAsAlreadyExists(boolean treatNetIdAsAlreadyExists) { this.treatNetIdAsAlreadyExists = treatNetIdAsAlreadyExists; }

    @ConfigurationProperty(order = 160, displayMessageKey = "PostCreateReadRetryBaseDelayMs.display", helpMessageKey = "PostCreateReadRetryBaseDelayMs.help")
    public Integer getPostCreateReadRetryBaseDelayMs() {
        return postCreateReadRetryBaseDelayMs;
    }

    public void setPostCreateReadRetryBaseDelayMs(Integer postCreateReadRetryBaseDelayMs) {
        this.postCreateReadRetryBaseDelayMs = postCreateReadRetryBaseDelayMs;
    }

    @ConfigurationProperty(order = 170, displayMessageKey = "PostCreateReadMaxRetryCount.display", helpMessageKey = "PostCreateReadMaxRetryCount.help")
    public Integer getPostCreateReadMaxRetryCount() {
        return postCreateReadMaxRetryCount;
    }

    public void setPostCreateReadMaxRetryCount(Integer postCreateReadMaxRetryCount) {
        this.postCreateReadMaxRetryCount = postCreateReadMaxRetryCount;
    }

    @ConfigurationProperty(order = 180, displayMessageKey = "IgnorePersonalSites.display", helpMessageKey = "IgnorePersonalSites.help")
    public boolean getIgnorePersonalSites() {
        return ignorePersonalSites;
    }

    public void setIgnorePersonalSites(boolean ignorePersonalSites) {
        this.ignorePersonalSites = ignorePersonalSites;
    }

    @ConfigurationProperty(
            order = 190,
            displayMessageKey = "ExpectedPropertyNames.display",
            helpMessageKey = "ExpectedPropertyNames.help"
    )
    public String getExpectedPropertyNames() {
        return expectedPropertyNames;
    }

    public void setExpectedPropertyNames(String expectedPropertyNames) {
        this.expectedPropertyNames = expectedPropertyNames;
    }

    @ConfigurationProperty(order = 200,
            displayMessageKey = "DiscoverSchema.display",
            helpMessageKey = "DiscoverSchema.help",
            required = true
    )
    public boolean isDiscoverSchema() {
        return discoverSchema;
    }

    public void setDiscoverSchema(boolean discoverSchema) {
        this.discoverSchema = discoverSchema;
    }

    @ConfigurationProperty(order = 210,
            displayMessageKey = "UserDirectoryExtensions.display",
            helpMessageKey = "DirectoryExtensions.help"
    )
    public String[] getUserDirectoryExtensions() {return userDirectoryExtensions;}

    public void setUserDirectoryExtensions(String[] userDirectoryExtensions) {this.userDirectoryExtensions = userDirectoryExtensions;}

    @ConfigurationProperty(order = 220,
            displayMessageKey = "GroupDirectoryExtensions.display",
            helpMessageKey = "DirectoryExtensions.help"
    )
    public String[] getGroupDirectoryExtensions() {return groupDirectoryExtensions;}

    public void setGroupDirectoryExtensions(String[] groupDirectoryExtensions) {this.groupDirectoryExtensions = groupDirectoryExtensions;}

    @Override
    public void validate() {
        LOG.info("Processing trough configuration validation procedure.");
        if (StringUtil.isBlank(clientId)) {
            throw new ConfigurationException("Client Id cannot be empty.");
        }

        if ("".equals(clientSecret)) {
            throw new ConfigurationException("Client Secret cannot be empty.");
        }

        if (StringUtil.isBlank(tenantId)) {
            throw new ConfigurationException("Tenant Id cannot be empty.");
        }

        if (!StringUtil.isBlank(proxyHost)) {
            if (StringUtil.isBlank(proxyPort))
                throw new ConfigurationException("Proxy host is configured, but proxy port is not");
            final Integer proxyPortNo;
            try {
                proxyPortNo = Integer.parseInt(proxyPort);
            } catch (NumberFormatException nfe) {
                throw new ConfigurationException("Proxy port is not a valid number", nfe);
            }
            if (proxyPortNo <= 0) throw new ConfigurationException("Proxy port value must be positive");
        }

        configHandler.validateDisabledPlans();

        if (inviteGuests) {
            if (StringUtil.isBlank(inviteRedirectUrl))
                throw new ConfigurationException("InviteRedirectUrl is mandatory when InviteGuests is enabled");
        } else {
            if (StringUtil.isNotBlank(inviteRedirectUrl))
                throw new ConfigurationException("InviteRedirectUrl is configured, but InviteGuests is disabled");
            if (StringUtil.isNotBlank(inviteMessage))
                throw new ConfigurationException("InviteMessage is configured, but InviteGuests is disabled");
        }

        try {
            Float f = Float.parseFloat(throttlingRetryWait);

            if (!Float.isFinite(f) || f < 0f) {

                throw new ConfigurationException("The specified number for the maximum throttling request retry wait " +
                        "time has to be a non negative number!");
            }
        } catch (NumberFormatException e) {

            throw new ConfigurationException("The specified number for the max throttling wait time is not a valid float!");
        }

        if (throttlingRetryCount < 0) {

            throw new ConfigurationException("The specified number for the maximum throttling request retries has to be " +
                    "a non negative number!");
        }

        if (postCreateReadRetryBaseDelayMs < 0) {
            throw new ConfigurationException("The specified number for the post create read retry base delay in ms has to be " +
                    "greater than zero!");
        }

        if (postCreateReadMaxRetryCount < 0) {
            throw new ConfigurationException("The specified number for the post create read max retry count has to be " +
                    "greater than zero!");
        }

        validatePositiveHttpValue("connectTimeoutMillis", connectTimeoutMillis);
        validatePositiveHttpValue("connectionRequestTimeoutMillis", connectionRequestTimeoutMillis);
        validatePositiveHttpValue("responseTimeoutMillis", responseTimeoutMillis);
        validatePositiveHttpValue("maxHttpConnections", maxHttpConnections);
        validatePositiveHttpValue("maxHttpConnectionsPerRoute", maxHttpConnectionsPerRoute);
        validatePositiveHttpValue("connectionTimeToLiveMillis", connectionTimeToLiveMillis);
        validatePositiveHttpValue("idleConnectionEvictionMillis", idleConnectionEvictionMillis);
        validatePositiveHttpValue("validateAfterInactivityMillis", validateAfterInactivityMillis);
        validatePositiveHttpValue("fallbackKeepAliveMillis", fallbackKeepAliveMillis);
        validatePositiveHttpValue("maxResponseBodyBytes", maxResponseBodyBytes);
        validatePositiveHttpValue("maxAsyncConcurrentRequests", maxAsyncConcurrentRequests);
        validatePositiveHttpValue("maxAsyncConcurrentRequestsPerRoute",
                maxAsyncConcurrentRequestsPerRoute);
        validateNonNegativeHttpValue("maxAsyncPendingRequests", maxAsyncPendingRequests);
        if (maxHttpConnectionsPerRoute > maxHttpConnections) {
            throw new ConfigurationException(
                    "maxHttpConnectionsPerRoute must not exceed maxHttpConnections.");
        }
        if (maxAsyncConcurrentRequestsPerRoute > maxAsyncConcurrentRequests) {
            throw new ConfigurationException(
                    "maxAsyncConcurrentRequestsPerRoute must not exceed maxAsyncConcurrentRequests.");
        }

        LOG.info("Configuration valid");
    }

    @Override
    public void release() {
        LOG.info("The release of configuration resources is being performed");
        this.clientId = null;
        this.clientSecret.dispose();
        this.tenantId = null;
    }

    public boolean hasProxy() {
        return !(StringUtil.isBlank(proxyHost) || StringUtil.isBlank(proxyPort));
    }

    public InetSocketAddress getProxyAddress() {
        return new InetSocketAddress(this.proxyHost, Integer.parseInt(this.proxyPort));
    }

    private static void validatePositiveHttpValue(String name, int value) {
        if (value <= 0) {
            throw new ConfigurationException(name + " must be positive.");
        }
    }

    private static void validateNonNegativeHttpValue(String name, int value) {
        if (value < 0) {
            throw new ConfigurationException(name + " must not be negative.");
        }
    }
}
