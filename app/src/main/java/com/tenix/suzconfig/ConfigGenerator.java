package com.tenix.suzconfig;

import java.nio.charset.StandardCharsets;

public class ConfigGenerator {

    static final String XOR_KEY = "SuzumeV12TENIx";

    public static byte[] encrypt(String json) {
        byte[] data = json.getBytes(StandardCharsets.UTF_8);
        byte[] key  = XOR_KEY.getBytes(StandardCharsets.UTF_8);
        byte[] out  = new byte[data.length];
        for (int i = 0; i < data.length; i++) {
            out[i] = (byte)(data[i] ^ key[i % key.length]);
        }
        return out;
    }

    public static String decrypt(byte[] encrypted) {
        byte[] key = XOR_KEY.getBytes(StandardCharsets.UTF_8);
        byte[] out = new byte[encrypted.length];
        for (int i = 0; i < encrypted.length; i++) {
            out[i] = (byte)(encrypted[i] ^ key[i % key.length]);
        }
        return new String(out, StandardCharsets.UTF_8);
    }

    public static String buildJson(String botToken, String channelId, String adminId) {
        return "{\n" +
               "  \"bot_token\": \"" + escapeJson(botToken) + "\",\n" +
               "  \"channel_id\": \"" + escapeJson(channelId) + "\",\n" +
               "  \"admin_id\": \"" + escapeJson(adminId) + "\"\n" +
               "}";
    }

    private static String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r")
                    .replace("\t", "\\t");
    }

    // Validation methods
    public static boolean isValidBotToken(String token) {
        if (token == null || token.isEmpty()) return false;
        return token.matches("\\d+:[A-Za-z0-9_-]{35,}");
    }

    public static boolean isValidChannelId(String channelId) {
        if (channelId == null || channelId.isEmpty()) return false;
        return channelId.startsWith("-100") || channelId.startsWith("@");
    }

    public static boolean isValidAdminId(String adminId) {
        if (adminId == null || adminId.isEmpty()) return false;
        return adminId.matches("\\d+");
    }

    // Parse JSON fields from decrypted string
    public static String[] parseJson(String json) {
        String botToken = extractJsonValue(json, "bot_token");
        String channelId = extractJsonValue(json, "channel_id");
        String adminId = extractJsonValue(json, "admin_id");
        return new String[]{botToken, channelId, adminId};
    }

    private static String extractJsonValue(String json, String key) {
        try {
            String searchKey = "\"" + key + "\"";
            int keyIndex = json.indexOf(searchKey);
            if (keyIndex == -1) return "";
            int colonIndex = json.indexOf(":", keyIndex + searchKey.length());
            if (colonIndex == -1) return "";
            int quoteStart = json.indexOf("\"", colonIndex + 1);
            if (quoteStart == -1) return "";
            int quoteEnd = quoteStart + 1;
            while (quoteEnd < json.length()) {
                if (json.charAt(quoteEnd) == '"' && json.charAt(quoteEnd - 1) != '\\') break;
                quoteEnd++;
            }
            return json.substring(quoteStart + 1, quoteEnd);
        } catch (Exception e) {
            return "";
        }
    }
}
