package com.redspace.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

/**
 * Serviço em primeiro plano que mantém a chamada viva enquanto o usuário
 * fala em segundo plano: sem ele, o Android pode suspender o WebView e
 * cortar a voz (ou derrubar a ligação) ao sair do app. Mostra a notificação
 * persistente "Chamada em andamento" — tocar nela volta para a chamada.
 * Tipo `microphone`: o app está capturando áudio em segundo plano.
 */
public class CallInProgressService extends Service {

    public static final int NOTIFICATION_ID = 1002;
    private static final String CHANNEL_ID = "redspace_calls_ongoing";

    public static void start(Context context, String callerName, boolean isVideo) {
        Intent intent = new Intent(context, CallInProgressService.class);
        intent.putExtra("callerName", callerName != null ? callerName : "");
        intent.putExtra("isVideo", isVideo);
        try {
            ContextCompat.startForegroundService(context, intent);
        } catch (Exception ignored) {
            // O app está em primeiro plano quando a chamada começa, então o
            // start raramente falha; sem o serviço a chamada só não sobrevive
            // em segundo plano.
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, CallInProgressService.class));
        } catch (Exception ignored) {
        }
        try {
            NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String callerName = intent.getStringExtra("callerName");
        boolean isVideo = intent.getBooleanExtra("isVideo", false);
        Notification notification = buildNotification(callerName, isVideo);
        try {
            ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    private Notification buildNotification(String callerName, boolean isVideo) {
        Context ctx = getApplicationContext();
        ensureChannel(ctx);
        Intent openIntent = new Intent(ctx, CallLauncherActivity.class);
        PendingIntent contentPi = PendingIntent.getActivity(
                ctx, 4, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String title = (callerName != null && !callerName.isEmpty())
                ? "Chamada com " + callerName
                : (isVideo ? "Chamada de vídeo em andamento" : "Chamada de voz em andamento");
        return new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_call)
                .setContentTitle(title)
                .setContentText("Toque para voltar para a chamada")
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setAutoCancel(false)
                .setSound(null)
                .setContentIntent(contentPi)
                .build();
    }

    private void ensureChannel(Context ctx) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) {
                return;
            }
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel channel = new NotificationChannel(
                        CHANNEL_ID, "Chamada em andamento", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Mantém a chamada ativa em segundo plano");
                channel.setSound(null, null);
                nm.createNotificationChannel(channel);
            }
        } catch (Exception ignored) {
        }
    }
}
