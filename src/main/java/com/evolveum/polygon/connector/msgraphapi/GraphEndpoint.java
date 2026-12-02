package com.evolveum.polygon.connector.msgraphapi;

import com.evolveum.polygon.connector.msgraphapi.authentication.MsalTokenProvider;
import com.evolveum.polygon.connector.msgraphapi.authentication.TokenAcquisitionException;
import com.evolveum.polygon.connector.msgraphapi.authentication.TokenProvider;
import com.evolveum.polygon.connector.msgraphapi.transport.AsyncGraphTransport;
import com.evolveum.polygon.connector.msgraphapi.transport.ConnectorResponseResult;
import com.evolveum.polygon.connector.msgraphapi.transport.ResponseTooLargeException;
import com.evolveum.polygon.connector.msgraphapi.util.PolyTrustManager;
import org.apache.hc.client5.http.async.methods.SimpleHttpRequest;
import org.apache.hc.client5.http.async.methods.SimpleRequestBuilder;
import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpHeaders;
import org.apache.hc.core5.http.HttpStatus;
import org.apache.hc.core5.net.URIBuilder;
import org.identityconnectors.common.StringUtil;
import org.identityconnectors.framework.common.exceptions.*;
import org.identityconnectors.framework.common.objects.Attribute;
import org.identityconnectors.framework.common.objects.OperationOptions;
import org.json.JSONArray;
import org.json.JSONObject;

import javax.net.ssl.*;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.evolveum.polygon.connector.msgraphapi.ObjectProcessing.LOG;
import static com.evolveum.polygon.connector.msgraphapi.ObjectProcessing.TOP;

/**
 * Facade for Microsoft Graph API endpoint.
 * Facilitates HTTP access to Microsoft services.
 */
public class GraphEndpoint {
    private final static String API_ENDPOINT = "graph.microsoft.com";
    private final static String API_PATH = "/v1.0";
    private final static String GRAPH_SCOPE = "https://graph.microsoft.com/.default";
    private final static int MAX_REQUEST_ENTITY_BYTES = 10 * 1024 * 1024;
    //private static final int MAX_THROTTLING_RETRY_COUNT = 3;

    private final MSGraphConfiguration configuration;
    private final URIBuilder uriBuilder;
    private final TokenProvider tokenProvider;
    private SchemaTranslator schemaTranslator;
    private AsyncGraphTransport transport;
    private Boolean throttling = false;
    private Boolean validateWithCustomAndDefaultTrust = false;

    GraphEndpoint(MSGraphConfiguration configuration) {

        this(configuration,false);
    }

    GraphEndpoint(MSGraphConfiguration configuration, boolean validateWithCustomAndDefaultTrust) {
        this.configuration = configuration;
        this.uriBuilder = createURIBuilder();
        this.validateWithCustomAndDefaultTrust = validateWithCustomAndDefaultTrust;
        this.tokenProvider = createTokenProvider();
        authenticate();
        initHttpClient();
        initSchema();
    }

    GraphEndpoint(
            MSGraphConfiguration configuration,
            TokenProvider tokenProvider,
            AsyncGraphTransport transport) {
        this.configuration = configuration;
        this.uriBuilder = createURIBuilder();
        this.tokenProvider = tokenProvider;
        this.transport = transport;
        initSchema();
    }


    public MSGraphConfiguration getConfiguration() {
        return configuration;
    }

    public SchemaTranslator getSchemaTranslator() {
        return schemaTranslator;
    }

    protected void authenticate() {
        acquireAccessToken(false);
    }

    private TokenProvider createTokenProvider() {
        SSLSocketFactory sslSocketFactory = null;
        if (configuration.isValidateWithFailoverTrust() || validateWithCustomAndDefaultTrust) {
            sslSocketFactory = createCustomSSLSocketFactory();
        }
        try {
            return new MsalTokenProvider(configuration, sslSocketFactory);
        } catch (TokenAcquisitionException e) {
            throw mapAuthenticationFailure(e);
        }
    }

    private void initSchema() {
        schemaTranslator = new SchemaTranslator(this);
    }

    protected void initHttpClient() {
        SSLContext sslContext = configuration.isValidateWithFailoverTrust()
                ? createCustomSSLContext() : null;
        transport = new AsyncGraphTransport(configuration, sslContext);
    }

    private String acquireAccessToken(boolean forceReacquisition) {
        try {
            return forceReacquisition
                    ? tokenProvider.reacquireToken(GRAPH_SCOPE)
                    : tokenProvider.acquireToken(GRAPH_SCOPE);
        } catch (TokenAcquisitionException e) {
            throw mapAuthenticationFailure(e);
        }
    }

    private RuntimeException mapAuthenticationFailure(TokenAcquisitionException failure) {
        switch (failure.getReason()) {
            case INVALID_CREDENTIAL:
                return new InvalidCredentialException(failure.getMessage());
            case INVALID_TENANT:
            case INVALID_CLIENT:
                return new ConfigurationException(failure.getMessage());
            case AUTHORITY_UNAVAILABLE:
            case PROXY_UNAVAILABLE:
            case NETWORK_UNAVAILABLE:
            case TLS_FAILURE:
                return new ConnectionFailedException(failure.getMessage());
            default:
                return new ConnectorException(failure.getMessage());
        }
    }

    public URIBuilder createURIBuilder() {
        return new URIBuilder().setScheme("https").setHost(API_ENDPOINT);
    }

    public URI getUri(URIBuilder uriBuilder) {
        URI uri;
        try {
            String path = uriBuilder.getPath();
            if (path == null || path.isEmpty()) {
                uriBuilder.setPath(API_PATH);
            } else if (!path.equals(API_PATH) && !path.startsWith(API_PATH + "/")) {
                uriBuilder.setPath(API_PATH + (path.startsWith("/") ? path : "/" + path));
            }
            uri = uriBuilder.build();
        } catch (URISyntaxException e) {
            throw new ConnectorException("It is not possible to create URI" + e.getLocalizedMessage(), e);
        }
        return uri;
    }


    ConnectorResponseResult executeRequest(HttpUriRequestBase request, boolean useDefaultErrorHandling) {
        if (request == null) {
            throw new InvalidAttributeValueException("Request not provided");
        }
        if (getRequestUri(request).toString().contains("photo")) {
            request.setHeader("Content-Type", "image/jpg");
        }
        else {
            request.setHeader("Content-Type", "application/json");
        }

        request.setHeader("ConsistencyLevel", "eventual");
        ConnectorResponseResult response;
        int retryCount = 0;
        AtomicBoolean authenticationRetried = new AtomicBoolean(false);
        try {
            response = executeAuthenticated(request, authenticationRetried);
            throttling = false;
            if (useDefaultErrorHandling) {
                processResponseErrors(response, false);
            }
            while (throttling) {
                throttling = false;
                if (!isSafeRetryMethod(request.getMethod())) {
                    throw new ConnectorException(
                            "Microsoft Graph throttled a request that cannot be safely retried.");
                }
                LOG.ok("Current retry count: {0}", retryCount);
                if (retryCount >= configuration.getThrottlingRetryCount()) {
                    throw new ConnectorException("Max retry count for request throttling exceeded! Request was not successful");
                }
                retryCount++;
                long retryAfterMillis = retryAfterMillis(response);
                LOG.ok("Throttling retry delay in ms: {0}", retryAfterMillis);
                Thread.sleep(retryAfterMillis);
                LOG.ok("Throttling retry");

                response = executeAuthenticated(request, authenticationRetried);
                processResponseErrors(response, false);
            }

            return response;

        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ConnectorException("Microsoft Graph request was interrupted.", e);
        } catch (TimeoutException e) {
            throw new OperationTimeoutException("Microsoft Graph request timed out.", e);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof ResponseTooLargeException) {
                throw new ConnectorException("Microsoft Graph response exceeds the configured maximum size.", e.getCause());
            }
            throw new ConnectorIOException("Microsoft Graph request failed.", e.getCause());
        }
    }

    private ConnectorResponseResult executeAuthenticated(
            HttpUriRequestBase request, AtomicBoolean authenticationRetried)
            throws InterruptedException, ExecutionException, TimeoutException {
        request.setHeader(HttpHeaders.AUTHORIZATION, "Bearer " + acquireAccessToken(false));
        ConnectorResponseResult response = executeTransport(request);
        if (response.getStatusCode() != HttpStatus.SC_UNAUTHORIZED) {
            return response;
        }

        if (!isSafeRetryMethod(request.getMethod())) {
            throw new ConnectionFailedException(
                    "Microsoft Graph rejected authentication; the write request was not replayed.");
        }
        if (!authenticationRetried.compareAndSet(false, true)) {
            throw new ConnectionFailedException(
                    "Microsoft Graph rejected the refreshed access token (HTTP 401).");
        }

        request.setHeader(HttpHeaders.AUTHORIZATION, "Bearer " + acquireAccessToken(true));
        ConnectorResponseResult retriedResponse = executeTransport(request, false);
        if (retriedResponse.getStatusCode() == HttpStatus.SC_UNAUTHORIZED) {
            throw new ConnectionFailedException(
                    "Microsoft Graph rejected the refreshed access token (HTTP 401).");
        }
        return retriedResponse;
    }

    private ConnectorResponseResult executeTransport(HttpUriRequestBase request)
            throws InterruptedException, ExecutionException, TimeoutException {
        return executeTransport(request, true);
    }

    private ConnectorResponseResult executeTransport(
            HttpUriRequestBase request, boolean retriesAllowed)
            throws InterruptedException, ExecutionException, TimeoutException {
        SimpleRequestBuilder builder = SimpleRequestBuilder.create(request.getMethod()).setUri(getRequestUri(request));
        for (Header header : request.getHeaders()) {
            builder.addHeader(header);
        }
        if (request.getEntity() != null) {
            try (InputStream content = request.getEntity().getContent()) {
                long declaredLength = request.getEntity().getContentLength();
                if (declaredLength > MAX_REQUEST_ENTITY_BYTES) {
                    throw new IOException("Microsoft Graph request entity exceeds the maximum size.");
                }
                byte[] body = content.readNBytes(MAX_REQUEST_ENTITY_BYTES + 1);
                if (body.length > MAX_REQUEST_ENTITY_BYTES) {
                    throw new IOException("Microsoft Graph request entity exceeds the maximum size.");
                }
                builder.setBody(body, ContentType.parse(request.getEntity().getContentType()));
            } catch (IOException e) {
                throw new ExecutionException(e);
            }
        }
        SimpleHttpRequest transportRequest = builder.build();
        return retriesAllowed
                ? transport.execute(transportRequest)
                : transport.executeWithoutRetries(transportRequest);
    }

    private long retryAfterMillis(ConnectorResponseResult response) {
        long maximumWaitMillis = decimalSecondsToMillis(
                configuration.getThrottlingRetryWait(), "configured throttling wait");
        for (Header header : response.getHeaders()) {
            if (header.getName().equalsIgnoreCase("Retry-After")) {
                long retryAfterMillis = decimalSecondsToMillis(
                        header.getValue(), "Microsoft Graph Retry-After");
                if (retryAfterMillis > maximumWaitMillis) {
                    throw new ConnectorException(
                            "Max time for request throttling exceeded! Request was not successful");
                }
                return retryAfterMillis;
            }
        }
        throw new ConnectorException(
                "Microsoft Graph throttling response did not contain a valid Retry-After value.");
    }

    private static long decimalSecondsToMillis(String value, String description) {
        try {
            BigDecimal seconds = new BigDecimal(value == null ? "" : value.trim());
            if (seconds.signum() < 0) {
                throw new NumberFormatException("negative value");
            }
            return seconds.movePointRight(3).setScale(0, RoundingMode.FLOOR).longValueExact();
        } catch (NumberFormatException | ArithmeticException e) {
            throw new ConnectorException(description + " must be a bounded non-negative number.", e);
        }
    }

    private static boolean isSafeRetryMethod(String method) {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method);
    }


    public void processResponseErrors(ConnectorResponseResult response, boolean maxRetriesExceeded) {
        if (response == null) {
            throw new InvalidAttributeValueException("Response not provided ");
        }
        int statusCode = response.getStatusCode();
        if (statusCode >= 200 && statusCode <= 299) {
            return;
        }
        if (statusCode == HttpStatus.SC_UNAUTHORIZED) {
            throw new ConnectionFailedException("Microsoft Graph authentication failed (HTTP 401).");
        }
        /*if (statusCode == 404) {
            //throw new UnknownUidException(message);
            LOG.info("Status code 404 caught in processResponseErrors {0}", response.getStatusLine().getReasonPhrase());
            return;
        }*/
        String responseBody = new String(response.getBody(), StandardCharsets.UTF_8);
        String maxRetriesExceededMessage = "";
        if (maxRetriesExceeded) {
            maxRetriesExceededMessage = "Maximum retry attempts '" + this.configuration.getPostCreateReadMaxRetryCount() + "' were exceeded!";
        }

        String providerErrorCode = extractProviderErrorCode(responseBody);
        String message = maxRetriesExceededMessage + "HTTP error " + statusCode + " "
                + ""
                + (providerErrorCode == null ? "" : " (provider code: " + providerErrorCode + ")");
        String classificationText = responseBody == null ? "" : responseBody;
        //LOG.error("{0}", message);
        if (statusCode == 400 && classificationText.contains("The client credentials are invalid")) {
            throw new InvalidCredentialException(message);
        }
        if (statusCode == 400 && classificationText.contains("Another object with the same value for property userPrincipalName already exists.")) {
            throw new AlreadyExistsException(message);
        }

        if ((statusCode == 400 || statusCode == 404) && classificationText.contains("Property netId is invalid") && this.configuration.getTreatNetIdAsAlreadyExists()){
            LOG.info("Treating 'Property netId is invalid' as alreadyExists");
            throw new AlreadyExistsException(message);
        }
        if (statusCode == 400 && classificationText.contains("The specified password does not comply with password complexity requirements.")) {
            throw new InvalidPasswordException(message);
        }
        if (statusCode == 400 && classificationText.contains("Invalid object identifier")) {
            throw new UnknownUidException(message);
        }
        if (statusCode == 400 || statusCode == 405 || statusCode == 406) {
            throw new InvalidAttributeValueException(message);
        }
        if (statusCode == 402 || statusCode == 403 || statusCode == 407) {
            throw new PermissionDeniedException(message);
        }
        if (statusCode == 404 || statusCode == 410) {
            if (classificationText.contains("ImageNotFound"))
                return;
            else {
                LOG.info("Status code 404 or 410 caught in processResponseErrors {0}", message);
                throw new UnknownUidException(message);
            }
        }
        if (statusCode == 408) {
            throw new OperationTimeoutException(message);
        }
        if (statusCode == 409) {
            throw new AlreadyExistsException(message);
        }
        if (statusCode == 412) {
            throw new PreconditionFailedException(message);
        }
        if (statusCode == 418) {
            throw new UnsupportedOperationException("Sorry, no cofee: " + message);
        }
        if (statusCode == 429) {
            LOG.warn("Request returned with status code 429 which means an api call limit was reached.");
            throttling = true;
            return;
        }

        throw new ConnectorException(message);
    }

    private String extractProviderErrorCode(String responseBody) {
        if (StringUtil.isBlank(responseBody)) {
            return null;
        }
        try {
            JSONObject error = new JSONObject(responseBody).optJSONObject("error");
            if (error == null) {
                return null;
            }
            String code = error.optString("code", null);
            return StringUtil.isBlank(code) || code.length() > 128 ? null : code;
        } catch (RuntimeException e) {
            return null;
        }
    }


    protected JSONObject callRequest(HttpUriRequestBase request, boolean parseResult) {
        if (request == null) {
            throw new InvalidAttributeValueException("Request not provided or empty");
        }
        LOG.ok("callRequest execution");
        String result = null;
        request.setHeader("ConsistencyLevel", "eventual");

        if (LOG.isOk()) {
            LOG.ok("Request method: {0}", request.getMethod());
        }
        if (getRequestUri(request).toString().contains("photo")){
            // this uri check is necessary otherwise inspecting of shadow w/o photo returns 404
            return callRequestPhoto(request);
        }
        if (getRequestUri(request).toString().contains("roleAssignments")){
            // this uri check is necessary otherwise inspecting of newly created user role assignments returns 404
            return roleAssignments(request);
        }
        ConnectorResponseResult response = executeRequest(request, true);
        processResponseErrors(response, false);
        if (response.getStatusCode() == 204) {
            LOG.ok("204 - No Content ");
            return null;
        } else if (response.getStatusCode() == 200 && !parseResult) {
            LOG.ok("200 - OK");
            return null;
        }

        result = new String(response.getBody(), StandardCharsets.UTF_8);
        if (!parseResult) {
            return null;
        }
        return new JSONObject(result);

    }

    private JSONObject roleAssignments(HttpUriRequestBase request) {
        int roleAssignmentsRetryCount = 0;
        do {
            ConnectorResponseResult response = executeRequest(request,false);
            if (response.getStatusCode() == 404) {
                roleAssignmentsRetryCount++;
                if (roleAssignmentsRetryCount >= this.configuration.getPostCreateReadMaxRetryCount()) {
                    processResponseErrors(response, true);
                    return null;
                }
            } else {
                processResponseErrors(response, false);
                if (response.getStatusCode() == 204) {
                    LOG.ok("204 - No Content ");
                    return null;
                }

                String result = new String(response.getBody(), StandardCharsets.UTF_8);
                return new JSONObject(result);
            }

            try {
                long sleepTime = this.configuration.getPostCreateReadRetryBaseDelayMs() * (1L << (roleAssignmentsRetryCount - 1));
                Thread.sleep(sleepTime);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        } while (roleAssignmentsRetryCount < this.configuration.getPostCreateReadMaxRetryCount());
        return null;
    }

    private JSONObject callRequestPhoto(HttpUriRequestBase request) {
        String result;

        ConnectorResponseResult response = executeRequest(request, false);
        if (response.getStatusCode() == 404){
            return new JSONObject(Collections.singletonMap("data", null));
        }
        else {
            processResponseErrors(response, false);
            result = java.util.Base64.getEncoder().encodeToString(response.getBody());
            return new JSONObject(Collections.singletonMap("data", result));
        }
    }

    public JSONObject callRequest(HttpUriRequestBase request, JSONObject json, Boolean parseResult) {
        LOG.info("request method: {0}", request.getMethod());

        byte[] jsonByte;
        try {
            jsonByte = json.toString().getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new ConnectorIOException("Failed to encode the request payload as UTF-8.", e);
        }
        request.setEntity(new org.apache.hc.core5.http.io.entity.ByteArrayEntity(jsonByte, ContentType.APPLICATION_JSON));
        // execute request
        ConnectorResponseResult response = executeRequest(request, true);
        processResponseErrors(response, false);
        int statusCode = response.getStatusCode();
        if (statusCode == 201) {
            LOG.ok("201 - Created");
        } else if (statusCode == 204) {
            LOG.ok("204 - no content");
        } else {
            LOG.info("statuscode - {0}", statusCode);
        }

        if (!parseResult) {
            return null;
        }

            String result = new String(response.getBody(), Charset.forName("ISO-8859-2"));
        return new JSONObject(result);
    }

    protected JSONObject executeGetRequest(String path, String customQuery, OperationOptions options) {
        LOG.info("executeGetRequest path {0}, customQuery {1}, options: {2}", path, customQuery, options);
        final URIBuilder uribuilder = createURIBuilder().setPath(path);

        if (customQuery != null) {
            uribuilder.setCustomQuery(customQuery);
            LOG.ok("setCustomQuery {0}", uribuilder);
        }

        URI uri = getUri(uribuilder);
        LOG.info("uri {0}", uri);
        HttpUriRequestBase request = new org.apache.hc.client5.http.classic.methods.HttpGet(uri);
        return callRequest(request, true);
    }

    // If the resource indicated by the "path" argument does not support paging, the "paging" argument must be false
    protected JSONArray executeListRequest(String path, String customQuery, OperationOptions options, boolean paging) {
        JSONArray value = new JSONArray();
        executeListRequest(path, customQuery, options, paging, (op, object) -> {
            value.put(object);
            return true;
        });
        return value;
    }

    // If the resource indicated by the "path" argument does not support paging, the "paging" argument must be false
    protected void executeListRequest(String path, String customQuery, OperationOptions options,
                                      boolean paging, ObjectProcessing.JSONObjectHandler handler) {
        LOG.info("executeGetRequest path {0}, customQuery {1}, options: {2}", path, customQuery, options);
        final URIBuilder uribuilder = createURIBuilder().setPath(path);

        StringBuilder query = new StringBuilder();
        if (customQuery != null) {
            query.append(customQuery);
        }

        if (paging) {
            String pageSize = configuration.getPageSize();
            if (StringUtil.isNotBlank(pageSize)) {
                if (customQuery != null) {
                    query.append("&");
                }
                query.append(TOP);
                query.append("=");
                query.append(pageSize);
            }
        }

        if (query.length() > 0) {
            uribuilder.setCustomQuery(query.toString());
            LOG.ok("setCustomQuery {0}", uribuilder);
        }

        URI uri = getUri(uribuilder);

        // Handle paging if the response contains @odata.nextLink
        do {
            HttpUriRequestBase request = new org.apache.hc.client5.http.classic.methods.HttpGet(uri);
            LOG.info("request {0}", request);

            final JSONObject response = callRequest(request, true);

            if (hasNextLink(response)) {
                String nextLink = getNextLink(response);
                LOG.info("nextLink: {0}", nextLink);
                uri = URI.create(nextLink);
            } else {
                LOG.info("No nextLink defined, final page");
                uri = null;
            }
            if (hasJSONArray(response)) {
                JSONArray jsonArray = getJSONArray(response);
                for (int i = 0; i < jsonArray.length(); i++) {
                    if (!handler.handle(options, jsonArray.getJSONObject(i))) {
                        return;
                    }
                }
            } else {
                LOG.info("nextLinkJson contained no value object or the object was null");
            }
        } while (uri != null);
    }

    private boolean hasJSONArray(JSONObject object) {
        return object.has("value") && object.get("value") != null;
    }

    private JSONArray getJSONArray(JSONObject object) {
        return object.getJSONArray("value");
    }

    private boolean hasNextLink(JSONObject object) {
        return object.has("@odata.nextLink") && object.getString("@odata.nextLink") != null && !object.getString("@odata.nextLink").isEmpty();
    }

    private String getNextLink(JSONObject object) {
        return object.getString("@odata.nextLink");
    }

    protected void callRequestNoContent(HttpUriRequestBase request, Set<Attribute> attributes, JSONObject jsonObject) {
        if (request == null) {
            throw new InvalidAttributeValueException("Request not provided or empty");
        }

        request.setEntity(new org.apache.hc.core5.http.io.entity.ByteArrayEntity(
                jsonObject.toString().getBytes(StandardCharsets.UTF_8), ContentType.APPLICATION_JSON));

        ConnectorResponseResult response = executeRequest(request, true);
        processResponseErrors(response, false);
        int statusCode = response.getStatusCode();
        if (statusCode == 204) {
            LOG.ok("204 - No content, Update was successful");
        } else {
            LOG.error("Not updated, statusCode: {0}", statusCode);
        }
    }

    private URI getRequestUri(HttpUriRequestBase request) {
        try {
            return request.getUri();
        } catch (URISyntaxException e) {
            throw new ConnectorException("Microsoft Graph request URI is invalid.", e);
        }
    }

    protected void callRequestNoContentNoJson(HttpUriRequestBase request, List<JSONObject> jsonObjects) {
        if (request == null) {
            throw new InvalidAttributeValueException("Request not provided or empty");
        }

        // Azure AD and SharePoint Online attributes cannot be updated together. Therefore, it is necessary to update them separately.
        // Reference: https://learn.microsoft.com/en-us/graph/api/user-update?view=graph-rest-1.0&tabs=http
        for (JSONObject jsonObject : jsonObjects) {
            request.setEntity(new org.apache.hc.core5.http.io.entity.ByteArrayEntity(
                    jsonObject.toString().getBytes(StandardCharsets.UTF_8), ContentType.APPLICATION_JSON));

            ConnectorResponseResult response = executeRequest(request, true);
            processResponseErrors(response, false);
            int statusCode = response.getStatusCode();
            if (statusCode == 204) {
                LOG.ok("204 - No content, Update was successful");
            } else {
                LOG.error("Not updated, statusCode: {0}", statusCode);
            }
        }
    }

    private SSLSocketFactory createCustomSSLSocketFactory() {
        SSLContext sslContext = createCustomSSLContext();
        return sslContext == null ? null : sslContext.getSocketFactory();
    }

    private SSLContext createCustomSSLContext() {

        LOG.ok("Initializing custom SSLSocketFactory method");


        SSLContext sslContext;
        try {

            TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trustManagerFactory.init((KeyStore) null);

            X509TrustManager defaultTm = null;

            for (TrustManager tm : trustManagerFactory.getTrustManagers()) {
                if (tm instanceof X509TrustManager) {
                    defaultTm = (X509TrustManager) tm;
                    break;
                }
            }

            X509TrustManager customManager = buildCustomManager(configuration.getPathToFailoverTrustStore());

            PolyTrustManager polyTrustManager;
            if(validateWithCustomAndDefaultTrust){

                polyTrustManager = new PolyTrustManager(defaultTm, customManager) ;
            } else {

                polyTrustManager = new PolyTrustManager(customManager) ;
            }


            LOG.info("Attempt to initialize custom SSL context, using custom trust manager");
            sslContext = SSLContext.getInstance("TLS");

            sslContext.init(null, new TrustManager[]{polyTrustManager}, null);

        } catch (IOException | NoSuchAlgorithmException | CertificateException | KeyStoreException | KeyManagementException e) {

            LOG.error("Exception while loading custom trustStore" + e);

            return null;
        }

        LOG.info("SSL context initialize, about to return custom SSL socket factory");
        return sslContext;
    }

    private X509TrustManager buildCustomManager(String path) throws KeyStoreException, IOException, CertificateException,
            NoSuchAlgorithmException {

        KeyStore keyStore = KeyStore.getInstance(KeyStore.getDefaultType());;

        FileInputStream trustStoreIs = new FileInputStream(path);

        /// Providing empty password ro read CA certificates
        keyStore.load(trustStoreIs, null);
        trustStoreIs.close();

        TrustManagerFactory trustManagerFactory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trustManagerFactory.init(keyStore);


        X509TrustManager customManager = null;
        for (TrustManager tm : trustManagerFactory.getTrustManagers()) {
            if (tm instanceof X509TrustManager) {
                customManager = (X509TrustManager) tm;
                break;
            }
        }

        return customManager;
    }

    public void close() {
        RuntimeException closeFailure = null;
        try {
            if (transport != null) {
                transport.close();
            }
        } catch (RuntimeException e) {
            closeFailure = e;
        } finally {
            tokenProvider.close();
        }
        if (closeFailure != null) {
            throw closeFailure;
        }
    }
}
