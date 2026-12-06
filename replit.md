# REDSPACE 2026

Aplicativo de mensagens em tempo real em português, estilo WhatsApp — com chat individual, grupos, stories, sistema de amizades e chamadas.

## Run & Operate

- `pnpm --filter @workspace/api-server run dev` — API + Socket.IO (porta 8080)
- `pnpm --filter @workspace/redspace-web run dev` — Frontend Vite (porta dinâmica)
- `pnpm run typecheck` — typecheck completo
- `pnpm run build` — build todos os pacotes

## Stack

- pnpm workspaces, Node.js 24, TypeScript 5.9
- **API**: Express 5 + Socket.IO 4 + Neon Postgres (`pg` Pool) + bcryptjs
- **Frontend**: HTML/CSS/JS puro servido pelo Vite (sem framework React)
- **Build**: esbuild (ESM bundle), socket.io externalizado
- **Android**: Capacitor 8 (`artifacts/redspace-web`, appId `com.redspace.app`); APK gerado pelo GitHub Actions (`.github/workflows/build-apk.yml`)

## Where things live

- `artifacts/api-server/src/server.ts` — servidor completo: rotas, Socket.IO e acesso ao PostgreSQL
- `artifacts/api-server/src/index.ts` — entry point; aguarda o PostgreSQL e chama `server.listen(PORT)`
- `artifacts/api-server/data/` — arquivos locais auxiliares e fila de recuperação de mídia
- `artifacts/api-server/public/uploads/` — mídias enviadas
- `artifacts/api-server/public/avatars/` — fotos de perfil
- `artifacts/redspace-web/index.html` — frontend completo (8195 linhas)
- `artifacts/redspace-web/vite.config.ts` — proxy de todas as rotas de API para porta 8080

## Architecture decisions

- **Neon Postgres é o ÚNICO banco** (`DATABASE_URL` pooled, `?sslmode=require`; `DATABASE_URL_UNPOOLED` direto para drizzle-kit/migrações). Não há mais SQLite no projeto: os arquivos `data/*.db` foram removidos e a dependência `sqlite3` foi excluída. `DATABASE_URL_CORE` / `DATABASE_URL_USERS` / `DATABASE_URL_CHAT` são só aliases legados no `server.ts`.
- **Driver**: `pg` (node-postgres) com Pool, tanto no `server.ts` quanto no `lib/db` (drizzle-orm). A API é um servidor Express + Socket.IO de longa duração, então pool persistente é o encaixe certo; o driver serverless HTTP da Neon (`@neondatabase/serverless`) é para funções serverless/edge e perderia pooling/transações aqui. A Neon é wire-compatible com `pg`; o único requisito Neon-específico é TLS, derivado do `sslmode` da URL (`_pgSslFromUrl`). O pool só desliga o TLS quando a URL traz `sslmode=disable` (Postgres local sem TLS, ex.: smoke tests).
- O servidor falha explicitamente sem `DATABASE_URL` e só aceita requisições depois de concluir o schema e carregar os usuários
- `socket.io` externalizado no esbuild para preservar o serving do `socket.io.js` estático
- Frontend HTML puro (não React) — todo o app em um único `index.html`
- Vite faz proxy interno de `/socket.io`, `/register`, `/login`, etc. → api-server porta 8080
- Autenticação via header `x-username` (stateless, sem JWT/sessão)
- Wrapper `db` em `server.ts` mantém compatibilidade com as rotas legadas e converte placeholders `?` para `$1…$N` do PostgreSQL
- **Migração legada**: na primeira subida com a tabela `users` vazia, o servidor importa `data/users.json` (se existir) e sempre mescla `data/users_registry.json` (backup em texto puro, com hashes bcrypt) para restaurar contas. Os arquivos `.db` do SQLite não eram mais lidos por nada e foram removidos.
- **APK / Capacitor**: o web usa `fetch` relativo + `io()` relativo em dev (proxy Vite). Em produção o `index.html` lê a base da API de `window.__REDSPACE_API_URL__` (injetada em build-time a partir de `VITE_API_URL`, default `https://redspace-api.onrender.com` — hostname padrão do Render, **não confirmado**; confirmar no dashboard e ajustar via variável do CI). O cliente Socket.IO é carregado do CDN (pinned 4.8.1) com fallback para o `/socket.io/socket.io.js` servido pela API, porque no APK (e no Cloudflare Pages) o caminho relativo não alcançaria a API. O registro do service worker é ignorado dentro do shell Capacitor (push web não se aplica ali).

## Product

- Cadastro e login de usuários
- Chat em tempo real (Socket.IO) com status de entrega
- Grupos com admin, moderadores e membros
- Stories com reações, visualizações e respostas
- Sistema de amizades com solicitação e aceite
- Suporte a mensagens de texto, imagem, áudio e vídeo
- Chamadas de voz/vídeo (WebRTC via Socket.IO)
- Perfil editável com avatar e bio

## User preferences

_Populate as you build — explicit user instructions worth remembering across sessions._

## Gotchas

- `socket.io` DEVE estar na lista `external` do `build.mjs` — se bundleado pelo esbuild, o servidor não consegue servir `socket.io.js` ao cliente
- O schema PostgreSQL é criado de forma idempotente no primeiro start (só `CREATE TABLE IF NOT EXISTS` e afins — compatível com Neon)
- O frontend usa o header `x-username` (não Bearer token) para autenticação nas rotas GET
- Rotas do frontend: `/chats/:me`, `/messages/:u1/:u2`, `/friends/:username` — sempre com parâmetros na URL

## Pointers

- See the `pnpm-workspace` skill for workspace structure, TypeScript setup, and package details
