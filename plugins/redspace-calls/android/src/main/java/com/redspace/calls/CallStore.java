package com.redspace.calls;

import android.content.Context;
import android.content.SharedPreferences;

import com.getcapacitor.JSObject;

/**
 * Guarda a chamada pendente e a URL base da API em SharedPreferences, para o
 * código nativo usar mesmo com o app fechado (o JS não está rodando nessa hora).
 */
public final class CallStore {

    private static final String PREFS = "redspace_calls";
    private static final String KEY_CALL = "pending_call";
    private static final String KEY_API_URL = "api_base_url";

    public static final String DEFAULT_API_URL = "https://redspace-api.onrender.com";

    private CallStore() {
    }

    public static void save(Context context, JSObject call) {
        prefs(context).edit().putString(KEY_CALL, call.toString()).apply();
    }

    public static JSObject read(Context context) {
        String raw = prefs(context).getString(KEY_CALL, null);
        if (raw == null || raw.isEmpty()) {
            return null;
        }
        try {
            return new JSObject(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY_CALL).apply();
    }

    public static void setApiBaseUrl(Context context, String url) {
        prefs(context).edit().putString(KEY_API_URL, url).apply();
    }

    public static String getApiBaseUrl(Context context) {
        String url = prefs(context).getString(KEY_API_URL, null);
        if (url == null || url.isEmpty()) {
            return DEFAULT_API_URL;
        }
        return url;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
