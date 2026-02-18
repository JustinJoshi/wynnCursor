package com.wynnventory.client;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Map;

public class ProxyClient {
    private static final String BASE_URL = "http://127.0.0.1:25580";
    private static final Gson GSON = new Gson();
    private static final int TIMEOUT_MS = 120000;  // 2 min - Claude API can be slow with tool use

    public static boolean checkHealth() {
        try {
            var conn = (HttpURLConnection) URI.create(BASE_URL + "/health").toURL().openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(2000);
            conn.setReadTimeout(2000);
            int code = conn.getResponseCode();
            conn.disconnect();
            return code == 200;
        } catch (IOException e) {
            return false;
        }
    }

    @SuppressWarnings("unchecked")
    public static ChatResponse sendMessage(String message, List<Map<String, Object>> inventorySlots, String containerType) {
        long requestSentAtEpochMs = System.currentTimeMillis();
        try {
            var payload = Map.of(
                "message", message,
                "inventory_slots", inventorySlots,
                "container_type", containerType != null ? containerType : "unknown"
            );
            String json = GSON.toJson(payload);

            var conn = (HttpURLConnection) URI.create(BASE_URL + "/chat").toURL().openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(TIMEOUT_MS);

            try (OutputStream os = conn.getOutputStream()) {
                os.write(json.getBytes(StandardCharsets.UTF_8));
            }

            int code = conn.getResponseCode();
            var stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
            String responseBody = stream != null ? new String(stream.readAllBytes(), StandardCharsets.UTF_8) : "";
            conn.disconnect();

            if (code != 200) {
                return new ChatResponse("Error (HTTP " + code + "): " + responseBody, null, null, requestSentAtEpochMs);
            }

            var map = GSON.fromJson(responseBody, Map.class);
            String response = (String) map.get("response");
            Object filePathObj = map.get("file_path");
            String filePath = filePathObj != null ? filePathObj.toString() : null;
            Object requestIdObj = map.get("request_id");
            String requestId = requestIdObj != null ? requestIdObj.toString() : null;

            return new ChatResponse(response != null ? response : "", filePath, requestId, requestSentAtEpochMs);
        } catch (IOException e) {
            String msg = e.getMessage();
            if (msg != null && msg.contains("Connection refused")) {
                msg = "Proxy not running. Start it: cd proxy && python main.py";
            } else {
                msg = "Connection error: " + msg;
            }
            return new ChatResponse(msg, null, null, requestSentAtEpochMs);
        }
    }

    /**
     * Read the sort result file written by the proxy and extract the swaps list.
     * @param filePath Path to the JSON file (e.g. /tmp/wynnventory_sort_result.json)
     * @param expectedRequestId Request id from /chat response
     * @param requestSentAtEpochMs Local request timestamp used for stale-file guard
     * @return List of swaps, or empty list if file cannot be read or has no swaps
     */
    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> readSortResultFile(String filePath, String expectedRequestId, long requestSentAtEpochMs) {
        if (filePath == null || filePath.isEmpty()) {
            return List.of();
        }
        try {
            Path path = Path.of(filePath);
            FileTime lastModified = Files.getLastModifiedTime(path);
            if (lastModified.toMillis() + 1000 < requestSentAtEpochMs) {
                return List.of();
            }

            String json = Files.readString(path);
            var map = GSON.fromJson(json, Map.class);
            Object requestIdObj = map.get("request_id");
            String fileRequestId = requestIdObj != null ? requestIdObj.toString() : null;
            if (expectedRequestId != null && !expectedRequestId.equals(fileRequestId)) {
                return List.of();
            }
            var swaps = (List<Map<String, Object>>) map.get("swaps");
            return swaps != null ? swaps : List.of();
        } catch (IOException e) {
            return List.of();
        }
    }

    public record ChatResponse(String response, String filePath, String requestId, long requestSentAtEpochMs) {}
}
