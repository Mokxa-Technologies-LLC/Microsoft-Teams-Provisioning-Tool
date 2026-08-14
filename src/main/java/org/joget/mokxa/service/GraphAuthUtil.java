package org.joget.mokxa.service;

import org.joget.mokxa.util.DebugLogger;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public class GraphAuthUtil {

    private static String cachedToken = null;
    private static long expiryTime = 0;

    public static String getAccessToken(Map properties) throws Exception {
        if (cachedToken != null && System.currentTimeMillis() < expiryTime) {
            DebugLogger.info(GraphAuthUtil.class.getName(), "Using cached access token");
            return cachedToken;
        }
        DebugLogger.info(GraphAuthUtil.class.getName(), "Cached token missing or expired. Requesting new token.");

        String tenantId = (String) properties.get("graphTenantId");
        String clientId = (String) properties.get("graphClientId");
        String clientSecret = (String) properties.get("graphClientSecret");

        String urlStr = "https://login.microsoftonline.com/" + tenantId + "/oauth2/v2.0/token";
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        conn.setDoOutput(true);

        String body = "client_id=" + clientId +
                "&client_secret=" + clientSecret +
                "&scope=https://graph.microsoft.com/.default" +
                "&grant_type=client_credentials";

        DebugLogger.info(GraphAuthUtil.class.getName(), "Auth request URL: " + urlStr);
        DebugLogger.info(GraphAuthUtil.class.getName(), "Auth request payload: " + maskSensitive(body));

        try (OutputStream os = conn.getOutputStream()) {
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.flush();
        }

        int responseCode = conn.getResponseCode();
        if (responseCode != 200) {
            String errorBody = readStream(conn.getErrorStream());
            DebugLogger.warn(GraphAuthUtil.class.getName(), "Auth response status: " + responseCode);
            DebugLogger.warn(GraphAuthUtil.class.getName(), "Auth response body: " + maskSensitive(errorBody));
            throw new Exception("Token request failed: " + responseCode + ", response: " + errorBody);
        }

        String json = readStream(conn.getInputStream());
        DebugLogger.info(GraphAuthUtil.class.getName(), "Auth response status: " + responseCode);
        DebugLogger.info(GraphAuthUtil.class.getName(), "Auth response body: " + maskSensitive(json));
        String token = extractValue(json, "access_token");
        int expiresIn = extractIntValue(json, "expires_in");
        cachedToken = token;
        expiryTime = System.currentTimeMillis() + (expiresIn * 1000L);

        DebugLogger.info(GraphAuthUtil.class.getName(), "Access token obtained, expires in seconds: " + expiresIn);
        return token;
    }

    private static String extractValue(String json, String key) {
        String search = "\"" + key + "\"";
        int keyStart = json.indexOf(search);
        if (keyStart < 0) {
            throw new IllegalArgumentException("Missing key in token response: " + key);
        }
        int colonIndex = json.indexOf(':', keyStart + search.length());
        if (colonIndex < 0) {
            throw new IllegalArgumentException("Invalid token response format for key: " + key);
        }

        int start = colonIndex + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length() || json.charAt(start) != '"') {
            throw new IllegalArgumentException("Expected quoted value for key: " + key);
        }
        start++;
        int end = json.indexOf("\"", start);
        if (end < 0) {
            throw new IllegalArgumentException("Unterminated value for key: " + key);
        }
        return json.substring(start, end);
    }

    private static int extractIntValue(String json, String key) {
        String search = "\"" + key + "\"";
        int keyStart = json.indexOf(search);
        if (keyStart < 0) {
            throw new IllegalArgumentException("Missing key in token response: " + key);
        }
        int colonIndex = json.indexOf(':', keyStart + search.length());
        if (colonIndex < 0) {
            throw new IllegalArgumentException("Invalid token response format for key: " + key);
        }

        int start = colonIndex + 1;
        while (start < json.length() && Character.isWhitespace(json.charAt(start))) {
            start++;
        }
        if (start >= json.length()) {
            throw new IllegalArgumentException("Missing numeric value for key: " + key);
        }

        if (json.charAt(start) == '"') {
            start++;
            int endQuote = json.indexOf('"', start);
            if (endQuote < 0) {
                throw new IllegalArgumentException("Unterminated value for key: " + key);
            }
            return Integer.parseInt(json.substring(start, endQuote).trim());
        }

        int end = start;
        while (end < json.length()) {
            char ch = json.charAt(end);
            if (!(Character.isDigit(ch) || ch == '-')) {
                break;
            }
            end++;
        }
        if (end == start) {
            throw new IllegalArgumentException("Invalid numeric value for key: " + key);
        }
        return Integer.parseInt(json.substring(start, end));
    }

    private static String readStream(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder response = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                response.append(line);
            }
        }
        return response.toString();
    }

    private static String maskSensitive(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value
                .replaceAll("(client_secret=)[^&]*", "$1***")
                .replaceAll("(\"access_token\"\\s*:\\s*\")[^\"]*(\")", "$1***$2");
    }
}