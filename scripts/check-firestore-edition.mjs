#!/usr/bin/env node
/**
 * Harmless read-only preflight that checks the configured Firestore named
 * database's edition via Firestore Admin REST API v1 using the workflow's
 * GOOGLE_APPLICATION_CREDENTIALS service account (zero extra secrets).
 *
 * Prints one of: ENTERPRISE | STANDARD | UNKNOWN
 * Never prints OAuth tokens or service-account contents. If credentials are
 * missing or the SA lacks datastore.databases.get permission, exits non-zero
 * and writes a brief diagnostic to stderr so CI can safely fall back to the
 * firebase deploy error-message classifier.
 */

import crypto from "node:crypto";
import fs from "node:fs";
import path from "node:path";
import { pathToFileURL } from "node:url";

export function parseDatabaseEdition(payload) {
  const raw = String(
    payload?.databaseEdition ?? payload?.edition ?? ""
  ).trim().toUpperCase();
  if (raw.includes("ENTERPRISE")) return "ENTERPRISE";
  if (raw.includes("STANDARD")) return "STANDARD";
  return "UNKNOWN";
}

function base64Url(input) {
  return Buffer.from(input)
    .toString("base64")
    .replace(/=/g, "")
    .replace(/\+/g, "-")
    .replace(/\//g, "_");
}

function createSignedJwt(sa) {
  const tokenUri = sa.token_uri || "https://oauth2.googleapis.com/token";
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const payload = base64Url(
    JSON.stringify({
      iss: sa.client_email,
      scope:
        "https://www.googleapis.com/auth/cloud-platform https://www.googleapis.com/auth/datastore",
      aud: tokenUri,
      iat: now,
      exp: now + 300,
    })
  );
  const signingInput = `${header}.${payload}`;
  const signer = crypto.createSign("RSA-SHA256");
  signer.update(signingInput);
  signer.end();
  const signature = base64Url(signer.sign(sa.private_key));
  return { tokenUri, assertion: `${signingInput}.${signature}` };
}

async function fetchJsonWithTimeout(url, options, timeoutMs = 8000) {
  const res = await fetch(url, {
    ...options,
    signal: AbortSignal.timeout(timeoutMs),
  });
  const text = await res.text();
  let parsed = null;
  if (text) {
    try {
      parsed = JSON.parse(text);
    } catch {
      parsed = null;
    }
  }
  if (!res.ok) {
    const err = new Error(`HTTP ${res.status}`);
    err.httpStatus = res.status;
    throw err;
  }
  return parsed ?? {};
}

function loadDatabaseId() {
  const cfgPath = path.resolve("firebase.json");
  const cfg = JSON.parse(fs.readFileSync(cfgPath, "utf8"));
  const fsEntry = Array.isArray(cfg.firestore) ? cfg.firestore[0] : cfg.firestore;
  if (!fsEntry?.database) {
    throw new Error("firebase.json is missing firestore[].database.");
  }
  return fsEntry.database;
}

function parseArgs(argv) {
  let projectId = process.env.FIREBASE_PROJECT_ID || "";
  for (let i = 0; i < argv.length; i += 1) {
    if (argv[i] === "--project" && argv[i + 1]) {
      projectId = argv[++i];
    }
  }
  return { projectId };
}

async function main() {
  const { projectId } = parseArgs(process.argv.slice(2));
  const credPath = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!projectId || !credPath || !fs.existsSync(credPath)) {
    throw new Error("Missing project ID or GOOGLE_APPLICATION_CREDENTIALS.");
  }

  const databaseId = loadDatabaseId();
  const sa = JSON.parse(fs.readFileSync(credPath, "utf8"));
  if (!sa.client_email || !sa.private_key) {
    throw new Error("Service account JSON missing client_email or private_key.");
  }

  const { tokenUri, assertion } = createSignedJwt(sa);
  const tokenRes = await fetchJsonWithTimeout(tokenUri, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:jwt-bearer",
      assertion,
    }).toString(),
  });
  if (!tokenRes.access_token) {
    throw new Error("Token response missing access_token.");
  }

  const dbUrl = `https://firestore.googleapis.com/v1/projects/${encodeURIComponent(
    projectId
  )}/databases/${encodeURIComponent(databaseId)}`;
  const dbRes = await fetchJsonWithTimeout(dbUrl, {
    method: "GET",
    headers: { Authorization: `Bearer ${tokenRes.access_token}` },
  });

  process.stdout.write(`${parseDatabaseEdition(dbRes)}\n`);
}

const isMain = (() => {
  if (!process.argv[1]) return false;
  try {
    return import.meta.url === pathToFileURL(fs.realpathSync(process.argv[1])).href;
  } catch {
    return false;
  }
})();

if (isMain) {
  main().catch((err) => {
    process.stderr.write(`Preflight edition read skipped: ${err.message}\n`);
    process.stdout.write("UNKNOWN\n");
    process.exit(1);
  });
}
