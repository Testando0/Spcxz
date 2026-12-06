import { defineConfig } from "drizzle-kit";
import path from "path";

// drizzle-kit runs migrations/DDL: use the DIRECT (unpooled) Neon URL when
// available. Neon's pooled endpoint sits behind PgBouncer in transaction mode,
// which breaks prepared statements and some DDL that drizzle-kit relies on.
// Falls back to DATABASE_URL when no unpooled URL is configured.
const url = process.env.DATABASE_URL_UNPOOLED || process.env.DATABASE_URL;

if (!url) {
  throw new Error(
    "DATABASE_URL_UNPOOLED (or DATABASE_URL), ensure the database is provisioned",
  );
}

export default defineConfig({
  schema: path.join(__dirname, "./src/schema/index.ts"),
  dialect: "postgresql",
  dbCredentials: {
    url,
  },
});
