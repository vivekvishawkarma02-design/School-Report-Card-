#!/usr/bin/env node
// Zero-dependency checker for legal-site/. Run: node scripts/check-legal-site.mjs
import { readdirSync, readFileSync, existsSync } from 'node:fs';
import { join, dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const siteDir = join(root, 'legal-site');
const BANNER = 'ड्राफ़्ट — वकील/CA की समीक्षा लंबित / Draft — pending legal review';
const DELETE_HEADING = 'Delete your account and data';
const REQUIRED = [
  'index.html', 'index.hi.html',
  'privacy-policy.html', 'privacy-policy.hi.html',
  'terms.html', 'terms.hi.html',
  'account-deletion.html', 'account-deletion.hi.html',
  'support.html', 'support.hi.html',
  '404.html', '404.hi.html',
  'style.css', 'robots.txt',
];

const errors = [];
const fail = (msg) => errors.push(msg);

if (!existsSync(siteDir)) {
  console.error('legal-site/ folder not found');
  process.exit(1);
}

const files = readdirSync(siteDir).sort();
const htmlFiles = files.filter((f) => f.endsWith('.html'));

for (const req of REQUIRED) {
  if (!files.includes(req)) fail(`missing required file: legal-site/${req}`);
}

function stripPlaceholders(text) {
  return text.replace(/\[OWNER TO CONFIRM:[^\]]*\]/g, ' ').replace(/<[^>]+>/g, ' ');
}

function parseAttributes(tag) {
  const attrs = [];
  const re = /\b(href|src)\s*=\s*(?:"([^"]*)"|'([^']*)')/gi;
  let m;
  while ((m = re.exec(tag))) attrs.push({ name: m[1].toLowerCase(), value: m[2] ?? m[3] ?? '' });
  return attrs;
}

for (const file of htmlFiles) {
  const full = join(siteDir, file);
  const raw = readFileSync(full, 'utf8');
  const text = stripPlaceholders(raw);
  const isHindi = /\.hi\.html$/.test(file);

  if (!/<html\b[^>]*\blang\s*=\s*"(en|hi)"/i.test(raw)) fail(`${file}: missing <html lang="en|hi">`);
  if (isHindi && !/<html\b[^>]*\blang\s*=\s*"hi"/i.test(raw)) fail(`${file}: Hindi page must have lang="hi"`);
  if (!isHindi && !/<html\b[^>]*\blang\s*=\s*"en"/i.test(raw)) fail(`${file}: English page must have lang="en"`);
  if (!/<title>\s*[^<\s][^<]*<\/title>/i.test(raw)) fail(`${file}: missing or empty <title>`);

  const h1Count = (raw.match(/<h1\b/gi) || []).length;
  if (h1Count !== 1) fail(`${file}: expected exactly one <h1>, found ${h1Count}`);

  if (!raw.includes(BANNER)) fail(`${file}: missing draft banner text`);

  if (/<script\b/i.test(raw)) fail(`${file}: contains <script>`);
  if (/\son[a-z]+\s*=/i.test(raw)) fail(`${file}: contains inline event handler`);
  if (/http:\/\//i.test(text)) fail(`${file}: contains http:// link`);
  if (/https?:\/\//i.test(text)) fail(`${file}: contains absolute URL outside a placeholder`);

  const tagRe = /<[a-z][^>]*\b(?:href|src)\s*=\s*(?:"[^"]*"|'[^']*')[^>]*>/gi;
  let tagMatch;
  while ((tagMatch = tagRe.exec(raw))) {
    for (const attr of parseAttributes(tagMatch[0])) {
      const v = attr.value.trim();
      if (v === '' || v.startsWith('#')) continue;
      if (/^mailto:/i.test(v)) {
        if (v.toLowerCase() !== 'mailto:vivekvishawkarma10@gmail.com') fail(`${file}: unexpected mailto address: ${v}`);
        continue;
      }
      if (/^[a-z][a-z0-9+.-]*:/i.test(v) || v.startsWith('//')) {
        fail(`${file}: external resource or non-relative link: ${v}`);
        continue;
      }
      const target = v.split('#')[0].split('?')[0];
      if (!target) continue;
      const targetPath = resolve(siteDir, target);
      if (!existsSync(targetPath)) fail(`${file}: relative link does not resolve: ${v}`);
      if (v.includes('#') && targetPath.endsWith('.html')) {
        const id = v.split('#')[1];
        if (id) {
          const targetRaw = readFileSync(targetPath, 'utf8');
          const hasId = new RegExp(`id\\s*=\\s*["']${id.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}["']`).test(targetRaw);
          if (!hasId) fail(`${file}: anchor target not found: ${v}`);
        }
      }
    }
  }

  const twin = isHindi ? file.replace(/\.hi\.html$/, '.html') : file.replace(/\.html$/, '.hi.html');
  if (!files.includes(twin)) fail(`${file}: missing language twin ${twin}`);

  if (isHindi) {
    if (!/[\u0900-\u097F]/.test(raw)) fail(`${file}: Hindi page has no Devanagari text`);
    const pRe = /<p\b[^>]*>([\s\S]*?)<\/p>/gi;
    let pm;
    while ((pm = pRe.exec(raw))) {
      const plain = pm[1].replace(/<[^>]+>/g, ' ').replace(/&[a-z#0-9]+;/gi, ' ').replace(/\[OWNER TO CONFIRM:[^\]]*\]/g, ' ').trim();
      if (plain.length > 200 && !/[\u0900-\u097F]/.test(plain)) {
        fail(`${file}: Latin-only paragraph longer than 200 chars: "${plain.slice(0, 60)}..."`);
      }
    }
  }

  const scrubbed = stripPlaceholders(raw);
  if (/\bTODO\b/.test(scrubbed)) fail(`${file}: contains TODO`);
  if (/\blorem\b/i.test(scrubbed)) fail(`${file}: contains lorem`);
  if (/example\.com/i.test(scrubbed)) fail(`${file}: contains example.com`);
  if (/www\./i.test(scrubbed)) fail(`${file}: contains www. URL`);
  const phone = scrubbed.match(/(?:\+?91[\s-]?)?(?<!\d)[6-9]\d{9}(?!\d)/);
  if (phone) fail(`${file}: contains a phone-like number outside placeholders: ${phone[0]}`);
  const emailRe = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;
  const emails = scrubbed.match(emailRe) || [];
  for (const e of emails) {
    if (e.toLowerCase() !== 'vivekvishawkarma10@gmail.com') fail(`${file}: unexpected email outside placeholders: ${e}`);
  }
  const hrefRe = /href\s*=\s*"([^"]*)"/gi;
  let hm;
  while ((hm = hrefRe.exec(raw))) {
    if (/\[OWNER TO CONFIRM/.test(hm[1])) fail(`${file}: placeholder used as a link target`);
  }
}

const deletionEn = join(siteDir, 'account-deletion.html');
if (existsSync(deletionEn)) {
  const raw = readFileSync(deletionEn, 'utf8');
  if (!raw.includes(`<h1>${DELETE_HEADING}</h1>`)) {
    fail(`account-deletion.html: missing exact heading "${DELETE_HEADING}"`);
  }
}

// LEGAL-2 checks: app names, in-app deletion strings, Transport foreground wording, no secrets or fingerprints.
const APP_NAMES = ['School Report Card', 'School Parent', 'School Transport'];
for (const f of ['privacy-policy.html', 'privacy-policy.hi.html', 'account-deletion.html', 'account-deletion.hi.html']) {
  if (!files.includes(f)) continue;
  const decoded = readFileSync(join(siteDir, f), 'utf8').replace(/&amp;/g, '&');
  for (const name of APP_NAMES) {
    if (!decoded.includes(name)) fail(`${f}: missing app name "${name}"`);
  }
}

if (existsSync(deletionEn)) {
  const decoded = readFileSync(deletionEn, 'utf8').replace(/&amp;/g, '&');
  for (const s of ['Profile & Settings', 'Delete Account & Data', 'Delete my account']) {
    if (!decoded.includes(s)) fail(`account-deletion.html: missing required string "${s}"`);
  }
}

// Pages that describe Transport location handling must say "foreground".
const TRANSPORT_PAGES = ['privacy-policy.html', 'privacy-policy.hi.html', 'account-deletion.html', 'account-deletion.hi.html'];
for (const f of TRANSPORT_PAGES) {
  if (!files.includes(f)) continue;
  const raw = readFileSync(join(siteDir, f), 'utf8');
  if (!/\bforeground\b/i.test(raw)) fail(`${f}: Transport location text must contain the word "foreground"`);
}

const SHA_COLON = /(?:\b[0-9a-fA-F]{2}:){19,}[0-9a-fA-F]{2}\b/;
const SECRET_PATTERNS = [/google-services/i, /api_key/i, /AIza/];
for (const file of htmlFiles) {
  const raw = readFileSync(join(siteDir, file), 'utf8');
  if (SHA_COLON.test(raw)) fail(`${file}: contains a SHA fingerprint pattern`);
  for (const re of SECRET_PATTERNS) {
    if (re.test(raw)) fail(`${file}: contains forbidden string ${re}`);
  }
  // "background location" is allowed only in the phrase "no background location" / "no background-location".
  const withoutNo = raw.replace(/no background[- ]location/gi, '');
  if (/background[- ]location/i.test(withoutNo)) fail(`${file}: mentions background location without "no"`);
}

if (!htmlFiles.length) fail('no HTML files found in legal-site/');

const counts = new Map();
let total = 0;
for (const file of htmlFiles) {
  const raw = readFileSync(join(siteDir, file), 'utf8');
  const n = (raw.match(/\[OWNER TO CONFIRM/g) || []).length;
  counts.set(file, n);
  total += n;
}

const pad = Math.max(...htmlFiles.map((f) => f.length), 10);
console.log('Legal site check — legal-site/\n');
console.log('Placeholders per file ([OWNER TO CONFIRM):');
for (const file of htmlFiles) {
  console.log(`  ${file.padEnd(pad)}  ${counts.get(file)}`);
}
console.log(`  ${'TOTAL'.padEnd(pad)}  ${total}\n`);

let pairs = 0;
for (const file of htmlFiles) {
  if (!file.endsWith('.hi.html') && files.includes(file.replace(/\.html$/, '.hi.html'))) pairs++;
}
const present = REQUIRED.filter((r) => files.includes(r)).length;
console.log(`Pages: ${htmlFiles.length} (${pairs} language pairs)`);
console.log(`Required files present: ${present}/${REQUIRED.length}`);
console.log(`Placeholders: ${total}\n`);

if (errors.length) {
  console.error(`FAIL — ${errors.length} problem(s):`);
  for (const e of errors) console.error(`  - ${e}`);
  process.exit(1);
}
console.log('PASS — all checks passed.');
