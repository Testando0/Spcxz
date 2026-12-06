package com.redspace.calls;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.PixelFormat;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.util.Base64;
import android.util.DisplayMetrics;
import android.view.WindowManager;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;

/**
 * Captura a tela (MediaProjection) e envia quadros JPEG (~4 fps) ao JS, que
 * repassa ao outro lado da chamada pelo socket. O WebView não tem
 * getDisplayMedia, então a captura é nativa; o outro lado exibe os quadros
 * numa imagem (tela ao vivo a poucos quadros por segundo).
 */
public class ScreenShareService extends Service {

    public static final int NOTIFICATION_ID = 1003;
    private static final String CHANNEL_ID = "redspace_screen_share";
    private static final int MAX_WIDTH = 1280;
    private static final int JPEG_QUALITY = 60;
    private static final long MIN_FRAME_INTERVAL_MS = 250;

    /** Recebe os quadros capturados (JPEG em base64) e o fim da captura. */
    public interface FrameListener {
        void onFrame(String base64Jpeg);
        void onStopped();
    }

    private static MediaProjection projection;
    private static FrameListener frameListener;

    public static void setProjection(MediaProjection p) {
        projection = p;
    }

    public static void setFrameListener(FrameListener listener) {
        frameListener = listener;
    }

    public static void start(Context context) {
        Intent intent = new Intent(context, ScreenShareService.class);
        try {
            ContextCompat.startForegroundService(context, intent);
        } catch (Exception ignored) {
            // O start vem do resultado da permissão (app em primeiro plano),
            // então raramente falha.
        }
    }

    public static void stop(Context context) {
        try {
            context.stopService(new Intent(context, ScreenShareService.class));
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

    private VirtualDisplay virtualDisplay;
    private ImageReader imageReader;
    private HandlerThread captureThread;
    private Handler captureHandler;
    private MediaProjection.Callback projectionCallback;
    private long lastSentMs = 0;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (projection == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        Notification notification = buildNotification();
        try {
            ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        // Se o usuário parar a captura pela UI do sistema, avisa o JS e para.
        projectionCallback = new MediaProjection.Callback() {
            @Override
            public void onStop() {
                try {
                    if (frameListener != null) {
                        frameListener.onStopped();
                    }
                } catch (Exception ignored) {
                }
                stopSelf();
            }
        };
        try {
            // Handler null = callback na main thread.
            projection.registerCallback(projectionCallback, null);
        } catch (Exception ignored) {
        }
        startCapture();
        return START_NOT_STICKY;
    }

    private void startCapture() {
        try {
            DisplayMetrics metrics = new DisplayMetrics();
            WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
            if (wm == null) {
                stopSelf();
                return;
            }
            wm.getDefaultDisplay().getMetrics(metrics);
            int width = metrics.widthPixels;
            int height = metrics.heightPixels;
            int density = metrics.densityDpi;
            imageReader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2);
            captureThread = new HandlerThread("redspace-screen-capture");
            captureThread.start();
            captureHandler = new Handler(captureThread.getLooper());
            imageReader.setOnImageAvailableListener(reader -> {
                Image image = null;
                try {
                    image = reader.acquireLatestImage();
                    if (image == null) {
                        return;
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastSentMs < MIN_FRAME_INTERVAL_MS) {
                        return;
                    }
                    lastSentMs = now;
                    String jpeg = imageToJpegBase64(image, width, height);
                    if (jpeg != null && frameListener != null) {
                        frameListener.onFrame(jpeg);
                    }
                } catch (Exception ignored) {
                } finally {
                    if (image != null) {
                        image.close();
                    }
                }
            }, captureHandler);
            virtualDisplay = projection.createVirtualDisplay(
                    "redspace-screen-share", width, height, density,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                    imageReader.getSurface(), null, null);
        } catch (Exception e) {
            stopSelf();
        }
    }

    private String imageToJpegBase64(Image image, int width, int height) {
        try {
            Image.Plane plane = image.getPlanes()[0];
            ByteBuffer buffer = plane.getBuffer();
            int pixelStride = plane.getPixelStride();
            int rowStride = plane.getRowStride();
            int rowPadding = rowStride - pixelStride * width;
            Bitmap bitmap = Bitmap.createBitmap(
                    width + rowPadding / pixelStride, height, Bitmap.Config.ARGB_8888);
            bitmap.copyPixelsFromBuffer(buffer);
            if (rowPadding != 0) {
                bitmap = Bitmap.createBitmap(bitmap, 0, 0, width, height);
            }
            if (width > MAX_WIDTH) {
                int scaledHeight = Math.round((float) height * MAX_WIDTH / width);
                Bitmap scaled = Bitmap.createScaledBitmap(bitmap, MAX_WIDTH, scaledHeight, true);
                if (scaled != bitmap) {
                    bitmap.recycle();
                }
                bitmap = scaled;
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
            bitmap.recycle();
            return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Notification buildNotification() {
        Context ctx = getApplicationContext();
        ensureChannel(ctx);
        Intent openIntent = new Intent(ctx, CallLauncherActivity.class);
        PendingIntent contentPi = PendingIntent.getActivity(
                ctx, 5, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_menu_share)
                .setContentTitle("Compartilhando tela")
                .setContentText("Toque para voltar para a chamada")
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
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
                        CHANNEL_ID, "Compartilhamento de tela", NotificationManager.IMPORTANCE_LOW);
                channel.setDescription("Avisa enquanto a tela está sendo compartilhada na chamada");
                channel.setSound(null, null);
                nm.createNotificationChannel(channel);
            }
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        try {
            if (virtualDisplay != null) {
                virtualDisplay.release();
            }
        } catch (Exception ignored) {
        }
        try {
            if (imageReader != null) {
                imageReader.close();
            }
        } catch (Exception ignored) {
        }
        try {
            if (captureThread != null) {
                captureThread.quitSafely();
            }
        } catch (Exception ignored) {
        }
        try {
            if (projection != null) {
                if (projectionCallback != null) {
                    projection.unregisterCallback(projectionCallback);
                }
                projection.stop();
            }
        } catch (Exception ignored) {
        }
        projection = null;
        projectionCallback = null;
        virtualDisplay = null;
        imageReader = null;
        captureThread = null;
        captureHandler = null;
        try {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                nm.cancel(NOTIFICATION_ID);
            }
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }
}
