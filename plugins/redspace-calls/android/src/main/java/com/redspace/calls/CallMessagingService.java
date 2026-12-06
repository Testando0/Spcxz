package com.redspace.calls;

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
        // Diagnóstico: avisa o servidor que a mensagem chegou no aparelho.
        CallDebugPing.ping(getApplicationContext(), "received", data, null);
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
        if (CallForegroundTracker.isForeground()) {
            CallDebugPing.ping(getApplicationContext(), "skipped_foreground", data, null);
            return;
        }
        try {
            boolean started = CallRingService.start(getApplicationContext(), data);
            if (!started) {
                CallDebugPing.ping(getApplicationContext(), "ring_start_denied", data, null);
                CallFallbackNotification.show(getApplicationContext(), data);
            }
        } catch (Exception e) {
            // O serviço de toque não subiu (ex.: restrição de background):
            // ao menos avisa com uma notificação com toque, em vez de silêncio.
            CallDebugPing.ping(getApplicationContext(), "ring_exception", data, String.valueOf(e));
            CallFallbackNotification.show(getApplicationContext(), data);
        }
    }
}
