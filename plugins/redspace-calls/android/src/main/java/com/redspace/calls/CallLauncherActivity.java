package com.redspace.calls;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/**
 * Atividade transparente que só abre o app (MainActivity) e some. Com
 * showWhenLocked + turnScreenOn no manifest, a tela de chamada do app aparece
 * até com o celular bloqueado quando a notificação usa full-screen intent.
 */
public class CallLauncherActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                startActivity(launch);
            }
        } catch (Exception ignored) {
        }
        finish();
    }
}
