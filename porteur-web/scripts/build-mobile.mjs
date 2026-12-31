import { spawnSync } from 'node:child_process';
import { writeFileSync } from 'node:fs';

function httpsOrigin(name) {
  const value = process.env[name];
  if (!value) throw new Error(`Set ${name} to the deployed HTTPS origin.`);
  const url = new URL(value);
  if (url.protocol !== 'https:' || url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
    throw new Error(`${name} must be an HTTPS origin without a path.`);
  }
  return url.origin;
}

const apiOrigin = httpsOrigin('CARTATI_API_ORIGIN');
const shopOrigin = httpsOrigin('CARTATI_SHOP_ORIGIN');
const npm = process.platform === 'win32' ? 'npm.cmd' : 'npm';
const build = spawnSync(npm, ['run', 'build'], { stdio: 'inherit' });
if (build.error) throw build.error;
if (build.status !== 0) process.exit(build.status ?? 1);
writeFileSync(new URL('../dist/porteur-web/browser/cartati-config.js', import.meta.url), [
  `globalThis.cartatiApiOrigin = ${JSON.stringify(apiOrigin)};`,
  `globalThis.cartatiShopOrigin = ${JSON.stringify(shopOrigin)};`,
  '',
].join('\n'));
