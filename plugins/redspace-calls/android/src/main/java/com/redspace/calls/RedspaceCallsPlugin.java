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
