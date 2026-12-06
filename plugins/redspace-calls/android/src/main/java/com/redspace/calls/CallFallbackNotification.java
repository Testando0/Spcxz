package com.redspace.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

import java.util.Map;

/**
 * Último recurso quando a tela de chamada real não pode subir: uma
 * notificação de chamada com o toque, que abre o app ao tocar nela. Melhor
 * que silêncio — o app, ao abrir, recebe a oferta pendente pelo socket.
 */
public class CallFallbackNotification {

    private static final String CHANNEL_ID = "redspace_calls";
    private static final int NOTIFICATION_ID = 42002;

    public static void show(Context context, Map<String, String> data) {
        try {
            String callerName = data.get("callerName");
            if (callerName == null || callerName.isEmpty()) {
                callerName = data.get("sender");
            }
            if (callerName == null || callerName.isEmpty()) {
                callerName = "Alguém";
            }
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                NotificationChannel channel = nm.getNotificationChannel(CHANNEL_ID);
                if (channel == null) {
                    channel = new NotificationChannel(CHANNEL_ID, "Chamadas Redspace", NotificationManager.IMPORTANCE_HIGH);
                    Uri soundUri = Uri.parse("android.resource://" + context.getPackageName() + "/raw/ringtone");
                    AudioAttributes attrs = new AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                            .build();
                    channel.setSound(soundUri, attrs);
                    channel.enableVibration(true);
                    nm.createNotificationChannel(channel);
                }
            }
            Intent intent = new Intent(context, Class.forName("com.redspace.app.MainActivity"));
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent contentPi = PendingIntent.getActivity(
                    context, 0, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.ic_menu_call)
                    .setContentTitle("Chamada de " + callerName)
                    .setContentText("Toque para atender")
                    .setPriority(NotificationCompat.PRIORITY_MAX)
                    .setCategory(NotificationCompat.CATEGORY_CALL)
                    .setAutoCancel(true)
                    .setContentIntent(contentPi)
                    .build();
            nm.notify(NOTIFICATION_ID, notification);
        } catch (Exception ignored) {
            // Notificação de fallback não pode quebrar nada.
        }
    }
}
