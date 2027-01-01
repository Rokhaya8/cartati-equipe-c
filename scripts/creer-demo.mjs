/**
 * Crée des données de démonstration en passant par les vraies API (rien n'est écrit directement en base) :
 * un agent, un client avec un compte de 10 000 DH, une carte classique et une carte prépayée de 150 DH,
 * un commerçant associé à la boutique, un enseignant pour le mode panne.
 *
 * Les services doivent être lancés. Les mots de passe sont tirés au hasard et enregistrés dans
 * comptes-demo.txt, ignoré par Git. Relancer le script ajoute seulement les comptes qui manquent.
 *
 *   node scripts/creer-demo.mjs
 */
import { randomInt, randomUUID } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';

const GATEWAY = process.env.CARTATI_GATEWAY_URL ?? 'http://localhost:8088';
const ACCOUNTS_FILE = fileURLToPath(new URL('../comptes-demo.txt', import.meta.url));
const ENV_FILE = process.env.CARTATI_ENV_FILE ?? fileURLToPath(new URL('../.env', import.meta.url));
const SHOP_ID = 'a0000000-0000-4000-8000-000000000001';

const env = Object.fromEntries(
  readFileSync(ENV_FILE, 'utf8')
    .split(/\r?\n/)
    .filter((line) => /^[A-Z_]+=/.test(line))
    .map((line) => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)]),
);

async function api(method, path, token, body) {
  const response = await fetch(GATEWAY + path, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await response.text();
  const json = text ? JSON.parse(text) : null;
  if (!response.ok) {
    throw new Error(`${method} ${path} : HTTP ${response.status} ${json?.code ?? ''}`);
  }
  return json;
}

const login = (phoneNumber, password) => api('POST', '/api/auth/login', null, { phoneNumber, password });

function newPassword() {
  const letters = 'abcdefghjkmnpqrstuvwxyz';
  const word = Array.from({ length: 8 }, () => letters[randomInt(letters.length)]).join('');
  return `Demo-${word}-${randomInt(100, 1000)}`;
}

const lines = existsSync(ACCOUNTS_FILE)
  ? readFileSync(ACCOUNTS_FILE, 'utf8').trimEnd().split(/\r?\n/)
  : ['Comptes de démonstration. Ne pas commiter ce fichier.', ''];
/** Comptes déjà créés, par rôle : [rôle, téléphone, mot de passe]. */
const known = new Map(
  lines.map((line) => line.trim().split(/\s+/)).filter(([, phone]) => /^0\d{9}$/.test(phone)).map((a) => [a[0], a]),
);
const save = () => writeFileSync(ACCOUNTS_FILE, lines.join('\n') + '\n', { mode: 0o600 });

/** Remplace le mot de passe provisoire, puis renvoie un jeton normal. */
async function activate(role, phoneNumber, temporaryPassword) {
  const password = newPassword();
  const first = await login(phoneNumber, temporaryPassword);
  await api('POST', '/api/auth/change-password', first.accessToken, {
    currentPassword: temporaryPassword,
    newPassword: password,
  });
  lines.push(`${role.padEnd(11)} ${phoneNumber}   ${password}`);
  save();
  return (await login(phoneNumber, password)).accessToken;
}

async function tokenOf(role) {
  const [, phoneNumber, password] = known.get(role);
  return (await login(phoneNumber, password)).accessToken;
}

async function createUser(adminToken, role, phoneNumber, firstName, lastName, nationalId) {
  const created = await api('POST', '/api/users', adminToken, { phoneNumber, firstName, lastName, nationalId, role });
  return { id: created.user.id, token: await activate(role, phoneNumber, created.temporaryPassword) };
}

try {
  const admin = known.has('ADMIN')
    ? await tokenOf('ADMIN')
    : await activate('ADMIN', env.ADMIN_PHONE, env.ADMIN_PASSWORD);
  const agent = known.has('AGENT')
    ? await tokenOf('AGENT')
    : (await createUser(admin, 'AGENT', '0611111111', 'Salma', 'Idrissi', 'DEMO-AGENT')).token;

  if (!known.has('CLIENT')) {
    const client = await createUser(admin, 'CLIENT', '0622222222', 'Yassine', 'Amrani', 'DEMO-CLIENT');
    const account = await api('POST', '/api/issuer/agent/accounts', agent, {
      ownerId: client.id,
      initialDeposit: 1_000_000,
    });
    const card = await api('POST', '/api/issuer/agent/cards', agent, { accountId: account.id });
    const prepaid = await api('POST', '/api/issuer/agent/prepaid-cards', agent, {
      ownerId: client.id,
      identityVerified: false,
    });
    await api('POST', `/api/issuer/agent/prepaid-cards/${prepaid.id}/top-ups`, agent, {
      topUpId: randomUUID(),
      amount: 15_000,
    });
    lines.push(`Compte de Yassine Amrani : 10 000,00 DH, carte ${card.maskedPan}`);
    lines.push(`Sa carte prépayée anonyme : 150,00 DH, carte ${prepaid.maskedPan}`);
    lines.push('Le numéro complet se lit dans son application : http://localhost:4300');
    save();
  }
  if (!known.has('COMMERCANT')) {
    const merchant = await createUser(admin, 'COMMERCANT', '0633333333', 'Nadia', 'Berrada', 'DEMO-COMMERCANT');
    await api('PUT', `/api/merchants/${SHOP_ID}/owner`, admin, { userId: merchant.id });
  }
  if (!known.has('ENSEIGNANT')) {
    await createUser(admin, 'ENSEIGNANT', '0644444444', 'Karim', 'Tazi', 'DEMO-ENSEIGNANT');
  }
  console.log('Terminé. Les identifiants sont dans comptes-demo.txt.');
} catch (error) {
  console.error(`Échec : ${error.message}`);
  console.error('Vérifier que tous les services sont lancés. Les comptes déjà créés sont dans comptes-demo.txt.');
  process.exit(1);
}
