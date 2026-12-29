#!/usr/bin/env node
/**
 * Syncs the AUNIX GitHub Pages website (gh-pages) with the latest published
 * GitHub Release — updating version.json, static SEO/fallback metadata in
 * index.html and faq.html, the release history snapshot, and sitemap.xml.
 *
 * Usage:
 *   node scripts/sync-website.mjs --site-dir <path-to-gh-pages> [--tag v1.8.1-Stable]
 *   node scripts/sync-website.mjs --site-dir <path-to-gh-pages> --manifest <local-json>
 *
 * Zero third-party dependencies (Node 22+ built-in fetch). Writes BOM-free UTF-8.
 */

import fs from 'node:fs';
import path from 'node:path';

const args = process.argv.slice(2);
function getArg(flag, fallback = '') {
  const i = args.indexOf(flag);
  return i >= 0 && i + 1 < args.length ? args[i + 1] : fallback;
}

const REPO = process.env.GITHUB_REPOSITORY || getArg('--repo', 'yuan-desu-ultea/Y-Play');
const SITE_DIR = path.resolve(getArg('--site-dir', '.'));
const TAG_OVERRIDE = getArg('--tag', '');
const MANIFEST_PATH = getArg('--manifest', '');
const TOKEN = process.env.GITHUB_TOKEN || process.env.GH_TOKEN || '';
const TEST_COUNT = getArg('--tests', '');
const TEST_FILES = getArg('--test-files', '');

const ABI_KEYS = ['arm64-v8a', 'armeabi-v7a', 'x86_64', 'x86'];

function fmtMb(bytes) {
  return (Number(bytes || 0) / (1024 * 1024)).toFixed(1) + ' MB';
}

function shortSha(sha) {
  const s = String(sha || '');
  return s.length > 16 ? `${s.slice(0, 8)}\u2026${s.slice(-6)}` : s;
}

function fmtDateHuman(iso) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return '29 Dec 2026';
  return d.toLocaleDateString('en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    timeZone: 'UTC',
  });
}

function fmtDateIsoDay(iso) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return new Date().toISOString().slice(0, 10);
  return d.toISOString().slice(0, 10);
}

function escHtml(str) {
  return String(str || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function parseVersionCode(body, fallback) {
  const m = String(body || '').match(/versionCode\s*[:=]\s*(\d+)/i);
  return m ? Number(m[1]) : fallback;
}

function parseShaFromBody(body, assetName) {
  const escaped = assetName.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
  const m = String(body || '').match(new RegExp(escaped + '[\\s\\S]{0,160}?\\b([a-fA-F0-9]{64})\\b'));
  return m ? m[1].toLowerCase() : '';
}

function parseNotes(body) {
  const lines = String(body || '').split(/\r?\n/);
  const notes = [];
  let inNotes = false;
  for (const raw of lines) {
    const line = raw.trim();
    if (/^#{1,3}\s*(what'?s\s+new|highlights|changes|release\s+notes)/i.test(line)) {
      inNotes = true;
      continue;
    }
    if (inNotes && /^#{1,3}\s+/.test(line)) break;
    if (inNotes && /^[-*]\s+/.test(line)) {
      const clean = line
        .replace(/^[-*]\s+/, '')
        .replace(/\*\*/g, '')
        .replace(/`/g, '')
        .trim();
      if (clean && !/^versionCode\b/i.test(clean)) notes.push(clean);
    }
  }
  if (!notes.length) {
    for (const raw of lines) {
      const line = raw.trim();
      if (/^[-*]\s+/.test(line) && !/\.apk/i.test(line) && !/sha-?256/i.test(line)) {
        const clean = line.replace(/^[-*]\s+/, '').replace(/\*\*/g, '').replace(/`/g, '').trim();
        if (clean) notes.push(clean);
      }
      if (notes.length >= 6) break;
    }
  }
  return notes.slice(0, 6);
}

async function ghJson(url) {
  const headers = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'aunix-website-sync/1.0',
  };
  if (TOKEN) headers.Authorization = `Bearer ${TOKEN}`;
  const res = await fetch(url, { headers });
  if (!res.ok) {
    throw new Error(`GitHub API ${res.status} for ${url}: ${await res.text()}`);
  }
  return res.json();
}

function detectApkAbi(name) {
  const low = name.toLowerCase();
  if (!low.endsWith('.apk')) return '';
  if (low.includes('universal')) return 'universal';
  if (low.includes('arm64-v8a')) return 'arm64-v8a';
  if (low.includes('armeabi-v7a')) return 'armeabi-v7a';
  if (low.includes('x86_64')) return 'x86_64';
  if (/\bx86\b/.test(low) || low.includes('-x86-')) return 'x86';
  return '';
}

function manifestFromRelease(rel, prevManifest) {
  const tag = String(rel.tag_name || '').trim();
  const versionName = tag.replace(/^v/i, '');
  const versionCode = parseVersionCode(rel.body, (prevManifest?.versionCode || 0) + 1);
  const assets = Array.isArray(rel.assets) ? rel.assets : [];

  const abiUrls = {};
  let universal = null;

  for (const a of assets) {
    const abi = detectApkAbi(a.name || '');
    if (!abi) continue;
    const rawDigest = String(a.digest || '');
    let sha256 = rawDigest.startsWith('sha256:') ? rawDigest.slice(7).toLowerCase() : '';
    if (!sha256) sha256 = parseShaFromBody(rel.body, a.name || '');
    const entry = {
      url: a.browser_download_url,
      sha256,
      sizeBytes: Number(a.size || 0),
    };
    if (abi === 'universal') {
      universal = entry;
    } else if (ABI_KEYS.includes(abi)) {
      abiUrls[abi] = entry;
    }
  }

  const primary = universal || abiUrls['arm64-v8a'];
  if (!primary || !primary.url) {
    throw new Error(`Release ${tag} has no recognizable APK assets.`);
  }

  const notes = parseNotes(rel.body);
  const finalNotes = notes.length ? notes : (prevManifest?.notes || []);

  return {
    versionCode,
    versionName,
    channel: rel.prerelease ? 'beta' : 'stable',
    prerelease: Boolean(rel.prerelease),
    minSdk: prevManifest?.minSdk || 29,
    minSupportedVersionCode: prevManifest?.minSupportedVersionCode || 1,
    mandatory: false,
    publishedAt: rel.published_at || new Date().toISOString(),
    releasePageUrl: rel.html_url || `https://github.com/${REPO}/releases/tag/${tag}`,
    apkUrl: primary.url,
    sha256: primary.sha256,
    sizeBytes: primary.sizeBytes,
    abiUrls,
    notes: finalNotes,
    changelog: finalNotes,
  };
}

function writeUtf8(filePath, content) {
  fs.writeFileSync(filePath, content.replace(/^\uFEFF/, ''), 'utf8');
}

function readUtf8(filePath) {
  return fs.readFileSync(filePath, 'utf8').replace(/^\uFEFF/, '');
}

function updateIndexHtml(html, m, releases) {
  const tag = `v${m.versionName}`;
  const humanDate = fmtDateHuman(m.publishedAt);
  const isoDay = fmtDateIsoDay(m.publishedAt);
  const arm = m.abiUrls?.['arm64-v8a'];
  const v7a = m.abiUrls?.['armeabi-v7a'];
  const x64 = m.abiUrls?.['x86_64'];
  const x86 = m.abiUrls?.['x86'];

  let out = html;

  // 1. Meta & JSON-LD
  out = out.replace(
    /(<meta name="twitter:title" content="AUNIX )v[\w.-]+( for Android" \/>)/,
    `$1${tag}$2`
  );
  out = out.replace(
    /("softwareVersion":\s*")[^"]+(")/,
    `$1${m.versionName}$2`
  );
  if (arm?.url) {
    out = out.replace(/("downloadUrl":\s*")[^"]+(")/, `$1${arm.url}$2`);
  }

  // 2. Any inline data-ver-label / data-ver-code / data-ver-date / data-release-url
  out = out.replace(/(<[^>]*data-ver-label[^>]*>)[^<]*(<\/)/g, `$1${tag}$2`);
  out = out.replace(/(<[^>]*data-ver-code[^>]*>)[^<]*(<\/)/g, `$1Build ${m.versionCode}$2`);
  out = out.replace(/(<[^>]*data-ver-date[^>]*>)[^<]*(<\/)/g, `$1${humanDate}$2`);
  out = out.replace(
    /(data-release-url\s+href=")[^"]+(")/g,
    `$1${m.releasePageUrl}$2`
  );

  // 3. Inline ABI URLs, sizes & SHAs
  const bindAbi = (entry, pref) => {
    if (!entry) return;
    const sizeTxt = fmtMb(entry.sizeBytes);
    const short = shortSha(entry.sha256);
    out = out.replace(new RegExp(`(<[^>]*data-${pref}-size[^>]*>)[^<]*(<\\/)`, 'g'), `$1${sizeTxt}$2`);
    out = out.replace(new RegExp(`(data-${pref}-url\\s+href=")[^"]+(")`, 'g'), `$1${entry.url}$2`);
    out = out.replace(new RegExp(`(<[^>]*data-${pref}-sha(?!-)[^>]*>)[^<]*(<\\/)`, 'g'), `$1${entry.sha256}$2`);
    out = out.replace(new RegExp(`(<[^>]*data-${pref}-sha-short[^>]*>)[^<]*(<\\/)`, 'g'), `$1${short}$2`);
    out = out.replace(new RegExp(`(data-${pref}-sha-copy\\s+data-copy=")[^"]+(")`, 'g'), `$1${entry.sha256}$2`);
  };
  bindAbi(arm, 'arm');
  bindAbi(v7a, 'v7a');
  bindAbi(x64, 'x64');
  bindAbi(x86, 'x86');
  bindAbi({ url: m.apkUrl, sha256: m.sha256, sizeBytes: m.sizeBytes }, 'univ');

  // 4. Static copy references (CTA, FAQ snippet, review tags, cached fallback note, certutil/sha256sum)
  out = out.replace(/Get v[\w.-]+ &rarr;/g, `Get ${tag} &rarr;`);
  out = out.replace(
    /(href="https:\/\/github\.com\/yuan-desu-ultea\/Y-Play\/issues\/new\?title=%5B(?:Feedback|Review)%5D%20AUNIX%20)v[\w.-]+/g,
    `$1${tag}`
  );
  out = out.replace(
    /(<span class="review-ver tnum">)v[\w.-]+(<\/span>)/g,
    `$1${tag}$2`
  );
  out = out.replace(
    /showing cached values published [^.<]+\./g,
    `showing cached values published ${humanDate}.`
  );
  if (arm?.url) {
    const armFile = path.basename(new URL(arm.url).pathname);
    out = out.replace(
      /(certutil -hashfile )[^\s]+( SHA256)/,
      `$1${armFile}$2`
    );
    out = out.replace(
      /(sha256sum )[^\s]+(<\/code>)/,
      `$1${armFile}$2`
    );
    out = out.replace(
      /(<code>arm64-v8a<\/code> \(~)[\d.]+ MB(\))/g,
      `$1${fmtMb(arm.sizeBytes)}$2`
    );
  }
  out = out.replace(
    /(Universal \(~)[\d.]+ MB(\))/g,
    `$1${fmtMb(m.sizeBytes)}$2`
  );

  // 5. Release Notes list fallback
  if (Array.isArray(m.notes) && m.notes.length) {
    const checkSvg =
      '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m5 12 4.5 4.5L19 7"/></svg>';
    const liHtml = m.notes
      .map((line) => `              <li>${checkSvg}<span>${escHtml(line)}</span></li>`)
      .join('\n');
    out = out.replace(
      /(<ul class="notes-list" id="releaseNotesList">)[\s\S]*?(<\/ul>)/,
      `$1\n${liHtml}\n            $2`
    );
  }

  // 6. Optional test count update
  if (TEST_COUNT) {
    out = out.replace(
      /(<span class="proof-num tnum">)\d+(<\/span>\s*<span class="proof-label">Unit tests across )\d+( files<\/span>)/,
      `$1${TEST_COUNT}$2${TEST_FILES || '32'}$3`
    );
    if (TEST_FILES) {
      out = out.replace(
        /backed by \d+ unit tests across \d+ test files\./,
        `backed by ${TEST_COUNT} unit tests across ${TEST_FILES} test files.`
      );
    }
  }

  // 7. Release history snapshot & live count
  if (Array.isArray(releases) && releases.length) {
    const published = releases.filter((r) => !r.draft);
    const recent = published.slice(0, 8);
    const rowsHtml = recent
      .map((r) => {
        const t = escHtml(r.tag_name || '');
        const d = escHtml((r.published_at || '').slice(0, 10));
        const n = escHtml(r.name || r.tag_name || '');
        const u = escHtml(r.html_url || `https://github.com/${REPO}/releases`);
        return `              <div class="rel-row"><span class="rel-tag">${t}</span><span class="rel-date">${d}</span><span class="rel-title">${n}</span><a class="rel-link" href="${u}">Release &rarr;</a></div>`;
      })
      .join('\n');
    out = out.replace(
      /(<div class="rel-list" id="releaseHistoryList">)[\s\S]*?(<\/div>\s*<div class="rel-status-note" id="relHistoryStatus">)/,
      `$1\n${rowsHtml}\n            $2`
    );
    out = out.replace(
      /(<div class="rel-status-note" id="relHistoryStatus">)Snapshot verified from GitHub Releases API \([^)]+\)\./,
      `$1Snapshot verified from GitHub Releases API (${isoDay}).`
    );
    out = out.replace(
      /(<span id="liveReleasesInfo">Published on GitHub Releases &middot; )\d+( releases tracked openly<\/span>)/,
      `$1${published.length}$2`
    );
  }

  return out;
}

function updateFaqHtml(html, m) {
  const tag = `v${m.versionName}`;
  const arm = m.abiUrls?.['arm64-v8a'];
  let out = html;

  out = out.replace(
    /(<meta name="description" content="Search all 24 frequently asked questions about AUNIX )v[\w.-]+/,
    `$1${tag}`
  );
  out = out.replace(
    /(<meta name="twitter:description" content="24 searchable answers covering AUNIX )v[\w.-]+/,
    `$1${tag}`
  );
  out = out.replace(/(<[^>]*data-ver-label[^>]*>)[^<]*(<\/)/g, `$1${tag}$2`);
  out = out.replace(/(<[^>]*data-ver-code[^>]*>)[^<]*(<\/)/g, `$1Build ${m.versionCode}$2`);
  out = out.replace(
    /(href="https:\/\/github\.com\/yuan-desu-ultea\/Y-Play\/issues\/new\?title=%5BFeedback%5D%20AUNIX%20)v[\w.-]+/g,
    `$1${tag}`
  );
  if (arm?.sizeBytes) {
    out = out.replace(/arm64-v8a \(~[\d.]+ MB\)/g, `arm64-v8a (~${fmtMb(arm.sizeBytes)})`);
    out = out.replace(/<code>arm64-v8a<\/code> \(~[\d.]+ MB\)/g, `<code>arm64-v8a</code> (~${fmtMb(arm.sizeBytes)})`);
  }
  out = out.replace(/Universal \(~[\d.]+ MB\)/g, `Universal (~${fmtMb(m.sizeBytes)})`);
  return out;
}

function updateSitemap(xml, m) {
  const isoDay = fmtDateIsoDay(m.publishedAt);
  return xml.replace(/<lastmod>\d{4}-\d{2}-\d{2}<\/lastmod>/g, `<lastmod>${isoDay}</lastmod>`);
}

async function main() {
  const versionPath = path.join(SITE_DIR, 'version.json');
  const indexPath = path.join(SITE_DIR, 'index.html');
  const faqPath = path.join(SITE_DIR, 'faq.html');
  const sitemapPath = path.join(SITE_DIR, 'sitemap.xml');

  const prevManifest = fs.existsSync(versionPath)
    ? JSON.parse(readUtf8(versionPath))
    : {};

  let manifest;
  let releases = [];

  if (MANIFEST_PATH) {
    manifest = JSON.parse(readUtf8(path.resolve(MANIFEST_PATH)));
    try {
      releases = await ghJson(`https://api.github.com/repos/${REPO}/releases?per_page=100`);
    } catch {
      releases = [];
    }
  } else {
    releases = await ghJson(`https://api.github.com/repos/${REPO}/releases?per_page=100`);
    const target = TAG_OVERRIDE
      ? releases.find((r) => r.tag_name === TAG_OVERRIDE)
      : releases.find((r) => !r.draft && !r.prerelease);
    if (!target) {
      throw new Error(
        TAG_OVERRIDE
          ? `Release tag ${TAG_OVERRIDE} not found in ${REPO}.`
          : `No published non-prerelease found in ${REPO}.`
      );
    }
    manifest = manifestFromRelease(target, prevManifest);
  }

  writeUtf8(versionPath, JSON.stringify(manifest, null, 2) + '\n');
  console.log(`Updated ${versionPath} -> v${manifest.versionName} (Build ${manifest.versionCode})`);

  if (fs.existsSync(indexPath)) {
    const updated = updateIndexHtml(readUtf8(indexPath), manifest, releases);
    writeUtf8(indexPath, updated);
    console.log(`Updated ${indexPath}`);
  }
  if (fs.existsSync(faqPath)) {
    const updated = updateFaqHtml(readUtf8(faqPath), manifest);
    writeUtf8(faqPath, updated);
    console.log(`Updated ${faqPath}`);
  }
  if (fs.existsSync(sitemapPath)) {
    const updated = updateSitemap(readUtf8(sitemapPath), manifest);
    writeUtf8(sitemapPath, updated);
    console.log(`Updated ${sitemapPath}`);
  }
  const siteJsPath = path.join(SITE_DIR, 'assets', 'site.js');
  if (fs.existsSync(siteJsPath)) {
    const tag = `v${manifest.versionName}`;
    const updated = readUtf8(siteJsPath).replace(
      /(\|\|\s*")v[\w.-]+(";)/g,
      `$1${tag}$2`
    );
    writeUtf8(siteJsPath, updated);
    console.log(`Updated ${siteJsPath}`);
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
