package com.redspace.calls;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Ações da notificação de chamada (Atender / Recusar).
 *
 * Atender: para o toque, cancela a notificação e abre o app — a oferta da
 * chamada é reenviada pelo servidor ao conectar e a tela de chamada do app
 * aparece. Recusar: para o toque, cancela a notificação e avisa o servidor
 * via POST /api/calls/reject (o código nativo não tem socket).
 */
public class CallActionReceiver extends BroadcastReceiver {

    public static final String ACTION_ANSWER = "com.redspace.calls.ANSWER";
    public static final String ACTION_DECLINE = "com.redspace.calls.DECLINE";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        String caller = intent.getStringExtra("caller");
        String callee = intent.getStringExtra("callee");
        if (ACTION_ANSWER.equals(action)) {
            CallRingService.stop(context);
            CallStore.clear(context);
            Intent launch = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                context.startActivity(launch);
            }
        } else if (ACTION_DECLINE.equals(action)) {
            CallRingService.stop(context);
            CallStore.clear(context);
            if (caller != null && !caller.isEmpty() && callee != null && !callee.isEmpty()) {
                postReject(context.getApplicationContext(), caller, callee);
            }
        }
    }

    private void postReject(final Context context, final String caller, final String callee) {
        // onReceive roda na thread principal: rede vai para thread separada.
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(CallStore.getApiBaseUrl(context) + "/api/calls/reject");
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("x-username", callee);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setDoOutput(true);
                JSONObject body = new JSONObject();
                body.put("from", callee);
                body.put("to", caller);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(body.toString().getBytes(StandardCharsets.UTF_8));
                }
                conn.getResponseCode(); // dispara a requisição; ignora o resultado
            } catch (Exception ignored) {
                // Sem rede ou erro: a oferta expira sozinha em 30s no servidor.
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }).start();
    }
}
