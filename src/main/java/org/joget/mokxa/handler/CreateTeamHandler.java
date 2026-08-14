package org.joget.mokxa.handler;

import org.joget.mokxa.service.EmailToUserIdResolver;
import org.joget.mokxa.service.GraphApiClient;
import org.joget.mokxa.service.GraphApiClient.GraphResponse;
import org.joget.mokxa.util.DebugLogger;

import java.util.HashMap;
import java.util.Map;

public class CreateTeamHandler {
    private static final String GRAPH_BASE_URL = "https://graph.microsoft.com/v1.0";
    private static final int POLL_INTERVAL_MS = 3000;
    private static final int MAX_POLL_ATTEMPTS = 60;

    public static Map<String, String> execute(Map properties, String token) throws Exception {
        DebugLogger.info(CreateTeamHandler.class.getName(), "Create team flow started");
        String teamName = (String) properties.get("teamDisplayName");
        String teamDesc = (String) properties.get("teamDescription");
        String firstChannel = (String) properties.get("firstChannelName");
        String ownerEmail = (String) properties.get("ownerEmail");

        if (teamName == null || teamName.trim().isEmpty()) {
            throw new Exception("Team Display Name is required");
        }
        if (ownerEmail == null || ownerEmail.trim().isEmpty()) {
            throw new Exception("Owner Email is required");
        }

        DebugLogger.info(CreateTeamHandler.class.getName(), "Resolving owner user id for email: " + ownerEmail);
        String ownerId = EmailToUserIdResolver.resolve(ownerEmail, token);
        if (firstChannel == null || firstChannel.trim().isEmpty()) {
            firstChannel = "General";
            DebugLogger.info(CreateTeamHandler.class.getName(), "First channel not provided. Using default: General");
        }

        String json = buildTeamJson(teamName, teamDesc, firstChannel, ownerId);
        GraphResponse createResponse = GraphApiClient.postWithResponse("https://graph.microsoft.com/v1.0/teams", json, token);
        DebugLogger.info(CreateTeamHandler.class.getName(), "Create team response status: " + createResponse.getStatusCode());
        String teamId = resolveTeamId(createResponse, token);

        Map<String, String> result = new HashMap<>();
        result.put("team.id", teamId);
        result.put("team.displayName", teamName);
        result.put("user.id", ownerId);
        result.put("user.email", ownerEmail);

        DebugLogger.info(CreateTeamHandler.class.getName(), "Team created: " + teamName);
        return result;
    }

    private static String buildTeamJson(String name, String desc, String firstChannel, String ownerId) {
        return "{"
                + "\"template@odata.bind\":\"https://graph.microsoft.com/v1.0/teamsTemplates('standard')\","
                + "\"displayName\":\"" + escapeJson(name) + "\","
                + "\"description\":\"" + escapeJson(desc) + "\","
                + "\"firstChannelName\":\"" + escapeJson(firstChannel) + "\","
                + "\"members\":["
                + "{"
                + "\"@odata.type\":\"#microsoft.graph.aadUserConversationMember\","
                + "\"roles\":[\"owner\"],"
                + "\"user@odata.bind\":\"https://graph.microsoft.com/v1.0/users('" + ownerId + "')\""
                + "}"
                + "]"
                + "}";
    }

    private static String resolveTeamId(GraphResponse createResponse, String token) throws Exception {
        if (createResponse.getStatusCode() == 202) {
            DebugLogger.info(CreateTeamHandler.class.getName(), "Team creation accepted asynchronously. Starting operation polling.");
            return pollForTeamId(createResponse, token);
        }

        String body = createResponse.getBody();
        String teamId = extractValue(body, "id");
        if (teamId == null || teamId.isEmpty()) {
            throw new Exception("Create team succeeded but response does not contain team id.");
        }
        return teamId;
    }

    private static String pollForTeamId(GraphResponse createResponse, String token) throws Exception {
        String operationUrl = createResponse.getHeader("Location");
        if (operationUrl == null || operationUrl.isEmpty()) {
            operationUrl = createResponse.getHeader("Content-Location");
        }
        if (operationUrl == null || operationUrl.isEmpty()) {
            throw new Exception("Team creation returned 202 but no operation URL found in headers.");
        }
        operationUrl = toAbsoluteGraphUrl(operationUrl);

        DebugLogger.info(CreateTeamHandler.class.getName(), "Polling team operation URL: " + operationUrl);

        for (int attempt = 1; attempt <= MAX_POLL_ATTEMPTS; attempt++) {
            GraphResponse operationResponse;
            try {
                operationResponse = GraphApiClient.getWithResponse(operationUrl, token);
            } catch (Exception e) {
                if (isRetryableOperationLookupError(e)) {
                    DebugLogger.warn(CreateTeamHandler.class.getName(),
                            "Team operation not available yet (attempt " + attempt + "), retrying...");
                    Thread.sleep(POLL_INTERVAL_MS);
                    continue;
                }
                throw e;
            }
            String operationBody = operationResponse.getBody();
            String status = extractValue(operationBody, "status");
            if (status == null || status.isEmpty()) {
                status = "unknown";
            }

            DebugLogger.info(CreateTeamHandler.class.getName(), "Team operation status (attempt " + attempt + "): " + status);

            if ("succeeded".equalsIgnoreCase(status)) {
                String targetResourceLocation = extractValue(operationBody, "targetResourceLocation");
                if (targetResourceLocation != null && !targetResourceLocation.isEmpty()) {
                    DebugLogger.info(CreateTeamHandler.class.getName(), "Target resource location: " + targetResourceLocation);
                    String teamId = extractTeamIdFromUrl(targetResourceLocation);
                    if (teamId != null && !teamId.isEmpty()) {
                        DebugLogger.info(CreateTeamHandler.class.getName(), "Resolved team id from target resource location: " + teamId);
                        return teamId;
                    }
                }

                String teamId = extractValue(operationBody, "id");
                if (teamId != null && !teamId.isEmpty()) {
                    DebugLogger.warn(CreateTeamHandler.class.getName(), "Falling back to operation id as team id: " + teamId);
                    return teamId;
                }
                throw new Exception("Team operation succeeded but no team id could be resolved.");
            }

            if ("failed".equalsIgnoreCase(status)) {
                throw new Exception("Team creation operation failed. Response: " + operationBody);
            }

            Thread.sleep(POLL_INTERVAL_MS);
        }

        throw new Exception("Team creation accepted but did not complete within timeout.");
    }

    private static boolean isRetryableOperationLookupError(Exception e) {
        if (e == null || e.getMessage() == null) {
            return false;
        }
        String message = e.getMessage();
        return message.contains("Graph API error: 404")
                && (message.contains("Operation id not found")
                || message.contains("\"code\":\"NotFound\"")
                || message.contains("\"code\":\"ItemNotFound\""));
    }

    private static String extractValue(String json, String key) {
        if (json == null || json.isEmpty()) {
            return null;
        }
        String search = "\"" + key + "\":\"";
        int index = json.indexOf(search);
        if (index < 0) {
            return null;
        }
        int start = index + search.length();
        int end = json.indexOf("\"", start);
        if (end < 0) {
            return null;
        }
        return json.substring(start, end);
    }

    private static String extractTeamIdFromUrl(String targetResourceLocation) {
        if (targetResourceLocation == null || targetResourceLocation.isEmpty()) {
            return null;
        }
        int start = targetResourceLocation.indexOf("teams('");
        if (start >= 0) {
            start += "teams('".length();
            int end = targetResourceLocation.indexOf("')", start);
            if (end > start) {
                return targetResourceLocation.substring(start, end);
            }
        }
        int lastSlash = targetResourceLocation.lastIndexOf('/');
        if (lastSlash >= 0 && lastSlash + 1 < targetResourceLocation.length()) {
            return targetResourceLocation.substring(lastSlash + 1);
        }
        return null;
    }

    private static String toAbsoluteGraphUrl(String operationUrl) {
        if (operationUrl == null || operationUrl.isEmpty()) {
            return operationUrl;
        }
        if (operationUrl.startsWith("http://") || operationUrl.startsWith("https://")) {
            return operationUrl;
        }
        if (operationUrl.startsWith("/v1.0/")) {
            return "https://graph.microsoft.com" + operationUrl;
        }
        if (operationUrl.startsWith("/")) {
            return GRAPH_BASE_URL + operationUrl;
        }
        return GRAPH_BASE_URL + "/" + operationUrl;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}