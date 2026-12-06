// Gera as imagens-fonte do @capacitor/assets a partir do logo que já existe
// no repo (public/icons/icon-512.png), sem precisar commitar binários.
// Uso: node scripts/generate-assets.mjs  (rodado pelo CI antes de
// `capacitor-assets generate --android`).
//
// Por que o sharp vem via @capacitor/assets: o sharp é dependência transitiva
// do @capacitor/assets e o pnpm não o expõe como dependência direta deste
// pacote. Resolvemos o caminho real (realpath) do package.json do
// @capacitor/assets e pedimos o sharp a partir dele — funciona no layout
// do pnpm, que é o instalador usado aqui e no CI.
import { createRequire } from "node:module";
import { mkdirSync, realpathSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const webDir = path.resolve(__dirname, "..");

const assetsPkgPath = realpathSync(
  path.join(webDir, "node_modules", "@capacitor", "assets", "package.json"),
);
const requireFromAssets = createRequire(assetsPkgPath);
const sharp = requireFromAssets("sharp");

const LOGO = path.join(webDir, "public", "icons", "icon-512.png");
const OUT = path.join(webDir, "assets");

// O logo 512x512 tem o símbolo "R" nas linhas ~144–317 e o wordmark
// "REDSPACE" nas linhas ~338–374. O ícone do app usa só o símbolo.
const SYMBOL_CROP = { left: 50, top: 130, width: 380, height: 200 };

async function main() {
  // O diretório de saída não existe num checkout limpo (assets/ é gerado
  // e ignorado pelo git); sem ele o sharp falha com "No such file or
  // directory" ao escrever o primeiro arquivo.
  mkdirSync(OUT, { recursive: true });

  const logo = sharp(LOGO);
  const meta = await logo.metadata();
  if (meta.width !== 512 || meta.height !== 512) {
    throw new Error(`Esperava logo 512x512, veio ${meta.width}x${meta.height}`);
  }

  // assets/icon.png — símbolo recortado, ~512px de largura, centralizado
  // num canvas preto 1024x1024 (o safe-zone do ícone adaptativo corta as
  // bordas, por isso o símbolo fica menor que o canvas).
  // O símbolo ocupa ~339px dos 380px do recorte; ampliar o recorte para
  // 573px deixa o símbolo com ~511px de largura no canvas (igual ao ícone
  // gerado antes, que serve de referência).
  const symbol = await sharp(LOGO)
    .extract(SYMBOL_CROP)
    .resize({ width: 573 })
    .toBuffer();
  const symbolMeta = await sharp(symbol).metadata();
  await sharp({
    create: {
      width: 1024,
      height: 1024,
      channels: 3,
      background: { r: 0, g: 0, b: 0 },
    },
  })
    .composite([
      {
        input: symbol,
        top: Math.round((1024 - symbolMeta.height) / 2) + 38,
        left: Math.round((1024 - symbolMeta.width) / 2),
      },
    ])
    .png()
    .toFile(path.join(OUT, "icon.png"));

  // assets/icon-background.png — fundo sólido preto do ícone adaptativo.
  await sharp({
    create: {
      width: 1024,
      height: 1024,
      channels: 3,
      background: { r: 0, g: 0, b: 0 },
    },
  })
    .png()
    .toFile(path.join(OUT, "icon-background.png"));

  // assets/splash.png e splash-dark.png — logo inteiro (512) ampliado para
  // ~1101px e centralizado num canvas preto 2732x2732. O tema do app já é
  // escuro, então o splash claro e o escuro são iguais.
  const splashLogo = await sharp(LOGO).resize({ width: 1101 }).toBuffer();
  for (const name of ["splash.png", "splash-dark.png"]) {
    await sharp({
      create: {
        width: 2732,
        height: 2732,
        channels: 3,
        background: { r: 0, g: 0, b: 0 },
      },
    })
      .composite([
        {
          input: splashLogo,
          top: Math.round((2732 - 1101) / 2),
          left: Math.round((2732 - 1101) / 2),
        },
      ])
      .png()
      .toFile(path.join(OUT, name));
  }

  console.log("assets gerados em", OUT);
}

await main();
