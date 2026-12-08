#!/usr/bin/env python3
"""Declara a assinatura do APK no build.gradle do app.

O Gradle não usa o keystore de ~/.android de forma confiável no CI (cada
runner gerava um novo e o APK saía com assinatura diferente, obrigando o
usuário a desinstalar). Por isso a assinatura é declarada explicitamente
como signingConfigs.debug no build.gradle gerado pelo Capacitor, e o
buildTypes.debug passa a usá-la.

Duas fontes de chave, nesta ordem:
1. Chave de lançamento (preferida): arquivo android/app/release.keystore,
   decodificado no CI a partir do secret RELEASE_KEYSTORE_B64 do GitHub,
   com a senha no secret RELEASE_KEYSTORE_PASSWORD (variável de ambiente
   do step de build). A chave NÃO fica no repositório.
2. Chave debug antiga (fallback transitório): android/app/debug.keystore,
   copiado do repositório. Mantido só para builds antigos não quebrarem;
   será removido do repositório após a migração.

Uso (no CI, depois de `cap sync`, antes do build):
    echo "$RELEASE_KEYSTORE_B64" | base64 -d > android/app/release.keystore
    python3 scripts/use-shared-debug-keystore.py

É idempotente: se o build.gradle já tiver signingConfigs, não faz nada.
"""
import os
import sys

PATH = "android/app/build.gradle"
RELEASE_KEYSTORE = "android/app/release.keystore"


def signing_block() -> str:
    if os.path.exists(RELEASE_KEYSTORE):
        # Senha só via ambiente (secret do GitHub), nunca no código.
        return """    signingConfigs {
        debug {
            storeFile file('release.keystore')
            storeType 'PKCS12'
            storePassword System.getenv('RELEASE_KEYSTORE_PASSWORD')
            keyAlias 'redspace'
            keyPassword System.getenv('RELEASE_KEYSTORE_PASSWORD')
        }
    }
"""
    return """    signingConfigs {
        debug {
            storeFile file('debug.keystore')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
"""


def main() -> int:
    with open(PATH, encoding="utf-8") as f:
        s = f.read()

    if "signingConfigs" in s:
        print("build.gradle já tem signingConfigs — nada a fazer")
        return 0

    signing = signing_block()
    if "    buildTypes {" not in s:
        print("ERRO: bloco 'buildTypes {' não encontrado em", PATH)
        return 1
    s = s.replace("    buildTypes {", signing + "    buildTypes {", 1)

    debug_block = """        debug {
            signingConfig signingConfigs.debug
        }
"""
    s = s.replace("    buildTypes {\n", "    buildTypes {\n" + debug_block, 1)

    with open(PATH, "w", encoding="utf-8") as f:
        f.write(s)
    fonte = "release.keystore (secret do GitHub)" if os.path.exists(RELEASE_KEYSTORE) else "debug.keystore do projeto (fallback)"
    print("build.gradle com signingConfigs.debug explícito:", fonte)
    return 0


if __name__ == "__main__":
    sys.exit(main())
