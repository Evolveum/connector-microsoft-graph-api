package com.evolveum.polygon.connector.msgraphapi;

import java.beans.Introspector;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.identityconnectors.framework.spi.ConfigurationProperty;
import org.testng.Assert;
import org.testng.annotations.Test;

@Test(groups = "unit")
public class HttpConfigurationMessagesTest {

    private static final Set<String> EXPECTED_HTTP_PROPERTIES = Set.of(
            "validateWithFailoverTrust",
            "pathToFailoverTrustStore",
            "proxyHost",
            "proxyPort",
            "http2AutoEnabled",
            "connectTimeoutMillis",
            "connectionRequestTimeoutMillis",
            "responseTimeoutMillis",
            "maxHttpConnections",
            "maxHttpConnectionsPerRoute",
            "connectionTimeToLiveMillis",
            "idleConnectionEvictionMillis",
            "validateAfterInactivityMillis",
            "fallbackKeepAliveMillis",
            "maxResponseBodyBytes",
            "maxAsyncConcurrentRequests",
            "maxAsyncConcurrentRequestsPerRoute",
            "maxAsyncPendingRequests",
            "throttlingRetryCount",
            "throttlingRetryWait");

    public void everyPublicHttpPropertyHasSuccessFactorsStyleMessages() throws IOException {
        Map<String, Method> httpGetters = Arrays.stream(MSGraphConfiguration.class.getMethods())
                .filter(method -> method.isAnnotationPresent(HttpConfigurationProperty.class))
                .collect(Collectors.toMap(HttpConfigurationMessagesTest::propertyName,
                        Function.identity()));
        Assert.assertEquals(httpGetters.keySet(), EXPECTED_HTTP_PROPERTIES);

        Properties messages = loadMessages();
        for (Map.Entry<String, Method> entry : httpGetters.entrySet()) {
            String propertyName = entry.getKey();
            ConfigurationProperty annotation =
                    entry.getValue().getAnnotation(ConfigurationProperty.class);
            Assert.assertNotNull(annotation, propertyName + " is not a public configuration property");
            Assert.assertEquals(annotation.displayMessageKey(), propertyName + ".display");
            Assert.assertEquals(annotation.helpMessageKey(), propertyName + ".help");
            Assert.assertTrue(messages.containsKey(propertyName + ".display"),
                    propertyName + ".display is missing");
            Assert.assertTrue(messages.containsKey(propertyName + ".help"),
                    propertyName + ".help is missing");
        }
    }

    private static String propertyName(Method method) {
        String methodName = method.getName();
        String stem = methodName.startsWith("is")
                ? methodName.substring(2) : methodName.substring(3);
        return Introspector.decapitalize(stem);
    }

    private static Properties loadMessages() throws IOException {
        String resource = "/com/evolveum/polygon/connector/msgraphapi/Messages.properties";
        try (InputStream stream = HttpConfigurationMessagesTest.class.getResourceAsStream(resource)) {
            Assert.assertNotNull(stream, resource + " was not found");
            Properties properties = new Properties();
            properties.load(stream);
            return properties;
        }
    }
}
