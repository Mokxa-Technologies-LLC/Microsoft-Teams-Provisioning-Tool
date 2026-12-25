package org.joget.mokxa.handler;

import org.joget.mokxa.service.GraphApiClient;
import org.joget.mokxa.util.DebugLogger;
import org.joget.mokxa.util.TeamIdUtil;

import java.net.URLEncoder;
import java.util.HashMap;
import java.util.Map;

public class CreateTabHandler {

    public static Map<String, String> execute(Map properties, String token) throws Exception {
        DebugLogger.info(CreateTabHandler.class.getName(), "Create tab flow started");

        String teamId = (String) properties.get("tabTeamId");
        String channelId = (String) properties.get("tabChannelId");
        String displayName = (String) properties.get("tabDisplayName");

        if (teamId == null || teamId.trim().isEmpty()) {
            throw new Exception("Team ID is required");
        }
        teamId = TeamIdUtil.require(teamId);
        if (channelId == null || channelId.trim().isEmpty()) {
            throw new Exception("Channel ID is required");
        }
        if (displayName == null || displayName.trim().isEmpty()) {
            throw new Exception("Tab Display Name is required");
        }

        // Determine content URL and website URL
        boolean useBuilder = "true".equals(properties.get("tabUseUrlBuilder"));
        String contentUrl;
        String websiteUrl = "";

        if (useBuilder) {
            String siteId = (String) properties.get("tabSharePointSiteId");
            String driveId = (String) properties.get("tabDriveId");
            String folderPath = (String) properties.get("tabFolderPath");

            if (siteId == null || siteId.trim().isEmpty()) {
                throw new Exception("SharePoint Site ID is required when using URL builder");
            }
            if (driveId == null || driveId.trim().isEmpty()) {
                throw new Exception("Drive ID is required when using URL builder");
            }
            if (folderPath == null || folderPath.trim().isEmpty()) {
                throw new Exception("Folder Path is required when using URL builder");
            }

            // Get drive's web URL from Graph
            String driveWebUrl = getDriveWebUrl(siteId, driveId, token);
            // Append folder path (URL encode)
            String encodedFolder = encodePathSegments(folderPath);
            contentUrl = appendToUrl(driveWebUrl, encodedFolder);
            websiteUrl=contentUrl;
            DebugLogger.info(CreateTabHandler.class.getName(), "Built content URL: " + contentUrl);
        } else {
            contentUrl = (String) properties.get("tabContentURL");
            if (contentUrl == null || contentUrl.trim().isEmpty()) {
                throw new Exception("Content URL is required when not using URL builder");
            }
            websiteUrl = (String) properties.get("tabContentURL");
            if (websiteUrl == null || websiteUrl.trim().isEmpty()) {
                websiteUrl = contentUrl;
            }
        }

        String url = "https://graph.microsoft.com/v1.0/teams/" + teamId + "/channels/" + channelId + "/tabs";
        String json = buildTabJson(displayName, contentUrl, websiteUrl);

        DebugLogger.info(CreateTabHandler.class.getName(), "Creating tab in team " + teamId + ", channel " + channelId);
        String response = GraphApiClient.post(url, json, token);

        Map<String, String> result = new HashMap<>();
        String tabId = extractValue(response, "id");
        if (tabId == null || tabId.isEmpty()) {
            DebugLogger.warn(CreateTabHandler.class.getName(), "Tab creation succeeded but response missing id");
        } else {
            result.put("tab.id", tabId);
            DebugLogger.info(CreateTabHandler.class.getName(), "Tab created with id: " + tabId);
        }

        result.put("tab.displayName", displayName);
        result.put("tab.webUrl", extractValue(response, "webUrl"));
        DebugLogger.info(CreateTabHandler.class.getName(), "Tab created: " + displayName);
        return result;
    }

    private static String getDriveWebUrl(String siteId, String driveId, String token) throws Exception {
        // Graph API: GET /sites/{siteId}/drives/{driveId}
        String url = "https://graph.microsoft.com/v1.0/sites/" + siteId + "/drives/" + driveId;
        DebugLogger.info(CreateTabHandler.class.getName(), "Fetching drive info: " + url);
        String response = GraphApiClient.get(url, token);
        String webUrl = extractValue(response, "webUrl");
        if (webUrl == null || webUrl.isEmpty()) {
            throw new Exception("Drive webUrl not found in response: " + response);
        }
        DebugLogger.info(CreateTabHandler.class.getName(), "Drive webUrl: " + webUrl);
        return webUrl;
    }

    private static String appendToUrl(String baseUrl, String path) {
        if (baseUrl == null) return "";
        if (path == null || path.isEmpty()) return baseUrl;
        // Remove trailing slash from baseUrl if present
        while (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        // Ensure path doesn't start with slash
        if (path.startsWith("/")) {
            path = path.substring(1);
        }
        return baseUrl + "/" + path;
    }

    private static String encodePathSegments(String path) {
        if (path == null) return "";
        String[] segments = path.split("/");
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < segments.length; i++) {
            if (i > 0) result.append("/");
            result.append(urlEncode(segments[i]));
        }
        return result.toString();
    }

    private static String urlEncode(String s) {
        if (s == null) return "";
        try {
            return URLEncoder.encode(s, "UTF-8")
                    .replace("+", "%20")
                    .replace("%2F", "/");
        } catch (Exception e) {
            return s;
        }
    }

    private static String buildTabJson(String displayName, String contentUrl, String websiteUrl) {
        return "{"
                + "\"displayName\":\"" + escapeJson(displayName) + "\","
                + "\"teamsApp@odata.bind\":\"https://graph.microsoft.com/v1.0/appCatalogs/teamsApps/com.microsoft.teamspace.tab.web\","
                + "\"configuration\":{"
                + "\"contentUrl\":\"" + escapeJson(contentUrl) + "\","
                + "\"websiteUrl\":\"" + escapeJson(websiteUrl) + "\""
                + "}"
                + "}";
    }

    private static String extractValue(String json, String key) {
        if (json == null || json.isEmpty()) return null;
        String search = "\"" + key + "\":\"";
        int index = json.indexOf(search);
        if (index < 0) return null;
        int start = index + search.length();
        int end = json.indexOf("\"", start);
        if (end < 0) return null;
        return json.substring(start, end);
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}