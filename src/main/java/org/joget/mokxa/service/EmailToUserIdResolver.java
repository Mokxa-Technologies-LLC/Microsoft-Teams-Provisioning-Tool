package org.joget.mokxa.service;

import org.joget.mokxa.util.DebugLogger;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class EmailToUserIdResolver {

    public static String resolve(String email, String accessToken) throws Exception {
        DebugLogger.info(EmailToUserIdResolver.class.getName(), "Resolving user by email: " + email);
        String escapedEmail = email == null ? "" : email.replace("'", "''");
        String filter = "userPrincipalName eq '" + escapedEmail + "'";
        String select = "id,displayName,mail";
        String url = "https://graph.microsoft.com/v1.0/users"
                + "?$filter=" + URLEncoder.encode(filter, StandardCharsets.UTF_8.name())
                + "&$select=" + URLEncoder.encode(select, StandardCharsets.UTF_8.name());
        DebugLogger.info(EmailToUserIdResolver.class.getName(), "User lookup URL prepared");
        String response = GraphApiClient.get(url, accessToken);
        String userId = extractId(response);
        if (userId == null) {
            DebugLogger.warn(EmailToUserIdResolver.class.getName(), "No user id found in Graph response for email: " + email);
            throw new Exception("User not found for email: " + email);
        }
        DebugLogger.info(EmailToUserIdResolver.class.getName(), "Resolved user ID: " + userId);
        return userId;
    }

    private static String extractId(String json) {
        String search = "\"id\":\"";
        int start = json.indexOf(search);
        if (start == -1) return null;
        start += search.length();
        int end = json.indexOf("\"", start);
        return json.substring(start, end);
    }
}