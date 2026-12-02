package com.evolveum.polygon.connector.msgraphapi;

import com.evolveum.polygon.connector.msgraphapi.util.ResourceQuery;
import org.apache.hc.client5.http.classic.methods.*;
import org.apache.hc.core5.net.URIBuilder;
import org.identityconnectors.framework.common.exceptions.AlreadyExistsException;
import org.identityconnectors.framework.common.exceptions.InvalidAttributeValueException;
import org.identityconnectors.framework.common.exceptions.OperationTimeoutException;
import org.identityconnectors.framework.common.objects.*;
import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class GroupProcessing extends ObjectProcessing {

    private final static String GROUPS = "/groups";
    private final static String USERS = "/users";
    private final static String ROLE_ASSIGNMENT = "/roleManagement/directory/roleAssignments";

    private static final String ATTR_ALLOWEXTERNALSENDERS = "allowExternalSenders";
    private static final String ATTR_AUTOSUBSCRIBENEWMEMBERS = "autoSubscribeNewMembers";
    private static final String ATTR_CLASSIFICATION = "classification";
    private static final String ATTR_CREATEDDATETIME = "createdDateTime";
    private static final String ATTR_DESCRIPTION = "description";
    private static final String ATTR_DISPLAYNAME = "displayName";
    private static final String ATTR_GROUPTYPES = "groupTypes";
    private static final String ATTR_MEMBERSHIPRULE = "membershipRule"; // Need Azure Active Directory Premium license for setting
    private static final String ATTR_MEMBERSHIPRULEPROCESSINGSTATE = "membershipRuleProcessingState"; // Need Azure Active Directory Premium license for update for setting
    private static final String ATTR_ID = "id";
    private static final String ATTR_ISSUBSCRIBEDBYMAIL = "isSubscribedByMail";
    private static final String ATTR_MAIL = "mail";
    private static final String ATTR_MAILENABLED = "mailEnabled";
    private static final String ATTR_MAILNICKNAME = "mailNickname";
    private static final String ATTR_ONPREMISESLASTSYNCDATETIME = "onPremisesLastSyncDateTime";
    private static final String ATTR_ONPREMISESSECURITYIDENTIFIER = "onPremisesSecurityIdentifier";
    private static final String ATTR_ONPREMISESSYNCENABLED = "onPremisesSyncEnabled";
    private static final String ATTR_PROXYADDRESSES = "proxyAddresses";
    private static final String ATTR_SECURITYENABLED = "securityEnabled";
    private static final String ATTR_UNSEENCOUNT = "unseenCount";
    private static final String ATTR_VISIBILITY = "visibility";
    private static final String ATTR_ISASSIGNABLETOROLE = "isAssignableToRole";
    private static final String ATTR_MEMBERS = "members";
    private static final String ATTR_OWNERS = "owners";
    private static final String ATTR_MEMBER_OF_ROLE = "memberOfRole";


    protected static final Set<String> EXCLUDE_ATTRS_OF_GROUP = Stream.of(
            ATTR_MEMBERS,
            ATTR_OWNERS,
            ATTR_MEMBER_OF_ROLE
    ).collect(Collectors.toSet());

    protected static final Set<String> UPDATABLE_MULTIPLE_VALUE_ATTRS_OF_GROUP = Stream.of(
            ATTR_GROUPTYPES
    ).collect(Collectors.toSet());

    public GroupProcessing(GraphEndpoint graphEndpoint) {
        super(graphEndpoint, ICFPostMapper.builder().build());
    }


    public void buildGroupObjectClass(SchemaBuilder schemaBuilder) {
        schemaBuilder.defineObjectClass(objectClassInfo());
    }

    @Override
    protected String type() {
        return ObjectClass.GROUP_NAME;
    }

    @Override
    protected ObjectClassInfo objectClassInfo() {
        ObjectClassInfoBuilder groupObjClassBuilder = new ObjectClassInfoBuilder();

        groupObjClassBuilder.setType(type());
        groupObjClassBuilder.setDescription("Microsoft Entra ID group");

        //required

        //Supports $filter and $orderby
        AttributeInfoBuilder attrDisplayName = new AttributeInfoBuilder(ATTR_DISPLAYNAME);
        attrDisplayName.setRequired(true).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrDisplayName.build());

        AttributeInfoBuilder attrMailEnabled = new AttributeInfoBuilder(ATTR_MAILENABLED);
        attrMailEnabled.setRequired(true).setType(Boolean.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrMailEnabled.build());

        //Supports $filter
        AttributeInfoBuilder attrMailNickname = new AttributeInfoBuilder(ATTR_MAILNICKNAME);
        attrMailNickname.setRequired(true).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrMailNickname.build());

        //$filter
        AttributeInfoBuilder attrSecurityEnabled = new AttributeInfoBuilder(ATTR_SECURITYENABLED);
        attrSecurityEnabled.setRequired(true).setType(Boolean.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrSecurityEnabled.build());


        //optional

        AttributeInfoBuilder attrAllowExternalSenders = new AttributeInfoBuilder(ATTR_ALLOWEXTERNALSENDERS);
        attrAllowExternalSenders.setRequired(false).setType(Boolean.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrAllowExternalSenders.build());

        AttributeInfoBuilder attrAutoSubscribeNewMembers = new AttributeInfoBuilder(ATTR_AUTOSUBSCRIBENEWMEMBERS);
        attrAutoSubscribeNewMembers.setRequired(false).setType(Boolean.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrAutoSubscribeNewMembers.build());

        AttributeInfoBuilder attrClassification = new AttributeInfoBuilder(ATTR_CLASSIFICATION);
        attrClassification.setRequired(false).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrClassification.build());

        AttributeInfoBuilder attrCreatedDateTime = new AttributeInfoBuilder(ATTR_CREATEDDATETIME);
        attrCreatedDateTime.setRequired(false)
                //.setType(Date.class)
                .setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrCreatedDateTime.build());

        AttributeInfoBuilder attrDescription = new AttributeInfoBuilder(ATTR_DESCRIPTION);
        attrDescription.setRequired(false).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrDescription.build());

        //Supports $filter
        AttributeInfoBuilder attrGroupTypes = new AttributeInfoBuilder(ATTR_GROUPTYPES);
        attrGroupTypes.setRequired(false).setType(String.class).setMultiValued(true).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrGroupTypes.build());

        AttributeInfoBuilder attrMembershipRule = new AttributeInfoBuilder(ATTR_MEMBERSHIPRULE);
        attrGroupTypes.setRequired(false).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrMembershipRule.build());

        AttributeInfoBuilder attrMembershipRuleProcessingState = new AttributeInfoBuilder(ATTR_MEMBERSHIPRULEPROCESSINGSTATE);
        attrGroupTypes.setRequired(false).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrMembershipRuleProcessingState.build());

        // Not nullable, Read-only.
        AttributeInfoBuilder attrId = new AttributeInfoBuilder(ATTR_ID);
        attrId.setRequired(false).setType(String.class).setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrId.build());

        AttributeInfoBuilder attrIsSubscribedByMail = new AttributeInfoBuilder(ATTR_ISSUBSCRIBEDBYMAIL);
        attrIsSubscribedByMail.setRequired(false).setType(Boolean.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrIsSubscribedByMail.build());

        //Read-only, supports $filter.
        AttributeInfoBuilder attrMail = new AttributeInfoBuilder(ATTR_MAIL);
        attrMail.setRequired(false).setType(String.class).setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrMail.build());

        //Read-only, supports $filter.
        AttributeInfoBuilder attrOnPremisesLastSyncDateTime = new AttributeInfoBuilder(ATTR_ONPREMISESLASTSYNCDATETIME);
        attrOnPremisesLastSyncDateTime.setRequired(false)
                //.setType(Date.class)
                .setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrOnPremisesLastSyncDateTime.build());

        //read-only
        AttributeInfoBuilder attrOnPremisesSecurityIdentifier = new AttributeInfoBuilder(ATTR_ONPREMISESSECURITYIDENTIFIER);
        attrOnPremisesSecurityIdentifier.setRequired(false).setType(String.class).setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrOnPremisesSecurityIdentifier.build());

        //Read-only, Supports $filter.
        AttributeInfoBuilder attrOnPremisesSyncEnabled = new AttributeInfoBuilder(ATTR_ONPREMISESSYNCENABLED);
        attrOnPremisesSyncEnabled.setRequired(false).setType(Boolean.class).setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrOnPremisesSyncEnabled.build());

        //Read-only, Not nullable, Supports $filter, multivalued
        AttributeInfoBuilder attrProxyAddresses = new AttributeInfoBuilder(ATTR_PROXYADDRESSES);
        attrProxyAddresses.setRequired(false).setType(String.class).setMultiValued(true).setCreateable(false).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrProxyAddresses.build());

        AttributeInfoBuilder attrUnseenCount = new AttributeInfoBuilder(ATTR_UNSEENCOUNT);
        attrUnseenCount.setRequired(false).setType(Integer.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrUnseenCount.build());

        AttributeInfoBuilder attrVisibility = new AttributeInfoBuilder(ATTR_VISIBILITY);
        attrVisibility.setRequired(false).setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrVisibility.build());

        AttributeInfoBuilder attrIsAssignableToRole = new AttributeInfoBuilder(ATTR_ISASSIGNABLETOROLE);
        attrIsAssignableToRole.setRequired(false).setType(Boolean.class).setCreateable(true).setUpdateable(false).setReadable(true);
        groupObjClassBuilder.addAttributeInfo(attrIsAssignableToRole.build());

        AttributeInfoBuilder attrMembers = new AttributeInfoBuilder(ATTR_MEMBERS);
        attrMembers.setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true).setMultiValued(true).setReturnedByDefault(false);
        groupObjClassBuilder.addAttributeInfo(attrMembers.build());

        AttributeInfoBuilder attrOwners = new AttributeInfoBuilder(ATTR_OWNERS);
        attrOwners.setType(String.class).setCreateable(true).setUpdateable(true).setReadable(true).setMultiValued(true).setReturnedByDefault(false);
        groupObjClassBuilder.addAttributeInfo(attrOwners.build());

        // directory extensions
        for (AttributeInfo extAttr : directoryExtensionSchema()) {
            groupObjClassBuilder.addAttributeInfo(extAttr);
        }

        AttributeInfoBuilder attrRoleMembers = new AttributeInfoBuilder(ATTR_MEMBER_OF_ROLE);
        attrRoleMembers.setRequired(false).setType(String.class).setMultiValued(true)
                .setCreateable(false).setUpdateable(false).setReadable(true)
                .setReturnedByDefault(false);
        groupObjClassBuilder.addAttributeInfo(attrRoleMembers.build());

        return groupObjClassBuilder.build();
    }

    private List<AttributeInfo> directoryExtensionSchema() {
        List<AttributeInfo> dirExtSchema = new ArrayList<>();
        if (getConfiguration().getGroupDirectoryExtensions() == null) {
            return dirExtSchema;
        }
        for (String ext : getConfiguration().getGroupDirectoryExtensions()) {
            String[] split = ext.split(";");
            LOG.ok("Adding directory extension {0}", ext);
            if (split.length != 4) {
                LOG.error("Invalid directory extension definition: {0}. Skipping.", ext);
                continue;
            }
            String name = split[0];
            String type = split[1];
            boolean multivalue = false;
            boolean required = false;
            if (split[2].toLowerCase().equals("true")) {
                multivalue = true;
            }
            if (split[3].toLowerCase().equals("true")) {
                required = true;
            }
            if (!name.startsWith("extension_")) {
                LOG.ok("extension prefix not found in name adding it to {0}", name);
                name = "extension_" + name;
            }
            switch (type.toLowerCase()) {
                case "string":
                    LOG.info("Adding string extension {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(String.class).setMultiValued(multivalue).setRequired(required).build());
                    break;
                case "boolean":
                    LOG.info("Adding boolean extension {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(Boolean.class).setMultiValued(false).setRequired(required).build());
                    break;
                case "integer":
                    LOG.info("Adding integer extension {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(Integer.class).setMultiValued(false).setRequired(required).build());
                    break;
                case "binary":
                    LOG.info("Adding binary extension {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(byte[].class).setMultiValued(multivalue).setRequired(required).build());
                    break;
                case "datetime":
                    // also to be handled as string
                    LOG.info("Adding datetime extension, processed as string {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(String.class).setMultiValued(multivalue).setRequired(required).build());
                    break;
                case "reference":
                    LOG.info("Adding reference extension, processed as string {0},{1},{2}", name,
                            multivalue ? "multivalued" : "single-value",
                            required ? "required" : "not required");
                    // also to be handled as string, possible association can be done in midpoint
                    dirExtSchema.add(new AttributeInfoBuilder(name)
                            .setType(String.class).setMultiValued(multivalue).setRequired(required).build());
                    break;
                default:
                    LOG.error("Invalid extension attribute type: {0}. Skipping.", type);
                    throw new InvalidAttributeValueException("Invalid extension attribute type: " + type);
            }
        }
        return dirExtSchema;
    }

    protected Uid createGroup(Set<Attribute> attributes) {
        LOG.info("Start createGroup, attributes: {0}", attributes);
        final GraphEndpoint endpoint = getGraphEndpoint();
        final URIBuilder uriBuilder = endpoint.createURIBuilder();

        AttributesValidator.builder()
                .withNonEmpty(ATTR_DISPLAYNAME, ATTR_MAILENABLED, ATTR_MAILNICKNAME, ATTR_SECURITYENABLED)
                .build().validate(attributes);

        uriBuilder.setPath(GROUPS);
        URI uri = endpoint.getUri(uriBuilder);
        LOG.info("Path: {0}", uri);
        HttpPost request = new HttpPost(uri);
        JSONObject jsonObject = buildLayeredAttributeJSON(attributes, EXCLUDE_ATTRS_OF_GROUP);
        String groupDisplayName = jsonObject.getString(getNameAttribute());

        // Tentatively create group with owners or members if present
        // When owners are not present the group is set as unmodifiable
        // For more information refer to https://learn.microsoft.com/en-us/graph/api/group-post-groups?view=graph-rest-1.0&tabs=http
        // This is valid for security group creation
        Attribute members = null;
        Attribute owners = null;
        for (Attribute attribute : attributes) {
            switch (attribute.getName()) {
                case ATTR_MEMBERS:
                    members = attribute;
                    break;
                case ATTR_OWNERS:
                    owners = attribute;
                    break;
            }
        }
        jsonObject = addIfExistsGroupAccountsToGroup(jsonObject, members, true);
        jsonObject = addIfExistsGroupAccountsToGroup(jsonObject, owners, false);


        // For historical reason, Groups are allowed to duplicate displayName (Reference: https://morgansimonsen.com/2016/06/28/azure-ad-allows-duplicate-group-names/).
        // However, Microsoft strives to avoid group created with duplicated names. For example, duplicate Group creation from the UI will result in an error.
        // Unfortunately, Microsoft Graph v1.0 does not perform duplicate name checking, so we have to implement here.
        //
        // Note: As Group creation is eventual consistency, the existence check here does not work well for
        // freshly created Groups and will result in the creation of duplicate Groups.
        // This is unavoidable due to the system design of Azure AD.
        // (Reference: https://github.com/MicrosoftDocs/azure-docs/issues/94121#issuecomment-1191792188)
        if (isExist(groupDisplayName)) {
            throw new AlreadyExistsException("Another object with the same value for property displayName already exists");
        }

        JSONObject jsonAnswer = endpoint.callRequest(request, jsonObject, true);

        String newUid = jsonAnswer.getString("id");
        LOG.info("The new Uid is {0} ", newUid);

        // It is necessary to wait until the group can be reliably found by its displayName,
        // i.e., until the synchronization on the Entra ID is fully completed.
        // Without this wait, there is a risk that connector will create the group multiple times
        // with the same displayName, due to temporary inconsistency.
        groupSyncFinishedCheck(groupDisplayName, endpoint.getConfiguration());

        return new Uid(newUid);
    }

    protected Set<AttributeDelta> updateGroup(Uid uid, Set<AttributeDelta> attrsDelta, OperationOptions options) {
        LOG.info("Start updateGroup, Uid: {0}, attrsDelta: {1}", uid, attrsDelta);
        final GraphEndpoint endpoint = getGraphEndpoint();

        List<String> oldSelectors = new ArrayList<>();
        AttributeDelta members = null;
        AttributeDelta owners = null;
        for (AttributeDelta delta : attrsDelta) {
            if (UPDATABLE_MULTIPLE_VALUE_ATTRS_OF_GROUP.contains(delta.getName())) {
                oldSelectors.add(delta.getName());
                continue;
            }
            if (delta.getName().startsWith("extension_")) {
                if (delta.getValuesToRemove() != null || delta.getValuesToAdd() != null) {
                    oldSelectors.add(delta.getName());
                    continue;
                }
            }
            switch (delta.getName()) {
                case ATTR_MEMBERS:
                    members = delta;
                    break;
                case ATTR_OWNERS:
                    owners = delta;
                    break;
            }
        }

        // When updating multiple value of the group entity, we need to fetch the current JSON array and merge it with requested delta
        // since Microsoft Graph API doesn't provide a way to patch the JSON array
        JSONObject oldJson = null;
        if (!oldSelectors.isEmpty()) {
            final String select = "$select=" + String.join(",", oldSelectors);

            oldJson = endpoint.executeGetRequest(GROUPS + "/" + uid.getUidValue() + "/", select, options);

            // Remove unrelated keys
            for (String key : oldJson.keySet()) {
                if (!UPDATABLE_MULTIPLE_VALUE_ATTRS_OF_GROUP.contains(key)) {
                    oldJson.remove(key);
                }
            }
        }

        // Update group resource
        final URIBuilder uriBuilder = endpoint.createURIBuilder();
        uriBuilder.setPath(GROUPS + "/" + uid.getUidValue());
        URI uri = endpoint.getUri(uriBuilder);
        LOG.info("Path: {0}", uri);
        HttpPatch request = new HttpPatch(uri);
        List<JSONObject> attributeList = buildLayeredAttribute(oldJson, attrsDelta, EXCLUDE_ATTRS_OF_GROUP, Collections.emptySet());
        endpoint.callRequestNoContentNoJson(request, attributeList);

        // Update other resources if necessary
        addOrRemoveMember(uid, members, GROUPS);
        addOrRemoveOwner(uid, owners, GROUPS);

        return null;
    }

    private void groupSyncFinishedCheck(String displayName, MSGraphConfiguration configuration) {
        int getGroupByNameRetryCount = 0;
        do {
            if (isExist(displayName)) {
                LOG.ok("Group with displayName {0} FOUND in createOp, retry count: {1}", displayName, getGroupByNameRetryCount);
                return;
            } else {
                getGroupByNameRetryCount++;
                try {
                    long sleepTime = configuration.getPostCreateReadRetryBaseDelayMs() * (1L << (getGroupByNameRetryCount - 1));
                    LOG.warn("Group with displayName {0} NOT found in createOp at loop iteration: {1}. Retrying after {2} ms", displayName, getGroupByNameRetryCount - 1, sleepTime);
                    Thread.sleep(sleepTime);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        } while (getGroupByNameRetryCount < configuration.getPostCreateReadMaxRetryCount());

        throw new OperationTimeoutException("Maximum retry attempts '" + configuration.getPostCreateReadMaxRetryCount() + "' were exceeded!. Couldn't find freshly created group in createOp.");
    }

    protected boolean isExist(String displayName) {
        final GraphEndpoint endpoint = getGraphEndpoint();
        final String query = new StringBuilder()
                .append("$filter=")
                .append(getNameAttribute())
                .append(" eq '")
                .append(displayName.replace("'", "''"))
                .append("'")
                .append("&$select=")
                .append(getNameAttribute())
                .append("&$top=1")
                .toString();
        // Use "paging = false" with customQuery contains "$top=1" here since we want to check its existence only
        final JSONArray groups = endpoint.executeListRequest(GROUPS, query, null, false);

        if (groups.isEmpty()) {
            return false;
        }
        String s = groups.getJSONObject(0).getString(getNameAttribute());
        return displayName.equalsIgnoreCase(s);
    }

    protected void delete(Uid uid) {
        if (uid == null) {
            throw new InvalidAttributeValueException("uid not provided");
        }
        HttpDelete request;
        URI uri = null;

        final GraphEndpoint endpoint = getGraphEndpoint();
        final URIBuilder uriBuilder = endpoint.createURIBuilder();
        uriBuilder.setPath(GROUPS + "/" + uid.getUidValue());
        uri = endpoint.getUri(uriBuilder);
        LOG.info("Path: {0}", uri);
        request = new HttpDelete(uri);
        if (endpoint.callRequest(request, false) == null) {
            LOG.info("Deleted group with Uid {0}", uid.getUidValue());
        }

    }

    protected void addOrRemoveMember(Uid uid, AttributeDelta attrDelta, String path) {
        if (attrDelta == null) {
            return;
        }

        LOG.info("addOrRemoveMember {0} , {1} , {2}", uid, attrDelta, path);
        StringBuilder sbPath = new StringBuilder();
        sbPath.append(path).append("/").append(uid.getUidValue()).append("/" + ATTR_MEMBERS);

        LOG.info("path: {0}", sbPath);

        List<Object> removeValues = attrDelta.getValuesToRemove();
        groupProcessRemove(sbPath, removeValues);

        List<Object> addValues = attrDelta.getValuesToAdd();
        if (addValues != null && !addValues.isEmpty()) {
            sbPath.append("/").append("$ref");
            for (Object addValue : addValues) {
                if (addValue != null) {

                    JSONObject json = new JSONObject();
                    String userID = (String) addValue;

                    String addToJson = "https://graph.microsoft.com/v1.0/directoryObjects/" + userID;
                    //POST https://graph.microsoft.com/v1.0/groups/{id}/members/$ref
                    //json.put(ATTR_ID, userID);
                    json.put("@odata.id", addToJson);
                    LOG.ok("json: {0}", json);
                    postRequestNoContent(sbPath.toString(), json);
                }
            }
        }
    }

    public void addOrRemoveOwner(Uid uid, AttributeDelta attrDelta, String path) {
        if (attrDelta == null) {
            return;
        }

        LOG.info("add owner to group or remove ");
        StringBuilder sbPath = new StringBuilder();
        sbPath.append(path).append("/").append(uid.getUidValue()).append("/" + ATTR_OWNERS);


        List<Object> addValues = attrDelta.getValuesToAdd();
        List<Object> removeValues = attrDelta.getValuesToRemove();

        if (addValues != null && !addValues.isEmpty()) {
            sbPath.append("/").append("$ref");
            for (Object addValue : addValues) {
                if (addValue != null) {

                    JSONObject json = new JSONObject();
                    String userID = (String) addValue;
                    //"@odata.id": "https://graph.microsoft.com/v1.0/users/{id}"
                    String addToJson = "https://graph.microsoft.com/v1.0/users/" + userID;
                    //POST https://graph.microsoft.com/v1.0/groups/{id}/owners/$ref
                    //json.put(ATTR_ID, userID);
                    json.put("@odata.id", addToJson);
                    LOG.ok("json: {0}", json);
                    postRequestNoContent(sbPath.toString(), json);
                }
            }
        }
        LOG.info("sbPath : {0} ; removeValues {1}", sbPath, removeValues);
        groupProcessRemove(sbPath, removeValues);
    }

    private void postRequestNoContent(String path, JSONObject json) {
        LOG.info("path: {0} , json {1}, ", path, json);
        final GraphEndpoint endpoint = getGraphEndpoint();
        final URIBuilder uriBuilder = endpoint.createURIBuilder().setPath(path);
        final URI uri = endpoint.getUri(uriBuilder);
        LOG.info("uri {0}", uri);


        HttpPost request;
        LOG.info("HTTP POST request");

        request = new HttpPost(uri);
        LOG.info("create true - HTTP POST {0}", uri);
        endpoint.callRequestNoContent(request, null, json);
    }


    private void groupProcessRemove(StringBuilder sbPath, List<Object> removeValues) {
        if (removeValues != null && !removeValues.isEmpty()) {
            for (Object removeValue : removeValues) {
                if (removeValue != null) {

                    String userID = (String) removeValue;
                    LOG.info("executeDeleteOperation userId: {0} , sbPath: {1} ", userID, sbPath);
                    executeDeleteOperation(new Uid(userID), sbPath.toString());
                }
            }
        }
    }

    private void executeDeleteOperation(Uid uid, String path) {
        LOG.info("Delete object, Uid: {0}, Path: {1}", uid, path);

        final GraphEndpoint endpoint = getGraphEndpoint();
        final URIBuilder uriBuilder = endpoint.createURIBuilder();
        uriBuilder.setPath(path + "/" + uid.getUidValue() + "/$ref");

        LOG.info("Uri for delete: {0}", uriBuilder);

        final URI uri = endpoint.getUri(uriBuilder);
        final HttpDelete request = new HttpDelete(uri);
        endpoint.callRequest(request, false);
    }


    public void executeQueryForGroup(ResourceQuery translatedQuery, Boolean fetchSpecific, ResultsHandler handler, OperationOptions options) {
        LOG.ok("Processing executeQuery operation for the objectClass {0}", ObjectClass.GROUP_NAME);
        final GraphEndpoint endpoint = getGraphEndpoint();

        String query = null;
        Boolean fetchAll = false;

        if (translatedQuery != null) {

            query = translatedQuery.toString();

            if (query != null && !query.isEmpty()) {

            } else {
                if (translatedQuery.hasIdOrMembershipExpression()) {
                    query = translatedQuery.getIdOrMembershipExpression();
                } else {

                    fetchAll = true;
                }

            }

        } else {

            fetchAll = true;

        }

        if (!fetchAll) {

            if (fetchSpecific) {
                LOG.info("Fetching object info for object: {0}", query);

                StringBuilder sbPath = new StringBuilder();

                sbPath.append(GROUPS).append("/").append(query);
                JSONObject group = endpoint.executeGetRequest(sbPath.toString(), null, options);
                handleJSONObject(options, group, handler);
            } else {

                if (translatedQuery.hasIdOrMembershipExpression()) {

                    LOG.ok("The constructed filter to be used: {0}", query);
                    endpoint.executeListRequest(translatedQuery.getIdOrMembershipExpression(), query, options, true,
                            createJSONObjectHandler(handler));

                } else {

                    LOG.ok("The constructed filter about to being used: {0}", query);
                    endpoint.executeListRequest(GROUPS, query, options, true, createJSONObjectHandler(handler));
                }
            }

        } else {

            LOG.info("Empty query, returning full list of objects for the {0} object class", ObjectClass.GROUP_NAME);

            endpoint.executeListRequest(GROUPS, null, options, true, createJSONObjectHandler(handler));
        }
    }

    /**
     * Query a group's members, add them to the group's JSON attributes (multivalue)
     *
     * @param group Group to query for (JSON object resulting from previous API call)
     * @return Original JSON, enriched with member information
     */
    private JSONObject saturateGroupMembership(JSONObject group) {
        final GraphEndpoint endpoint = getGraphEndpoint();
        final String uid = group.getString(ATTR_ID);

        //get list of group members
        final String memberQuery = new StringBuilder()
                .append(GROUPS).append("/").append(uid).append("/")
                .append(ATTR_MEMBERS).toString();
        final JSONArray groupMembers = endpoint.executeListRequest(memberQuery, "$select=id,userPrincipalName", null, true);
        group.put(ATTR_MEMBERS, getJSONArray(groupMembers, "id"));

        return group;
    }

    /**
     * Query a group's owners, add them to the group's JSON attributes (multivalue)
     *
     * @param group Group to query for (JSON object resulting from previous API call)
     * @return Original JSON, enriched with owner information
     */
    private JSONObject saturateGroupOwnership(JSONObject group) {
        final GraphEndpoint endpoint = getGraphEndpoint();
        final String uid = group.getString(ATTR_ID);

        //get list of group owners
        final String ownerQuery = new StringBuilder()
                .append(GROUPS).append("/").append(uid).append("/")
                .append(ATTR_OWNERS).toString();
        final JSONArray groupOwners = endpoint.executeListRequest(ownerQuery, "$select=id,userPrincipalName", null, true);
        group.put(ATTR_OWNERS, getJSONArray(groupOwners, "id"));

        return group;
    }

    /**
     * Query a group's roles, add them to the group's JSON attributes (multivalue)
     *
     * @param group Group to query for (JSON object resulting from previous API call)
     * @return Original JSON, enriched with roles information
     */
    private JSONObject saturateGroupRoleMembership(JSONObject group) {
        final GraphEndpoint endpoint = getGraphEndpoint();
        final String uid = group.getString(ATTR_ID);

        LOG.info("[GET] - saturateRoleMembership(), for group with UID: {0}", uid);

        final String customQuery = "$expand=roleDefinition&$select=roleDefinitionId&$filter=principalId eq '" + uid + "'";
        final JSONArray groupMembership = endpoint.executeListRequest(ROLE_ASSIGNMENT, customQuery, null, true);
        group.put(ATTR_MEMBER_OF_ROLE, getJSONArray(groupMembership, "roleDefinitionId"));
        return group;
    }

    /**
     * Adds group accounts to the group JSON Object. Decides upon members or owners based on @param isMembers.
     *
     * @param group     Original group object to extend with owners or members account ids
     * @param accounts  Attribute of account ids
     * @param isMembers Flag to determine whether to add members or owners
     * @return JSONObject of group with respective owners or members key.
     */
    private JSONObject addIfExistsGroupAccountsToGroup(JSONObject group, Attribute accounts, boolean isMembers) {
        if (accounts == null) {
            return group;
        }
        final GraphEndpoint endpoint = getGraphEndpoint();

        JSONArray json = new JSONArray();
        accounts.getValue().forEach(it -> {
            final String ownerQuery = USERS + "/" + it.toString();
            try {
                json.put(endpoint.getUri(endpoint.createURIBuilder().setPath(ownerQuery)).toString());
            } catch (Exception e) {
                // Unable to create an URI from member
            }
        });
        String key = isMembers ? "members@odata.bind" : "owners@odata.bind";

        group.put(key, json);
        return group;
    }

    @Override
    protected boolean handleJSONObject(OperationOptions options, JSONObject group, ResultsHandler handler) {
        LOG.ok("handleJSONObject");
        if (shouldSaturate(options, ObjectClass.GROUP_NAME, ATTR_MEMBERS)) {
            group = saturateGroupMembership(group);
        }

        if (shouldSaturate(options, ObjectClass.GROUP_NAME, ATTR_OWNERS)) {
            group = saturateGroupOwnership(group);
        }

        if (shouldSaturate(options, ObjectClass.GROUP_NAME, ATTR_MEMBER_OF_ROLE)) {
            group = saturateGroupRoleMembership(group);
        }

        ConnectorObjectBuilder builder = convertGroupJSONObjectToConnectorObject(group);

        incompleteIfNecessary(options, ObjectClass.GROUP_NAME, ATTR_MEMBERS, builder);
        incompleteIfNecessary(options, ObjectClass.GROUP_NAME, ATTR_OWNERS, builder);
        incompleteIfNecessary(options, ObjectClass.GROUP_NAME, ATTR_MEMBER_OF_ROLE, builder);

        final ConnectorObject connectorObject = builder.build();
        LOG.ok("handleJSONObject, group: {0}, \n\tconnectorObject: {1}", group.get("id"), connectorObject);
        return handler.handle(connectorObject);
    }

    private ConnectorObjectBuilder convertGroupJSONObjectToConnectorObject(JSONObject group) {
        LOG.ok("convertGroupJSONObjectToConnectorObject execution");
        ConnectorObjectBuilder builder = new ConnectorObjectBuilder();
        builder.setObjectClass(ObjectClass.GROUP);

        getUIDIfExists(group, ATTR_ID, builder);
        getNAMEIfExists(group, ATTR_DISPLAYNAME, builder);

        getIfExists(group, ATTR_DISPLAYNAME, String.class, builder);
        getIfExists(group, ATTR_DESCRIPTION, String.class, builder);
        getMultiIfExists(group, ATTR_GROUPTYPES, builder);
        getIfExists(group, ATTR_MEMBERSHIPRULE, String.class, builder);
        getIfExists(group, ATTR_MEMBERSHIPRULEPROCESSINGSTATE, String.class, builder);
        getIfExists(group, ATTR_MAIL, String.class, builder);
        getIfExists(group, ATTR_MAILENABLED, Boolean.class, builder);
        getIfExists(group, ATTR_MAILNICKNAME, String.class, builder);
        getIfExists(group, ATTR_ONPREMISESLASTSYNCDATETIME, String.class, builder);
        getIfExists(group, ATTR_ONPREMISESSECURITYIDENTIFIER, String.class, builder);
        getIfExists(group, ATTR_ONPREMISESSYNCENABLED, Boolean.class, builder);
        getMultiIfExists(group, ATTR_PROXYADDRESSES, builder);
        getIfExists(group, ATTR_SECURITYENABLED, Boolean.class, builder);
        getIfExists(group, ATTR_VISIBILITY, String.class, builder);
        getIfExists(group, ATTR_CREATEDDATETIME, String.class, builder);
        getIfExists(group, ATTR_CLASSIFICATION, String.class, builder);
        getIfExists(group, ATTR_ISASSIGNABLETOROLE, Boolean.class, builder);

        getIfExists(group, ATTR_ALLOWEXTERNALSENDERS, Boolean.class, builder);
        getIfExists(group, ATTR_AUTOSUBSCRIBENEWMEMBERS, Boolean.class, builder);
        getIfExists(group, ATTR_ISSUBSCRIBEDBYMAIL, Boolean.class, builder);
        getIfExists(group, ATTR_UNSEENCOUNT, Integer.class, builder);

        getMultiIfExists(group, ATTR_MEMBERS, builder);
        getMultiIfExists(group, ATTR_OWNERS, builder);
        getMultiIfExists(group, ATTR_MEMBER_OF_ROLE, builder);

        for (AttributeInfo extAttr : directoryExtensionSchema()) {
            if (extAttr.isMultiValued()) {
                getMultiIfExists(group, extAttr.getName(), builder);
            } else {
                getIfExists(group, extAttr.getName(), extAttr.getType(), builder);
            }
        }

        return builder;
    }

    public String getNameAttribute() {

        return ATTR_DISPLAYNAME;
    }

    public String getUIDAttribute() {

        return ATTR_ID;
    }

}
