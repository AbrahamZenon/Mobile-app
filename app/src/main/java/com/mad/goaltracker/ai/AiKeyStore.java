package com.mad.goaltracker.ai;

import android.content.Context;
import android.content.SharedPreferences;

import com.mad.goaltracker.BuildConfig;

/**
 * Lưu trữ Gemini API Key do người dùng tự nhập (BYOK - Bring Your Own Key)
 * trong SharedPreferences cục bộ trên thiết bị.
 * Giúp APK đóng gói phát hành lên GitHub không cần nhúng sẵn API Key.
 */
public final class AiKeyStore {

    private static final String PREFS_NAME = "goaltracker_ai_prefs";
    private static final String KEY_GEMINI_API = "gemini_api_key";

    private AiKeyStore() {
    }

    public static void saveApiKey(Context context, String apiKey) {
        if (context == null) return;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String trimmed = apiKey == null ? "" : apiKey.trim();
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GEMINI_API).apply();
        } else {
            prefs.edit().putString(KEY_GEMINI_API, trimmed).apply();
        }
    }

    public static String getUserApiKey(Context context) {
        if (context == null) return "";
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String key = prefs.getString(KEY_GEMINI_API, "");
        return key == null ? "" : key.trim();
    }

    public static boolean hasUserApiKey(Context context) {
        return !getUserApiKey(context).isEmpty();
    }

    /**
     * Ưu tiên Key người dùng tự nhập trong app; nếu trống mới dùng BuildConfig.GEMINI_API_KEY.
     */
    public static String getEffectiveApiKey(Context context) {
        String userKey = getUserApiKey(context);
        if (!userKey.isEmpty()) {
            return userKey;
        }
        String buildKey = BuildConfig.GEMINI_API_KEY;
        return buildKey == null ? "" : buildKey.trim();
    }

    public static String maskKey(String key) {
        if (key == null) return "";
        String t = key.trim();
        if (t.isEmpty()) return "";
        if (t.length() <= 8) return "****";
        return t.substring(0, 4) + "..." + t.substring(t.length() - 4);
    }
}
