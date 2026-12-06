import { drizzle } from "drizzle-orm/node-postgres";
import pg from "pg";
import * as schema from "./schema";

const { Pool } = pg;

if (!process.env.DATABASE_URL) {
  throw new Error(
    "DATABASE_URL must be set. Did you forget to provision a database?",
  );
}

// Driver decision (Neon): keep `pg` (node-postgres) with a connection Pool.
// REDSPACE's API is a long-lived Express + Socket.IO server, so a persistent
// pool is the right fit. Neon's serverless HTTP driver (@neondatabase/serverless)
// is designed for serverless/edge functions (one query per HTTP round-trip, no
// pooling); using it here would add latency and lose pooling/transactions for
// no benefit. Neon Postgres is wire-compatible with `pg`, so the only
// Neon-specific requirement is TLS (see _pgSslFromUrl).
function _pgSslFromUrl(url: string): { rejectUnauthorized: boolean } | undefined {
  try {
    const sslmode = new URL(url).searchParams.get("sslmode");
    if (sslmode === "disable") return undefined;
  } catch {}
  return { rejectUnauthorized: false };
}

export const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  ssl: _pgSslFromUrl(process.env.DATABASE_URL),
});
export const db = drizzle(pool, { schema });

export * from "./schema";
