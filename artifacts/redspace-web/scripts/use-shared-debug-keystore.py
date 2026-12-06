#!/usr/bin/env python3
"""Declara o keystore de debug compartilhado no build.gradle do app.

O Gradle não usa o keystore de ~/.android de forma confiável no CI (cada
runner gerava um novo e o APK saía com assinatura diferente, obrigando o
usuário a desinstalar). Por isso o keystore fixo do projeto
(artifacts/redspace-web/debug.keystore, alias androiddebugkey, senha
"android") é copiado para android/app/debug.keystore e declarado
explicitamente como signingConfigs.debug no build.gradle gerado pelo
Capacitor, e o buildTypes.debug passa a usá-lo.

Uso (no CI, depois de `cap sync`, antes do build):
    cp debug.keystore android/app/debug.keystore
    python3 scripts/use-shared-debug-keystore.py

É idempotente: se o build.gradle já tiver signingConfigs, não faz nada.
"""
import sys

PATH = "android/app/build.gradle"


def main() -> int:
    with open(PATH, encoding="utf-8") as f:
        s = f.read()

    if "signingConfigs" in s:
        print("build.gradle já tem signingConfigs — nada a fazer")
        return 0

    signing = """    signingConfigs {
        debug {
            storeFile file('debug.keystore')
            storePassword 'android'
            keyAlias 'androiddebugkey'
            keyPassword 'android'
        }
    }
"""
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
    print("build.gradle com signingConfigs.debug explícito (debug.keystore do projeto)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
