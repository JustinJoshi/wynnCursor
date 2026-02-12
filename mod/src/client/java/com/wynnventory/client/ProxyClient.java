package com.wynnventory.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

public class ProxyClient {
    private static final String BASE_URL = "http://127.0.0.1:25580";
    private static final Gson GSON = new Gson();
    private static final int TIMEOUT_MS = 30000;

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
                return new ChatResponse("Error (HTTP " + code + "): " + responseBody, List.of());
            }

            var map = GSON.fromJson(responseBody, Map.class);
            String response = (String) map.get("response");
            List<Map<String, Object>> swaps = (List<Map<String, Object>>) map.get("swaps");
            if (swaps == null) swaps = List.of();

            return new ChatResponse(response != null ? response : "", swaps);
        } catch (IOException e) {
            String msg = e.getMessage();
            if (msg != null && msg.contains("Connection refused")) {
                msg = "Proxy not running. Start it: cd proxy && python main.py";
            } else {
                msg = "Connection error: " + msg;
            }
            return new ChatResponse(msg, List.of());
        }
    }

    public record ChatResponse(String response, List<Map<String, Object>> swaps) {}
}
