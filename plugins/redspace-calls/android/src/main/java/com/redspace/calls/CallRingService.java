package com.redspace.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import com.getcapacitor.JSObject;

import java.util.Map;

/**
 * Serviço em primeiro plano que toca o toque do aparelho em loop e mantém a
 * notificação de chamada (com full-screen intent) enquanto a chamada não é
 * atendida, recusada ou expira (30s, igual ao TTL da oferta no servidor).
 *
 * O toque é o toque de chamada do próprio aparelho
 * (RingtoneManager.TYPE_RINGTONE), tocado em loop com MediaPlayer. O canal de
 * notificação NÃO tem som — senão o sistema tocaria junto e duplicaria.
 */
public class CallRingService extends Service {

    public static final int NOTIFICATION_ID = 1001;
    public static final String CHANNEL_ID = "redspace_calls_fullscreen";
    private static final long RING_TIMEOUT_MS = 30_000L;

    private MediaPlayer ringtonePlayer;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable stopTimeout = () -> {
        CallStore.clear(getApplicationContext());
        stopSelf();
    };

    /** Inicia o serviço de toque. Retorna false se o sistema recusou o start
     *  (ex.: restrição de segundo plano) — quem chama mostra a notificação
     *  de fallback nesse caso, em vez de silêncio. */
    public static boolean start(Context context, Map<String, String> data) {
        Intent intent = new Intent(context, CallRingService.class);
        intent.putExtra("caller", data.get("sender"));
        intent.putExtra("callerName", data.get("callerName"));
        intent.putExtra("callee", data.get("callee"));
        intent.putExtra("type", data.get("callType"));
        try {
            ContextCompat.startForegroundService(context, intent);
            return true;
        } catch (Exception e) {
            // Android 12+ pode recusar o start em segundo plano fora das
            // exceções — mensagem FCM de alta prioridade normalmente permite.
            CallDebugPing.ping(context, "startForegroundService_denied", data, String.valueOf(e));
            return false;
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, CallRingService.class));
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
        String caller = intent.getStringExtra("caller");
        String callerName = intent.getStringExtra("callerName");
        String callee = intent.getStringExtra("callee");
        String type = intent.getStringExtra("type");
        if (caller == null || caller.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (callerName == null || callerName.isEmpty()) {
            callerName = caller;
        }
        boolean isVideo = "video".equals(type);

        // Guarda a chamada para o app consultar ao abrir (getPendingCall).
        try {
            JSObject stored = new JSObject();
            stored.put("caller", caller);
            stored.put("callerName", callerName);
            stored.put("callee", callee != null ? callee : "");
            stored.put("type", isVideo ? "video" : "voice");
            CallStore.save(getApplicationContext(), stored);
        } catch (Exception ignored) {
        }

        // Reinicia o toque/notificação se já havia uma chamada tocando.
        stopRingtone();
        handler.removeCallbacks(stopTimeout);

        CallDebugPing.ping(getApplicationContext(), "service_started", null, caller);
        Notification notification;
        try {
            notification = buildCallNotification(caller, callerName, callee, isVideo);
        } catch (Exception e) {
            CallDebugPing.ping(getApplicationContext(), "notification_build_failed", null, String.valueOf(e));
            showFallback(caller, callerName, callee);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL);
            CallDebugPing.ping(getApplicationContext(), "foreground_ok", null, caller);
        } catch (Exception e) {
            // Sem foreground não dá para manter o toque vivo: desiste.
            CallDebugPing.ping(getApplicationContext(), "foreground_failed", null, String.valueOf(e));
            showFallback(caller, callerName, callee);
            stopSelf();
            return START_NOT_STICKY;
        }
        startRingtone();
        handler.postDelayed(stopTimeout, RING_TIMEOUT_MS);
        return START_NOT_STICKY;
    }

    private void showFallback(String caller, String callerName, String callee) {
        try {
            java.util.Map<String, String> data = new java.util.HashMap<>();
            data.put("sender", caller != null ? caller : "");
            data.put("callerName", callerName != null ? callerName : "");
            data.put("callee", callee != null ? callee : "");
            CallFallbackNotification.show(getApplicationContext(), data);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(stopTimeout);
        stopRingtone();
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    private Notification buildCallNotification(String caller, String callerName, String callee, boolean isVideo) {
        Context ctx = getApplicationContext();
        ensureChannel(ctx);

        // Atender / Recusar: ações da notificação.
        Intent answerIntent = new Intent(ctx, CallActionReceiver.class);
        answerIntent.setAction(CallActionReceiver.ACTION_ANSWER);
        answerIntent.putExtra("caller", caller);
        answerIntent.putExtra("callee", callee);
        PendingIntent answerPi = PendingIntent.getBroadcast(
                ctx, 1, answerIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent declineIntent = new Intent(ctx, CallActionReceiver.class);
        declineIntent.setAction(CallActionReceiver.ACTION_DECLINE);
        declineIntent.putExtra("caller", caller);
        declineIntent.putExtra("callee", callee);
        PendingIntent declinePi = PendingIntent.getBroadcast(
                ctx, 2, declineIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        // Tela cheia: abre a CallLauncherActivity, que mostra o app mesmo com
        // a tela bloqueada e some em seguida.
        Intent fullScreenIntent = new Intent(ctx, CallLauncherActivity.class);
        fullScreenIntent.putExtra("caller", caller);
        fullScreenIntent.putExtra("callee", callee);
        PendingIntent fullScreenPi = PendingIntent.getActivity(
                ctx, 3, fullScreenIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(getSmallIcon(ctx))
                .setContentTitle(callerName)
                .setContentText(isVideo ? "Chamada de vídeo recebida" : "Chamada de voz recebida")
                .setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(fullScreenPi, true)
                .setContentIntent(fullScreenPi)
                .setOngoing(true)
                .setAutoCancel(false)
                .setSound(null)
                .setVibrate(new long[]{0, 500, 200, 500})
                .addAction(new NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_call, "Atender", answerPi).build())
                .addAction(new NotificationCompat.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel, "Recusar", declinePi).build())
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
            // O som fica por conta do MediaPlayer (toque do aparelho em loop):
            // o canal NÃO tem som, para não tocar duas vezes.
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Chamada em tela cheia", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Tela de chamada recebida com o toque do aparelho");
            channel.setSound(null, null);
            channel.enableVibration(true);
            channel.setVibrationPattern(new long[]{0, 500, 200, 500});
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(channel);
        } catch (Exception ignored) {
        }
    }

    private int getSmallIcon(Context ctx) {
        try {
            int res = ctx.getResources().getIdentifier("ic_launcher", "mipmap", ctx.getPackageName());
            if (res != 0) {
                return res;
            }
        } catch (Exception ignored) {
        }
        return android.R.drawable.ic_menu_call;
    }

    private void startRingtone() {
        try {
            Uri uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            if (uri == null) {
                uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            if (uri == null) {
                uri = Settings.System.DEFAULT_RINGTONE_URI;
            }
            MediaPlayer player = new MediaPlayer();
            player.setDataSource(getApplicationContext(), uri);
            player.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
            player.setLooping(true);
            player.prepare();
            player.start();
            ringtonePlayer = player;
        } catch (Exception ignored) {
            ringtonePlayer = null;
        }
    }

    private void stopRingtone() {
        if (ringtonePlayer != null) {
            try {
                if (ringtonePlayer.isPlaying()) {
                    ringtonePlayer.stop();
                }
            } catch (Exception ignored) {
            }
            try {
                ringtonePlayer.release();
            } catch (Exception ignored) {
            }
            ringtonePlayer = null;
        }
    }
}
