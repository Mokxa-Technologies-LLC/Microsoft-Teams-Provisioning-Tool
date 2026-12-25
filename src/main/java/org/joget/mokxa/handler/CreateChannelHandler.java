package org.joget.mokxa.handler;

import org.joget.mokxa.service.GraphApiClient;
import org.joget.mokxa.util.DebugLogger;
import org.joget.mokxa.util.TeamIdUtil;

import java.util.HashMap;
import java.util.Map;

public class CreateChannelHandler {

    public static Map<String, String> execute(Map properties, String token) throws Exception {
        DebugLogger.info(CreateChannelHandler.class.getName(), "Create channel flow started");
        String teamId = (String) properties.get("teamId");
        String channelName = (String) properties.get("channelDisplayName");
        String channelDesc = (String) properties.get("channelDescription");

        if (teamId == null || teamId.trim().isEmpty()) {
            throw new Exception("Team ID is required");
        }
        teamId = TeamIdUtil.require(teamId);
        if (channelName == null || channelName.trim().isEmpty()) {
            throw new Exception("Channel Display Name is required");
        }

        String json = buildChannelJson(channelName, channelDesc);
        String url = "https://graph.microsoft.com/v1.0/teams/" + teamId + "/channels";
        DebugLogger.info(CreateChannelHandler.class.getName(), "Creating channel under team id: " + teamId);
        String response = GraphApiClient.post(url, json, token);

        Map<String, String> result = new HashMap<>();
        String channelId = extractValue(response, "id");
        if (channelId == null || channelId.isEmpty()) {
            throw new Exception("Channel creation succeeded but response does not contain channel id.");
        }
        result.put("channel.id", channelId);
        result.put("channel.displayName", channelName);
        DebugLogger.info(CreateChannelHandler.class.getName(), "Resolved channel id: " + channelId);

        DebugLogger.info(CreateChannelHandler.class.getName(), "Channel created: " + channelName);
        return result;
    }

    private static String buildChannelJson(String name, String desc) {
        return "{"
                + "\"displayName\":\"" + escapeJson(name) + "\","
                + "\"description\":\"" + escapeJson(desc) + "\","
                + "\"membershipType\":\"standard\""
                + "}";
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

    private static String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
