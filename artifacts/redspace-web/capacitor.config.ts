import type { CapacitorConfig } from "@capacitor/cli";

const config: CapacitorConfig = {
  appId: "com.redspace.app",
  appName: "Redspace",
  webDir: "dist/public",
  // A API de produção é alcançada via VITE_API_URL (build-time) — ver o bloco
  // "API BASE" no index.html. Em dev o proxy do Vite continua valendo.
  server: {
    androidScheme: "https",
  },
  android: {
    allowMixedContent: false,
  },
};

export default config;
