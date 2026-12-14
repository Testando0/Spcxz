package com.redspace.calls;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.net.Uri;
import android.database.Cursor;
import android.provider.Settings;
import android.os.Build;
import android.os.Environment;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.Handler;
import android.os.Looper;

import androidx.activity.result.ActivityResult;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Ponte JS do plugin de chamadas: o app usa para parar o toque nativo quando
 * a tela de chamada dele aparece, consultar uma chamada pendente e guardar a
 * URL base da API (usada pelo Recusar nativo, que não tem socket).
 */
@CapacitorPlugin(name = "RedspaceCalls")
public class RedspaceCallsPlugin extends Plugin {

    @Override
    public void load() {
        super.load();
        // Anti-repacotamento: cópia assinada com outra chave não abre.
        if (!SignatureGuard.isOfficial(getContext())) {
            final Activity activity = getActivity();
            if (activity != null) {
                activity.runOnUiThread(() -> {
                    try {
                        new AlertDialog.Builder(activity)
                                .setTitle("Cópia não autorizada")
                                .setMessage("Esta cópia do Redspace foi modificada e não é o app oficial. Baixe o Redspace original para continuar.")
                                .setCancelable(false)
                                .setPositiveButton("Fechar", (dialog, which) -> {
                                    activity.finishAffinity();
                                    System.exit(0);
                                })
                                .show();
                    } catch (Exception ignored) {
                    }
                });
            }
        }
        try {
            CallForegroundTracker.register(getActivity().getApplication());
        } catch (Exception ignored) {
            // Sem o rastreador, o serviço nativo assume que o app não está
            // visível e toca — comportamento seguro por padrão.
        }
    }


    @PluginMethod
    public void downloadUpdate(PluginCall call) {
        try {
            String url = call.getString("url", "");
            if (url == null || url.isEmpty()) { call.reject("url vazia"); return; }
            Context ctx = getContext();
            // Android 8+: sem a autorizacao "instalar apps desconhecidos"
            // para o Redspace, o instalador e bloqueado ao fim do download.
            // Abrir a tela certa das configuracoes e avisar a tela do app.
            if (Build.VERSION.SDK_INT >= 26
                    && !ctx.getPackageManager().canRequestPackageInstalls()) {
                Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + ctx.getPackageName()));
                settings.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(settings);
                call.reject("permissao_instalar");
                return;
            }
            DownloadManager dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle("Redspace");
            req.setDescription("Baixando atualização...");
            req.setMimeType("application/vnd.android.package-archive");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "Redspace.apk");
            final long id = dm.enqueue(req);
            BroadcastReceiver receiver = new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    long done = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
                    if (done != id) return;
                    try { c.unregisterReceiver(this); } catch (Exception ignored) {}
                    try {
                        // So abrir o instalador se o download deu certo.
                        Cursor cur = dm.query(new DownloadManager.Query().setFilterById(id));
                        boolean ok = cur != null && cur.moveToFirst()
                                && cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                                        == DownloadManager.STATUS_SUCCESSFUL;
                        if (cur != null) cur.close();
                        if (!ok) return;
                        Uri uri = dm.getUriForDownloadedFile(id);
                        if (uri != null) {
                            Intent install = new Intent(Intent.ACTION_VIEW);
                            install.setDataAndType(uri, "application/vnd.android.package-archive");
                            install.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            c.startActivity(install);
                        }
                    } catch (Exception ignored) {}
                }
            };
            if (Build.VERSION.SDK_INT >= 33) {
                ctx.registerReceiver(receiver, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), Context.RECEIVER_EXPORTED);
            } else {
                ctx.registerReceiver(receiver, new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE));
            }
            call.resolve();
        } catch (Exception e) {
            call.reject("download falhou");
        }
    }

    @PluginMethod
    public void dismissCall(PluginCall call) {
        try {
            CallRingService.stop(getContext());
        } catch (Exception ignored) {
            // Nunca quebrar o fluxo de chamada por causa do nativo.
        }
        try {
            CallStore.clear(getContext());
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    /** Mantém a chamada viva em segundo plano (serviço em primeiro plano). */
    @PluginMethod
    public void startCall(PluginCall call) {
        try {
            String callerName = call.getString("callerName", "");
            boolean isVideo = Boolean.TRUE.equals(call.getBoolean("isVideo", false));
            CallInProgressService.start(getContext(), callerName, isVideo);
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    @PluginMethod
    public void endCall(PluginCall call) {
        try {
            CallInProgressService.stop(getContext());
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    /** Compartilhamento de tela (APK): o WebView não tem getDisplayMedia, então
     *  a captura é nativa (MediaProjection) e os quadros chegam ao JS pelo
     *  evento "screenFrame". Abre o diálogo do sistema para o usuário permitir. */
    @PluginMethod
    public void startScreenShare(PluginCall call) {
        try {
            if (getActivity() == null) {
                JSObject res = new JSObject();
                res.put("ok", false);
                call.resolve(res);
                return;
            }
            MediaProjectionManager mgr = (MediaProjectionManager) getActivity().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if (mgr == null) {
                JSObject res = new JSObject();
                res.put("ok", false);
                call.resolve(res);
                return;
            }
            startActivityForResult(call, mgr.createScreenCaptureIntent(), "onScreenShareResult");
        } catch (Exception e) {
            try {
                JSObject res = new JSObject();
                res.put("ok", false);
                call.resolve(res);
            } catch (Exception ignored) {
            }
        }
    }

    @ActivityCallback
    public void onScreenShareResult(PluginCall call, ActivityResult result) {
        try {
            if (call == null) {
                return;
            }
            JSObject denied = new JSObject();
            denied.put("ok", false);
            if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null || getActivity() == null) {
                call.resolve(denied);
                return;
            }
            MediaProjectionManager mgr = (MediaProjectionManager) getActivity().getSystemService(Context.MEDIA_PROJECTION_SERVICE);
            if (mgr == null) {
                call.resolve(denied);
                return;
            }
            MediaProjection projection = mgr.getMediaProjection(result.getResultCode(), result.getData());
            if (projection == null) {
                call.resolve(denied);
                return;
            }
            ScreenShareService.setFrameListener(new ScreenShareService.FrameListener() {
                @Override
                public void onFrame(String base64Jpeg) {
                    // O listener roda na thread de captura: avisa o JS na main.
                    new Handler(Looper.getMainLooper()).post(() -> {
                        try {
                            JSObject data = new JSObject();
                            data.put("frame", base64Jpeg);
                            notifyListeners("screenFrame", data);
                        } catch (Exception ignored) {
                        }
                    });
                }

                @Override
                public void onStopped() {
                    // Usuário parou pela UI do sistema: avisa o JS para limpar.
                    new Handler(Looper.getMainLooper()).post(() -> {
                        try {
                            notifyListeners("screenShareStopped", new JSObject());
                        } catch (Exception ignored) {
                        }
                    });
                }
            });
            ScreenShareService.setProjection(projection);
            ScreenShareService.start(getContext());
            JSObject res = new JSObject();
            res.put("ok", true);
            call.resolve(res);
        } catch (Exception e) {
            try {
                if (call != null) {
                    JSObject res = new JSObject();
                    res.put("ok", false);
                    call.resolve(res);
                }
            } catch (Exception ignored) {
            }
        }
    }

    @PluginMethod
    public void stopScreenShare(PluginCall call) {
        try {
            ScreenShareService.setFrameListener(null);
            ScreenShareService.stop(getContext());
        } catch (Exception ignored) {
        }
        call.resolve();
    }

    @PluginMethod
    public void getPendingCall(PluginCall call) {
        try {
            JSObject pending = CallStore.read(getContext());
            call.resolve(pending != null ? pending : new JSObject());
        } catch (Exception ignored) {
            call.resolve(new JSObject());
        }
    }

    @PluginMethod
    public void setApiBaseUrl(PluginCall call) {
        try {
            String url = call.getString("url", "");
            if (url != null && !url.isEmpty()) {
                CallStore.setApiBaseUrl(getContext(), url.replaceAll("/$", ""));
            }
        } catch (Exception ignored) {
        }
        call.resolve();
    }
}
