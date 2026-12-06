package com.redspace.calls;

import android.app.ActivityManager;
import android.content.Context;

import androidx.annotation.NonNull;

import com.capacitorjs.plugins.pushnotifications.MessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Recebe as mensagens FCM no lugar do serviço do plugin de push (prioridade
 * maior no intent-filter do manifest). Chamadas ao vivo (só-dados) viram a
 * tela de chamada real; todo o resto segue o comportamento normal do push.
 */
public class CallMessagingService extends MessagingService {

    @Override
    public void onMessageReceived(@NonNull RemoteMessage remoteMessage) {
        Map<String, String> data = remoteMessage.getData();
        String type = data.get("type");
        // Chamada perdida não é chamada ao vivo: a mensagem tem payload
        // `notification` e deve virar notificação comum, como antes.
        boolean isLiveCall = "call".equals(type) && !"1".equals(data.get("missed"));
        if (!isLiveCall) {
            super.onMessageReceived(remoteMessage);
            return;
        }
        // App visível: o socket + a tela de chamada do app já cuidam de tudo.
        // Tocar por cima só duplicaria o toque.
        if (isAppVisible()) {
            return;
        }
        CallRingService.start(getApplicationContext(), data);
    }

    private boolean isAppVisible() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null || am.getRunningAppProcesses() == null) {
                return false;
            }
            for (ActivityManager.RunningAppProcessInfo process : am.getRunningAppProcesses()) {
                if (process.processName != null && process.processName.equals(getPackageName())) {
                    return process.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE;
                }
            }
        } catch (Exception ignored) {
            // Na dúvida, deixa o serviço nativo tocar: o app pode parar o
            // toque ao abrir (dismissCall) se a tela dele já estiver na tela.
        }
        return false;
    }
}
