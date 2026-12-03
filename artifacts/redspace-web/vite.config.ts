import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";
import path from "node:path";

const isBuild = process.argv.includes("build");
const rawPort = process.env.PORT;
const port = rawPort ? Number(rawPort) : 3000;
const apiTarget = process.env.VITE_API_URL || "http://localhost:8080";

const apiPaths = [
  "/register", "/login", "/chats", "/messages", "/user", "/users",
  "/stories", "/groups", "/friends", "/update-profile", "/update-password",
  "/uploads", "/avatars", "/api", "/cinema", "/stickers", "/block",
  "/unblock", "/blocks", "/report", "/ban-status", "/appeal", "/admin",
];

const proxyEntries: Record<string, { target: string; ws?: boolean; changeOrigin: boolean }> = {
  "/socket.io": { target: apiTarget, ws: true, changeOrigin: true },
};
for (const route of apiPaths) {
  proxyEntries[route] = { target: apiTarget, changeOrigin: true };
}

export default defineConfig({
  base: "/",
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      "@": path.resolve(import.meta.dirname, "src"),
      "@assets": path.resolve(import.meta.dirname, "..", "..", "attached_assets"),
    },
    dedupe: ["react", "react-dom"],
  },
  root: path.resolve(import.meta.dirname),
  build: {
    outDir: path.resolve(import.meta.dirname, "dist/public"),
    emptyOutDir: true,
  },
  server: {
    port,
    strictPort: true,
    host: "0.0.0.0",
    allowedHosts: true,
    headers: { "Permissions-Policy": "display-capture=*" },
    proxy: isBuild ? undefined : proxyEntries,
    fs: { strict: true },
  },
  preview: {
    port,
    host: "0.0.0.0",
    allowedHosts: true,
    headers: { "Permissions-Policy": "display-capture=*" },
  },
});
