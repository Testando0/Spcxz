package com.redspace.calls;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.security.MessageDigest;

/**
 * Verificação de assinatura do app (anti-repacotamento).
 *
 * Ferramentas de clonagem repacotam o APK e assinam com outra chave.
 * Aqui o app confere, ao abrir, se o certificado de assinatura é o
 * oficial do Redspace (chave guardada nos Secrets do GitHub). Se não
 * for, o plugin bloqueia o uso com um aviso de cópia não autorizada.
 *
 * Se a chave de assinatura um dia mudar, atualize EXPECTED_SHA256 para
 * o SHA-256 do novo certificado ANTES de publicar o APK assinado com
 * ela, senão o app oficial se bloqueia.
 */
public final class SignatureGuard {

    // SHA-256 do certificado oficial (CN=Redspace, O=Redzin).
    private static final String EXPECTED_SHA256 =
            "73001fea9347814ca385386b5b20e6f5df856ac83d63fbf28aa48b8cd42f126a";

    private SignatureGuard() {
    }

    public static boolean isOfficial(Context context) {
        try {
            if (!"com.redspace.app".equals(context.getPackageName())) {
                return false;
            }
            PackageManager pm = context.getPackageManager();
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = pm.getPackageInfo(
                        context.getPackageName(),
                        PackageManager.GET_SIGNING_CERTIFICATES);
                if (info.signingInfo == null) return false;
                signatures = info.signingInfo.getApkContentsSigners();
            } else {
                @SuppressWarnings("deprecation")
                PackageInfo info = pm.getPackageInfo(
                        context.getPackageName(),
                        PackageManager.GET_SIGNATURES);
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) return false;
            for (Signature signature : signatures) {
                if (EXPECTED_SHA256.equals(sha256Hex(signature.toByteArray()))) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            // Erro ao ler a assinatura não pode bloquear o app oficial.
            return true;
        }
    }

    private static String sha256Hex(byte[] data) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(data);
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
