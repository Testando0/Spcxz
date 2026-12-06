package com.redspace.calls;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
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
        try {
            CallForegroundTracker.register(getActivity().getApplication());
        } catch (Exception ignored) {
            // Sem o rastreador, o serviço nativo assume que o app não está
            // visível e toca — comportamento seguro por padrão.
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
