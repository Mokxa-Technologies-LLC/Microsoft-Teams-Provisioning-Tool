package org.joget.mokxa.service;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.joget.mokxa.util.DebugLogger;

public class GraphApiClient {

    public static String post(String urlStr, String jsonBody, String accessToken) throws Exception {
        return postWithResponse(urlStr, jsonBody, accessToken).getBody();
    }

    public static String get(String urlStr, String accessToken) throws Exception {
        return getWithResponse(urlStr, accessToken).getBody();
    }

    public static GraphResponse postWithResponse(String urlStr, String jsonBody, String accessToken) throws Exception {
        return request("POST", urlStr, jsonBody, accessToken);
    }

    public static GraphResponse getWithResponse(String urlStr, String accessToken) throws Exception {
        return request("GET", urlStr, null, accessToken);
    }

    private static GraphResponse request(String method, String urlStr, String jsonBody, String token) throws Exception {
        DebugLogger.info(GraphApiClient.class.getName(), "Graph request method: " + method);
        DebugLogger.info(GraphApiClient.class.getName(), "Graph request URL: " + urlStr);
        DebugLogger.info(GraphApiClient.class.getName(), "Graph request payload: " + (jsonBody == null ? "" : jsonBody));

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setRequestProperty("Authorization", "Bearer " + token);
        conn.setRequestProperty("Content-Type", "application/json");
        conn.setDoOutput(true);

        if (jsonBody != null && !jsonBody.isEmpty()) {
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes("UTF-8"));
                os.flush();
            }
        }

        int responseCode = conn.getResponseCode();
        String responseBody = responseCode >= 200 && responseCode < 300
                ? readStream(conn.getInputStream())
                : readStream(conn.getErrorStream());

        DebugLogger.info(GraphApiClient.class.getName(), "Graph response status: " + responseCode);
        DebugLogger.info(GraphApiClient.class.getName(), "Graph response body: " + responseBody);

        if (responseCode < 200 || responseCode >= 300) {
            throw new Exception("Graph API error: " + responseCode + ", response: " + responseBody);
        }

        GraphResponse response = new GraphResponse(responseCode, responseBody, conn.getHeaderFields());
        DebugLogger.info(GraphApiClient.class.getName(), "Graph response headers - Location: " + response.getHeader("Location"));
        DebugLogger.info(GraphApiClient.class.getName(), "Graph response headers - Content-Location: " + response.getHeader("Content-Location"));
        return response;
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

    public static final class GraphResponse {
        private final int statusCode;
        private final String body;
        private final Map<String, List<String>> headers;

        public GraphResponse(int statusCode, String body, Map<String, List<String>> headers) {
            this.statusCode = statusCode;
            this.body = body;
            this.headers = headers;
        }

        public int getStatusCode() {
            return statusCode;
        }

        public String getBody() {
            return body;
        }

        public String getHeader(String name) {
            if (headers == null || name == null) {
                return null;
            }
            for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                if (entry.getKey() != null && entry.getKey().equalsIgnoreCase(name) && entry.getValue() != null && !entry.getValue().isEmpty()) {
                    return entry.getValue().get(0);
                }
            }
            return null;
        }
    }
}