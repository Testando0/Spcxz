package com.redspace.calls;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Diz se alguma Activity do app está em primeiro plano, observando o ciclo
 * de vida das Activities.
 *
 * Por que não usar a importância do processo (getRunningAppProcesses):
 * quando o FCM acorda o app para entregar uma mensagem, o sistema eleva a
 * importância do processo — o app parecia "visível" e o serviço nativo
 * desistia de tocar, mesmo com o app fechado. O contador de Activities
 * não tem esse problema: sem Activity retomada, o app não está visível.
 */
public class CallForegroundTracker {

    private static final AtomicInteger resumedActivities = new AtomicInteger(0);
    private static volatile boolean registered = false;

    public static synchronized void register(Application app) {
        if (app == null || registered) {
            return;
        }
        registered = true;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                resumedActivities.incrementAndGet();
            }

            @Override
            public void onActivityPaused(Activity activity) {
                resumedActivities.updateAndGet(count -> Math.max(0, count - 1));
            }

            @Override public void onActivityCreated(Activity activity, Bundle savedInstanceState) {}
            @Override public void onActivityStarted(Activity activity) {}
            @Override public void onActivityStopped(Activity activity) {}
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}
            @Override public void onActivityDestroyed(Activity activity) {}
        });
    }

    /** true quando alguma Activity está retomada (app aberto na tela). */
    public static boolean isForeground() {
        return resumedActivities.get() > 0;
    }
}
