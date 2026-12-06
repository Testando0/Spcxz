package com.redspace.calls;

import android.content.Context;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Diagnóstico do caminho nativo de chamada: avisa o servidor em cada etapa
 * (mensagem FCM recebida, toque iniciado, falha) para o log do Render.
 * Sem isso não dá para saber, com o app fechado, onde a chamada morre no
 * aparelho. Fire-and-forget: nunca bloqueia nem quebra a chamada.
 */
public class CallDebugPing {

    public static void ping(Context context, String stage, Map<String, String> data, String detail) {
        try {
            String type = data != null ? data.get("type") : null;
            boolean isLiveCall = "call".equals(type) && !"1".equals(data != null ? data.get("missed") : null);
            JSONObject body = new JSONObject();
            body.put("stage", stage);
            body.put("type", type != null ? type : "");
            body.put("isLiveCall", isLiveCall);
            body.put("foreground", CallForegroundTracker.isForeground());
            body.put("detail", detail != null ? detail : "");
            String payload = body.toString();
            String baseUrl = CallStore.getApiBaseUrl(context);
            new Thread(() -> {
                HttpURLConnection conn = null;
                try {
                    conn = (HttpURLConnection) new URL(baseUrl + "/api/calls/debug").openConnection();
                    conn.setRequestMethod("POST");
                    conn.setRequestProperty("Content-Type", "application/json");
                    conn.setConnectTimeout(3000);
                    conn.setReadTimeout(3000);
                    conn.setDoOutput(true);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(payload.getBytes(StandardCharsets.UTF_8));
                    }
                    conn.getResponseCode();
                } catch (Exception ignored) {
                } finally {
                    if (conn != null) {
                        conn.disconnect();
                    }
                }
            }).start();
        } catch (Exception ignored) {
        }
    }
}
