#!/usr/bin/env node
/**
 * Y Play v1.2.0 — Standalone Web App & Companion Streaming Server
 *
 * Serves the static Y Play Web App (PWA) and provides bounded-concurrency
 * stream resolution (yt-dlp + Piped + Invidious), HLS/Range media proxying,
 * Extension Repo fetching, disk/metadata cache management, and attachment downloads.
 */

import http from 'node:http';
import fs from 'node:fs';
import fsp from 'node:fs/promises';
import path from 'node:path';
import os from 'node:os';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { execFileSync, spawn } from 'node:child_process';
import { Readable } from 'node:stream';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

const DEFAULT_PORT = Number(process.env.YPLAY_PORT || process.env.PORT || 4173);
const HOST = process.env.YPLAY_HOST || '127.0.0.1';
const CACHE_DIR = path.join(os.tmpdir(), 'yplay_web_cache');
const MAX_CONCURRENT_RESOLVES = 4;
const MAX_CONCURRENT_PROXIES = 12;
const MAX_BODY_BYTES = 2 * 1024 * 1024;
const MAX_REPO_BYTES = 4 * 1024 * 1024;
const MAX_DISK_CACHE_ENTRY_BYTES = 48 * 1024 * 1024;

// Streaming instance lists & API keys stay private outside Git:
// supply them via runtime request `serverUrl`, environment variables
// (YPLAY_PIPED_SERVERS / YPLAY_INVIDIOUS_SERVERS), or gitignored web/servers.local.json.
function loadLocalServerConfig() {
  const cfgPath = path.join(__dirname, 'servers.local.json');
  try {
    if (fs.existsSync(cfgPath)) {
      const parsed = JSON.parse(fs.readFileSync(cfgPath, 'utf8'));
      return parsed && typeof parsed === 'object' ? parsed : {};
    }
  } catch {}
  return {};
}

function getConfiguredServers(kind, customServerUrl = '') {
  const list = [];
  if (customServerUrl && isHttpUrl(customServerUrl)) {
    list.push(customServerUrl.replace(/\/+$/, ''));
  }
  const envKey = kind === 'piped' ? 'YPLAY_PIPED_SERVERS' : 'YPLAY_INVIDIOUS_SERVERS';
  const envVal = String(process.env[envKey] || '').trim();
  if (envVal) {
    for (const entry of envVal.split(',').map((s) => s.trim()).filter((s) => isHttpUrl(s))) {
      const clean = entry.replace(/\/+$/, '');
      if (!list.includes(clean)) list.push(clean);
    }
  }
  const localCfg = loadLocalServerConfig();
  const cfgArr = Array.isArray(localCfg[kind]) ? localCfg[kind] : [];
  for (const entry of cfgArr) {
    if (typeof entry === 'string' && isHttpUrl(entry.trim())) {
      const clean = entry.trim().replace(/\/+$/, '');
      if (!list.includes(clean)) list.push(clean);
    }
  }
  return list;
}

const MIME_MAP = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.mjs': 'application/javascript; charset=utf-8',
  '.webmanifest': 'application/manifest+json; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+json' === '' ? 'image/svg+xml' : 'image/svg+xml',
  '.png': 'image/png',
  '.css': 'text/css; charset=utf-8',
  '.vtt': 'text/vtt; charset=utf-8'
};

let cacheConfig = {
  mediaLimitMb: 128,
  streamTtlMin: 20,
  httpLimitMb: 64
};

const streamMetaCache = new Map(); // cacheKey -> { expiresAt, payload, bytes }
const proxyTokens = new Map();     // token -> { url, headers, mimeType, createdAt }
const diskCacheIndex = new Map();  // key -> { file, bytes, mimeType, lastAccess }

let activeResolves = 0;
let activeProxies = 0;

function findBinary(name, wingetHints = []) {
  const cmd = process.platform === 'win32' ? 'where.exe' : 'which';
  try {
    const out = execFileSync(cmd, [name], { encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] })
      .split(/\r?\n/)
      .map((s) => s.trim())
      .filter(Boolean);
    if (out.length && fs.existsSync(out[0])) return out[0];
  } catch {}
  for (const hint of wingetHints) {
    if (hint && fs.existsSync(hint)) return hint;
  }
  const wingetBase = path.join(os.homedir(), 'AppData', 'Local', 'Microsoft', 'WinGet', 'Packages');
  if (process.platform === 'win32' && fs.existsSync(wingetBase)) {
    const targetExe = name.endsWith('.exe') ? name : `${name}.exe`;
    try {
      for (const pkg of fs.readdirSync(wingetBase)) {
        if (!pkg.toLowerCase().includes(name.replace('.exe', '').toLowerCase())) continue;
        const pkgDir = path.join(wingetBase, pkg);
        const direct = path.join(pkgDir, targetExe);
        if (fs.existsSync(direct)) return direct;
        for (const sub of fs.readdirSync(pkgDir)) {
          const nested = path.join(pkgDir, sub, targetExe);
          if (fs.existsSync(nested)) return nested;
          const nestedBin = path.join(pkgDir, sub, 'bin', targetExe);
          if (fs.existsSync(nestedBin)) return nestedBin;
        }
      }
    } catch {}
  }
  return null;
}

const YTDLP_BIN = findBinary('yt-dlp');
const FFMPEG_BIN = findBinary('ffmpeg');
let ytdlpVersion = null;
if (YTDLP_BIN) {
  try {
    ytdlpVersion = execFileSync(YTDLP_BIN, ['--version'], { encoding: 'utf8', timeout: 4000 }).trim();
  } catch {}
}

fs.mkdirSync(CACHE_DIR, { recursive: true });

function extractYouTubeId(rawUrl) {
  try {
    const u = new URL(rawUrl);
    const h = u.hostname.toLowerCase().replace(/^www\./, '');
    if (h === 'youtu.be') return u.pathname.replace(/^\/+/, '').split('/')[0] || null;
    if (h === 'youtube.com' || h === 'm.youtube.com' || h === 'music.youtube.com' || h === 'youtube-nocookie.com') {
      if (u.pathname === '/watch') return u.searchParams.get('v');
      const m = u.pathname.match(/^\/(?:shorts|live|embed|v)\/([A-Za-z0-9_-]{6,})/);
      if (m) return m[1];
    }
  } catch {}
  return null;
}

function isHttpUrl(rawUrl) {
  try {
    const u = new URL(rawUrl);
    return u.protocol === 'http:' || u.protocol === 'https:';
  } catch {
    return false;
  }
}

function sanitizeFileBase(name) {
  return String(name || 'YPlay_Media')
    .replace(/[\\/:*?"<>|\u0000-\u001f]+/g, ' ')
    .replace(/\s+/g, ' ')
    .replace(/^\.+|\.+$/g, '')
    .trim()
    .slice(0, 72) || 'YPlay_Media';
}

function sendJson(res, code, data) {
  const json = typeof data === 'string' ? data : JSON.stringify(data);
  res.writeHead(code, {
    'Content-Type': 'application/json; charset=utf-8',
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Range'
  });
  res.end(json);
}

function sendError(res, code, message) {
  sendJson(res, code, { ok: false, error: message });
}

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let size = 0;
    req.on('data', (c) => {
      size += c.length;
      if (size > MAX_BODY_BYTES) {
        reject(new Error('Request payload too large'));
        req.destroy();
        return;
      }
      chunks.push(c);
    });
    req.on('end', () => {
      try {
        const raw = Buffer.concat(chunks).toString('utf8').trim();
        resolve(raw ? JSON.parse(raw) : {});
      } catch (e) {
        reject(new Error('Invalid JSON body'));
      }
    });
    req.on('error', reject);
  });
}

function registerProxyToken(url, headers = {}, mimeType = 'video/mp4') {
  if (proxyTokens.size > 600) {
    const cutoff = proxyTokens.size - 450;
    let i = 0;
    for (const k of proxyTokens.keys()) {
      proxyTokens.delete(k);
      if (++i >= cutoff) break;
    }
  }
  const token = crypto.createHash('sha1').update(`${url}|${mimeType}`).digest('hex').slice(0, 20);
  proxyTokens.set(token, { url, headers, mimeType, createdAt: Date.now() });
  return `/api/stream?token=${token}`;
}

function getCacheStats() {
  const now = Date.now();
  let streamBytes = 0;
  for (const [k, v] of streamMetaCache.entries()) {
    if (v.expiresAt <= now) {
      streamMetaCache.delete(k);
    } else {
      streamBytes += v.bytes;
    }
  }
  let mediaBytes = 0;
  for (const [k, v] of diskCacheIndex.entries()) {
    if (!fs.existsSync(v.file)) {
      diskCacheIndex.delete(k);
    } else {
      mediaBytes += v.bytes;
    }
  }
  return {
    ok: true,
    totalBytes: streamBytes + mediaBytes,
    proxyTokens: proxyTokens.size,
    streamEntries: streamMetaCache.size,
    streamMemEntries: streamMetaCache.size,
    streamBytes,
    streamTtlMin: cacheConfig.streamTtlMin,
    mediaEntries: diskCacheIndex.size,
    mediaBytes,
    mediaLimitMb: cacheConfig.mediaLimitMb,
    httpBytes: 0,
    httpLimitMb: cacheConfig.httpLimitMb,
    thumbCount: 0,
    thumbBytes: 0
  };
}

async function clearCacheScope(scope = 'all') {
  if (scope === 'streams' || scope === 'all') {
    streamMetaCache.clear();
    proxyTokens.clear();
  }
  if (scope === 'media' || scope === 'all') {
    for (const entry of diskCacheIndex.values()) {
      await fsp.unlink(entry.file).catch(() => {});
    }
    diskCacheIndex.clear();
  }
  return getCacheStats();
}

async function enforceDiskLimit() {
  const limitBytes = Math.max(16, cacheConfig.mediaLimitMb) * 1024 * 1024;
  let total = 0;
  for (const v of diskCacheIndex.values()) total += v.bytes;
  if (total <= limitBytes) return;
  const sorted = [...diskCacheIndex.entries()].sort((a, b) => a[1].lastAccess - b[1].lastAccess);
  for (const [k, v] of sorted) {
    if (total <= limitBytes * 0.85) break;
    await fsp.unlink(v.file).catch(() => {});
    diskCacheIndex.delete(k);
    total -= v.bytes;
  }
}

async function fetchJsonTimeout(url, timeoutMs = 12000) {
  const ctrl = new AbortController();
  const tid = setTimeout(() => ctrl.abort(), timeoutMs);
  try {
    const res = await fetch(url, {
      signal: ctrl.signal,
      headers: {
        'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36'
      }
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return await res.json();
  } finally {
    clearTimeout(tid);
  }
}

function formatPayloadFromNormalized(norm) {
  const qualities = [];
  const formats = [];
  const audioTracks = [];
  let primaryMediaUrl = null;
  let primaryAudioUrl = null;
  let primaryIsHls = false;

  for (let i = 0; i < norm.qualities.length; i++) {
    const q = norm.qualities[i];
    const isHls = q.type === 'hls';
    const vMime = isHls ? 'application/vnd.apple.mpegurl' : (q.ext === 'webm' ? 'video/webm' : 'video/mp4');
    const proxyUrl = registerProxyToken(q.url, q.headers || {}, vMime);
    const audioProxy = q.audioUrl ? registerProxyToken(q.audioUrl, q.headers || {}, q.audioMime || 'audio/mp4') : null;

    if (i === (norm.defaultQualityIndex || 0) || !primaryMediaUrl) {
      primaryMediaUrl = proxyUrl;
      primaryAudioUrl = audioProxy;
      primaryIsHls = isHls;
    }
    qualities.push({
      id: q.id,
      label: q.label,
      height: q.height || 0,
      type: q.type,
      ext: q.ext || 'mp4',
      proxyUrl,
      ...(audioProxy ? { audioProxyUrl: audioProxy } : {}),
      hasAudio: Boolean(q.hasAudio)
    });
    formats.push({
      id: q.id,
      label: q.label,
      height: q.height || 0,
      ext: q.ext || 'mp4',
      isHls,
      streamUrl: proxyUrl,
      ...(audioProxy ? { audioUrl: audioProxy } : {})
    });
  }

  let bestAudioUrl = null;
  let bestAudioExt = null;
  for (const a of norm.audioTracks || []) {
    const aMime = a.ext === 'webm' || a.ext === 'opus' ? 'audio/webm' : 'audio/mp4';
    const aProxy = registerProxyToken(a.url, a.headers || {}, aMime);
    if (!bestAudioUrl) {
      bestAudioUrl = aProxy;
      bestAudioExt = a.ext || 'm4a';
    }
    audioTracks.push({
      id: a.id,
      label: a.label,
      ext: a.ext || 'm4a',
      bitrateKbps: a.bitrateKbps || 128,
      codec: a.codec || '',
      trackName: a.trackName || '',
      locale: a.locale || '',
      proxyUrl: aProxy
    });
  }

  const audioOnlySource = !primaryMediaUrl && Boolean(bestAudioUrl);
  if (!primaryMediaUrl) primaryMediaUrl = bestAudioUrl;
  if (!primaryMediaUrl) throw new Error('No playable stream URL found.');

  let subtitleUrl = null;
  if (norm.subtitle?.url) {
    subtitleUrl = registerProxyToken(norm.subtitle.url, {}, norm.subtitle.ext === 'vtt' ? 'text/vtt; charset=utf-8' : 'text/plain; charset=utf-8');
  }

  return {
    ok: true,
    title: norm.title || 'Stream Video',
    uploader: norm.uploader || '',
    duration: norm.duration || 0,
    durationSec: norm.duration || 0,
    thumbnail: norm.thumbnail || '',
    ...(norm.thumbnail ? { thumb: norm.thumbnail } : {}),
    extractor: norm.extractor || 'WebResolver',
    mediaUrl: primaryMediaUrl,
    ...(primaryAudioUrl ? { audioUrl: primaryAudioUrl } : {}),
    ...(bestAudioUrl ? { bestAudioUrl, bestAudioExt: bestAudioExt || 'm4a' } : {}),
    audioOnlySource,
    isLive: Boolean(norm.isLive),
    isHls: primaryIsHls,
    formats,
    qualities,
    audioTracks,
    defaultQualityIndex: norm.defaultQualityIndex || 0,
    ...(subtitleUrl ? { subtitleUrl, subtitleLang: norm.subtitle?.lang || 'Subtitles' } : {})
  };
}

async function resolveWithYtDlp(targetUrl, clientMode = 'auto') {
  if (!YTDLP_BIN) throw new Error('yt-dlp binary not installed');
  const args = [
    '--dump-single-json',
    '--no-playlist',
    '--no-warnings',
    '--skip-download'
  ];
  if (clientMode === 'android' || clientMode === 'tv') {
    args.push('--extractor-args', `youtube:player_client=${clientMode}`);
  }
  args.push(targetUrl);

  const info = await new Promise((resolve, reject) => {
    const child = spawn(YTDLP_BIN, args, { stdio: ['ignore', 'pipe', 'pipe'] });
    let stdout = '';
    let stderr = '';
    const timer = setTimeout(() => {
      child.kill('SIGKILL');
      reject(new Error('yt-dlp timed out'));
    }, 28000);
    child.stdout.on('data', (d) => { stdout += d.toString(); });
    child.stderr.on('data', (d) => { stderr += d.toString(); });
    child.on('error', (e) => { clearTimeout(timer); reject(e); });
    child.on('close', (code) => {
      clearTimeout(timer);
      if (code !== 0 || !stdout.trim()) {
        reject(new Error(stderr.trim() || `yt-dlp exited with code ${code}`));
        return;
      }
      try {
        resolve(JSON.parse(stdout));
      } catch (e) {
        reject(new Error('Invalid yt-dlp JSON output'));
      }
    });
  });

  const targetObj = Array.isArray(info.entries) && info.entries.length ? info.entries[0] : info;
  const fmts = Array.isArray(targetObj.formats) ? targetObj.formats : [];
  const isLive = Boolean(targetObj.is_live || targetObj.live_status === 'is_live');
  const audioFormats = fmts
    .filter((f) => f.url && f.vcodec === 'none' && f.acodec && f.acodec !== 'none')
    .sort((a, b) => (b.abr || b.tbr || 0) - (a.abr || a.tbr || 0));

  const bestAudio = audioFormats[0] || null;
  const progressive = fmts
    .filter((f) => f.url && f.vcodec && f.vcodec !== 'none' && f.acodec && f.acodec !== 'none')
    .sort((a, b) => (b.height || 0) - (a.height || 0));

  const videoOnly = fmts
    .filter((f) => f.url && f.vcodec && f.vcodec !== 'none' && (!f.acodec || f.acodec === 'none'))
    .sort((a, b) => (b.height || 0) - (a.height || 0));

  const hlsFormats = fmts
    .filter((f) => f.url && (String(f.protocol || '').includes('m3u8') || /\.m3u8/i.test(f.url)))
    .sort((a, b) => (b.height || 0) - (a.height || 0));

  const qualities = [];
  const seenHeights = new Set();

  if (targetObj.manifest_url && /\.m3u8/i.test(targetObj.manifest_url)) {
    qualities.push({
      id: 'hls-auto',
      label: isLive ? 'LIVE HLS Auto' : 'Auto HLS',
      height: 0,
      type: 'hls',
      ext: 'm3u8',
      url: targetObj.manifest_url,
      headers: targetObj.http_headers || {},
      hasAudio: true
    });
  }

  for (const f of progressive) {
    const h = Number(f.height || 0);
    if (seenHeights.has(`p_${h}`)) continue;
    seenHeights.add(`p_${h}`);
    qualities.push({
      id: f.format_id || `p_${h}`,
      label: `${h ? h + 'p ' : ''}${(f.ext || 'mp4').toUpperCase()}`,
      height: h,
      type: String(f.protocol || '').includes('m3u8') ? 'hls' : 'progressive',
      ext: f.ext || 'mp4',
      url: f.url,
      headers: f.http_headers || targetObj.http_headers || {},
      hasAudio: true
    });
  }

  for (const f of videoOnly) {
    const h = Number(f.height || 0);
    if (!h || h < 360 || seenHeights.has(`d_${h}`) || seenHeights.has(`p_${h}`)) continue;
    if (!bestAudio) continue;
    seenHeights.add(`d_${h}`);
    qualities.push({
      id: f.format_id || `d_${h}`,
      label: `${h}p ${(f.ext || 'mp4').toUpperCase()} (HD)`,
      height: h,
      type: 'dash_pair',
      ext: f.ext || 'mp4',
      url: f.url,
      audioUrl: bestAudio.url,
      audioMime: (bestAudio.ext === 'webm' || bestAudio.ext === 'opus') ? 'audio/webm' : 'audio/mp4',
      headers: f.http_headers || targetObj.http_headers || {},
      hasAudio: true
    });
  }

  if (!qualities.length && hlsFormats.length) {
    const h = hlsFormats[0];
    qualities.push({
      id: h.format_id || 'hls',
      label: isLive ? 'LIVE HLS' : `${h.height ? h.height + 'p ' : ''}HLS`,
      height: h.height || 0,
      type: 'hls',
      ext: 'm3u8',
      url: h.url,
      headers: h.http_headers || targetObj.http_headers || {},
      hasAudio: true
    });
  }

  if (!qualities.length && targetObj.url) {
    qualities.push({
      id: targetObj.format_id || 'direct',
      label: 'Best Available',
      height: Number(targetObj.height || 0),
      type: /\.m3u8/i.test(targetObj.url) ? 'hls' : 'progressive',
      ext: targetObj.ext || 'mp4',
      url: targetObj.url,
      headers: targetObj.http_headers || {},
      hasAudio: true
    });
  }

  qualities.sort((a, b) => {
    const aScore = a.type === 'hls' && isLive ? 10000 : (a.height || 0);
    const bScore = b.type === 'hls' && isLive ? 10000 : (b.height || 0);
    return bScore - aScore;
  });

  const audioTracks = audioFormats.slice(0, 6).map((a, idx) => ({
    id: a.format_id || `aud_${idx}`,
    label: `${Math.round(a.abr || a.tbr || 128)} kbps ${(a.ext || 'm4a').toUpperCase()}`,
    ext: a.ext === 'webm' ? 'opus' : (a.ext || 'm4a'),
    bitrateKbps: Math.round(a.abr || a.tbr || 128),
    codec: a.acodec || '',
    trackName: a.format_note || '',
    locale: a.language || '',
    url: a.url,
    headers: a.http_headers || targetObj.http_headers || {}
  }));

  let subtitle = null;
  const subs = targetObj.subtitles || {};
  for (const lang of Object.keys(subs)) {
    const entry = Array.isArray(subs[lang]) && subs[lang].find((s) => s.ext === 'vtt' || s.ext === 'srt');
    if (entry?.url) {
      subtitle = { url: entry.url, ext: entry.ext, lang };
      break;
    }
  }

  return formatPayloadFromNormalized({
    title: targetObj.title,
    uploader: targetObj.uploader || targetObj.channel,
    duration: Number(targetObj.duration || 0),
    thumbnail: targetObj.thumbnail || '',
    extractor: `yt-dlp:${targetObj.extractor_key || targetObj.extractor || 'Video'}`,
    isLive,
    qualities,
    audioTracks,
    subtitle,
    defaultQualityIndex: 0
  });
}

async function resolveViaPiped(targetUrl, customServerUrl = '') {
  const videoId = extractYouTubeId(targetUrl);
  if (!videoId) throw new Error('Piped mode supports YouTube video URLs');
  const candidates = getConfiguredServers('piped', customServerUrl);
  if (!candidates.length) {
    throw new Error('No Piped server configured. Enter your server URL in Settings or configure web/servers.local.json.');
  }

  let lastErr = null;
  for (const base of candidates) {
    try {
      const data = await fetchJsonTimeout(`${base}/streams/${encodeURIComponent(videoId)}`, 10000);
      const isLive = Boolean(data.livestream);
      const qualities = [];
      if (data.hls) {
        qualities.push({
          id: 'piped-hls',
          label: isLive ? 'LIVE HLS' : 'Auto HLS',
          height: 0,
          type: 'hls',
          ext: 'm3u8',
          url: data.hls,
          hasAudio: true
        });
      }
      const audioStreams = (Array.isArray(data.audioStreams) ? data.audioStreams : [])
        .filter((s) => s.url)
        .sort((a, b) => (b.bitrate || 0) - (a.bitrate || 0));
      const bestAudio = audioStreams[0] || null;
      const vidStreams = (Array.isArray(data.videoStreams) ? data.videoStreams : [])
        .filter((s) => s.url)
        .sort((a, b) => (b.height || 0) - (a.height || 0));

      const seen = new Set();
      for (const v of vidStreams) {
        const h = Number(v.height || 0);
        if (!v.videoOnly && !seen.has(`p_${h}`)) {
          seen.add(`p_${h}`);
          qualities.push({
            id: `piped_p_${h}`,
            label: `${h}p ${String(v.format || 'MP4').toUpperCase()}`,
            height: h,
            type: 'progressive',
            ext: String(v.format || '').toLowerCase().includes('webm') ? 'webm' : 'mp4',
            url: v.url,
            hasAudio: true
          });
        } else if (v.videoOnly && bestAudio && !seen.has(`d_${h}`) && !seen.has(`p_${h}`)) {
          seen.add(`d_${h}`);
          qualities.push({
            id: `piped_d_${h}`,
            label: `${h}p ${String(v.format || 'MP4').toUpperCase()} (HD)`,
            height: h,
            type: 'dash_pair',
            ext: String(v.format || '').toLowerCase().includes('webm') ? 'webm' : 'mp4',
            url: v.url,
            audioUrl: bestAudio.url,
            audioMime: bestAudio.mimeType || 'audio/mp4',
            hasAudio: true
          });
        }
      }

      const audioTracks = audioStreams.slice(0, 6).map((a, i) => ({
        id: `piped_aud_${i}`,
        label: `${Math.round((a.bitrate || 128000) / 1000)} kbps ${String(a.format || 'M4A').toUpperCase()}`,
        ext: String(a.mimeType || '').includes('webm') ? 'opus' : 'm4a',
        bitrateKbps: Math.round((a.bitrate || 128000) / 1000),
        codec: a.codec || '',
        url: a.url
      }));

      return formatPayloadFromNormalized({
        title: data.title,
        uploader: data.uploader,
        duration: Number(data.duration || 0),
        thumbnail: data.thumbnailUrl || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
        extractor: `Piped:${new URL(base).hostname}`,
        isLive,
        qualities,
        audioTracks,
        defaultQualityIndex: 0
      });
    } catch (e) {
      lastErr = e;
    }
  }
  throw lastErr || new Error('All Piped servers unavailable');
}

async function resolveViaInvidious(targetUrl, customServerUrl = '') {
  const videoId = extractYouTubeId(targetUrl);
  if (!videoId) throw new Error('Invidious mode supports YouTube video URLs');
  const candidates = getConfiguredServers('invidious', customServerUrl);
  if (!candidates.length) {
    throw new Error('No Invidious server configured. Enter your server URL in Settings or configure web/servers.local.json.');
  }

  let lastErr = null;
  for (const base of candidates) {
    try {
      const data = await fetchJsonTimeout(`${base}/api/v1/videos/${encodeURIComponent(videoId)}`, 10000);
      const isLive = Boolean(data.liveNow);
      const qualities = [];
      if (data.hlsUrl) {
        qualities.push({
          id: 'inv-hls',
          label: isLive ? 'LIVE HLS' : 'Auto HLS',
          height: 0,
          type: 'hls',
          ext: 'm3u8',
          url: data.hlsUrl,
          hasAudio: true
        });
      }
      const prog = Array.isArray(data.formatStreams) ? data.formatStreams : [];
      for (const f of prog) {
        if (!f.url) continue;
        const h = parseInt(String(f.resolution || '').replace(/\D+/g, ''), 10) || 0;
        qualities.push({
          id: `inv_${f.itag || h}`,
          label: f.resolution || 'MP4',
          height: h,
          type: 'progressive',
          ext: 'mp4',
          url: f.url,
          hasAudio: true
        });
      }
      const thumbs = Array.isArray(data.videoThumbnails) ? data.videoThumbnails : [];
      const bestThumb = (thumbs.find((t) => t.quality === 'high') || thumbs[0] || {}).url || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`;
      return formatPayloadFromNormalized({
        title: data.title,
        uploader: data.author,
        duration: Number(data.lengthSeconds || 0),
        thumbnail: bestThumb,
        extractor: `Invidious:${new URL(base).hostname}`,
        isLive,
        qualities,
        audioTracks: [],
        defaultQualityIndex: 0
      });
    } catch (e) {
      lastErr = e;
    }
  }
  throw lastErr || new Error('All Invidious servers unavailable');
}

async function resolveDirectMediaUrl(targetUrl) {
  if (/\.(mp4|webm|mkv|mov|m4v|mp3|m4a|opus|ogg|aac|m3u8)(\?|$)/i.test(targetUrl)) {
    const isHls = /\.m3u8(\?|$)/i.test(targetUrl);
    return formatPayloadFromNormalized({
      title: decodeURIComponent(new URL(targetUrl).pathname.split('/').pop() || 'Direct Video'),
      uploader: new URL(targetUrl).hostname,
      duration: 0,
      thumbnail: '',
      extractor: isHls ? 'HLS Direct' : 'Direct Media',
      isLive: isHls,
      qualities: [{
        id: 'direct',
        label: isHls ? 'HLS Stream' : 'Direct Stream',
        height: 0,
        type: isHls ? 'hls' : 'progressive',
        ext: isHls ? 'm3u8' : 'mp4',
        url: targetUrl,
        hasAudio: true
      }],
      audioTracks: [],
      defaultQualityIndex: 0
    });
  }
  throw new Error('URL does not point to a direct playable video stream.');
}

async function resolveStream(reqJson) {
  const rawUrl = String(reqJson.url || '').trim();
  if (!isHttpUrl(rawUrl)) throw new Error('Valid http(s) stream URL is required.');

  const refresh = Boolean(reqJson.refresh);
  const client = String(reqJson.client || 'auto');
  const serverMode = String(reqJson.serverMode || 'native').toLowerCase();
  const serverUrl = String(reqJson.serverUrl || '').trim();
  const cacheKey = `${serverMode}|${serverUrl}|${client}|${rawUrl}`;

  if (!refresh && streamMetaCache.has(cacheKey)) {
    const hit = streamMetaCache.get(cacheKey);
    if (hit.expiresAt > Date.now()) return hit.payload;
    streamMetaCache.delete(cacheKey);
  }

  if (activeResolves >= MAX_CONCURRENT_RESOLVES) {
    throw new Error('Server busy extracting streams; retry in a moment.');
  }
  activeResolves++;
  try {
    let payload = null;
    const isDirect = /\.(mp4|webm|mkv|mov|m4v|mp3|m4a|opus|ogg|aac|m3u8)(\?|$)/i.test(rawUrl);

    if (isDirect) {
      payload = await resolveDirectMediaUrl(rawUrl);
    } else if (serverMode === 'piped') {
      payload = await resolveViaPiped(rawUrl, serverUrl);
    } else if (serverMode === 'invidious') {
      payload = await resolveViaInvidious(rawUrl, serverUrl);
    } else {
      const errs = [];
      if (YTDLP_BIN) {
        try {
          payload = await resolveWithYtDlp(rawUrl, client);
        } catch (e) {
          errs.push(e.message);
        }
      }
      if (!payload && extractYouTubeId(rawUrl)) {
        try {
          payload = await resolveViaPiped(rawUrl, serverUrl);
        } catch (e) {
          errs.push(e.message);
        }
      }
      if (!payload && extractYouTubeId(rawUrl)) {
        try {
          payload = await resolveViaInvidious(rawUrl, serverUrl);
        } catch (e) {
          errs.push(e.message);
        }
      }
      if (!payload) {
        throw new Error(errs.filter(Boolean).join(' • ') || 'Unable to extract video/audio stream from this URL.');
      }
    }

    const ttlMs = Math.max(1, cacheConfig.streamTtlMin) * 60 * 1000;
    const jsonBytes = Buffer.byteLength(JSON.stringify(payload), 'utf8');
    streamMetaCache.set(cacheKey, {
      expiresAt: Date.now() + ttlMs,
      payload,
      bytes: jsonBytes
    });
    return payload;
  } finally {
    activeResolves--;
  }
}

function rewriteM3u8Manifest(manifestText, baseUrl, entryHeaders) {
  return manifestText
    .split(/\r?\n/)
    .map((line) => {
      const trimmed = line.trim();
      if (!trimmed) return line;
      if (trimmed.startsWith('#')) {
        return line.replace(/URI="([^"]+)"/g, (_, rawUri) => {
          try {
            const abs = new URL(rawUri, baseUrl).toString();
            const prox = registerProxyToken(abs, entryHeaders, /\.m3u8/i.test(abs) ? 'application/vnd.apple.mpegurl' : 'application/octet-stream');
            return `URI="${prox}"`;
          } catch {
            return `URI="${rawUri}"`;
          }
        });
      }
      try {
        const abs = new URL(trimmed, baseUrl).toString();
        const isChildM3u8 = /\.m3u8(\?|$)/i.test(abs);
        return registerProxyToken(abs, entryHeaders, isChildM3u8 ? 'application/vnd.apple.mpegurl' : 'video/mp2t');
      } catch {
        return line;
      }
    })
    .join('\n');
}

async function handleStreamProxy(req, res, token) {
  const entry = proxyTokens.get(token);
  if (!entry || !isHttpUrl(entry.url)) {
    sendError(res, 404, 'Stream proxy token expired or invalid.');
    return;
  }
  if (activeProxies >= MAX_CONCURRENT_PROXIES) {
    sendError(res, 503, 'Too many concurrent streams.');
    return;
  }
  activeProxies++;
  try {
    const isHlsPlaylist = entry.mimeType.includes('mpegurl') || /\.m3u8(\?|$)/i.test(entry.url);
    const reqHeaders = {
      'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36',
      ...(entry.headers || {})
    };
    if (req.headers.range && !isHlsPlaylist) {
      reqHeaders.Range = req.headers.range;
    }

    const upstream = await fetch(entry.url, {
      method: req.method === 'HEAD' ? 'HEAD' : 'GET',
      headers: reqHeaders
    });

    if (!upstream.ok && upstream.status !== 206) {
      res.writeHead(upstream.status, { 'Access-Control-Allow-Origin': '*' });
      res.end();
      return;
    }

    const cType = upstream.headers.get('content-type') || entry.mimeType;
    if (isHlsPlaylist || /mpegurl/i.test(cType)) {
      const text = await upstream.text();
      const rewritten = rewriteM3u8Manifest(text, upstream.url || entry.url, entry.headers || {});
      res.writeHead(200, {
        'Content-Type': 'application/vnd.apple.mpegurl; charset=utf-8',
        'Access-Control-Allow-Origin': '*',
        'Cache-Control': 'no-store'
      });
      res.end(rewritten);
      return;
    }

    const outHeaders = {
      'Content-Type': cType,
      'Access-Control-Allow-Origin': '*',
      'Accept-Ranges': upstream.headers.get('accept-ranges') || 'bytes'
    };
    const cl = upstream.headers.get('content-length');
    const cr = upstream.headers.get('content-range');
    if (cl) outHeaders['Content-Length'] = cl;
    if (cr) outHeaders['Content-Range'] = cr;

    res.writeHead(upstream.status, outHeaders);
    if (req.method === 'HEAD' || !upstream.body) {
      res.end();
      return;
    }

    const nodeStream = Readable.fromWeb(upstream.body);
    nodeStream.on('error', () => { try { res.destroy(); } catch {} });
    res.on('close', () => { try { nodeStream.destroy(); } catch {} });
    nodeStream.pipe(res);
  } catch (e) {
    if (!res.headersSent) sendError(res, 502, e.message || 'Upstream stream proxy failed.');
  } finally {
    activeProxies--;
  }
}

async function handleDownload(req, res, urlObj) {
  const sp = urlObj.searchParams;
  const mode = sp.get('mode') === 'audio' ? 'audio' : 'video';
  const format = (sp.get('format') || (mode === 'audio' ? 'm4a' : 'mp4')).toLowerCase().replace(/[^a-z0-9]/g, '') || 'mp4';
  const bitrateKbps = Math.max(64, Math.min(320, Number(sp.get('bitrateKbps') || 192)));
  const baseName = sanitizeFileBase(sp.get('fileName') || sp.get('title') || 'YPlay_Media');
  const fileName = `${baseName}.${format}`;

  const resolveProxyTarget = (val) => {
    if (!val) return null;
    if (val.startsWith('/api/stream?token=')) {
      const tok = new URL('http://local' + val).searchParams.get('token');
      return proxyTokens.get(tok)?.url || null;
    }
    return isHttpUrl(val) ? val : null;
  };

  const sourceUrl = sp.get('sourceUrl') || '';
  const directTarget = resolveProxyTarget(mode === 'audio' ? (sp.get('audioUrl') || sp.get('videoUrl')) : (sp.get('videoUrl') || sp.get('audioUrl')));

  // When both ffmpeg and yt-dlp or direct URLs exist, prefer ffmpeg audio/mux output into a clean attachment temp file
  if (FFMPEG_BIN && directTarget) {
    const tmpOut = path.join(CACHE_DIR, `dl_${Date.now()}_${Math.random().toString(36).slice(2)}.${format}`);
    const vSrc = resolveProxyTarget(sp.get('videoUrl'));
    const aSrc = resolveProxyTarget(sp.get('audioUrl'));
    const ffArgs = ['-y'];
    if (mode === 'video' && vSrc && aSrc && vSrc !== aSrc) {
      ffArgs.push('-i', vSrc, '-i', aSrc, '-c:v', 'copy', '-c:a', 'aac', '-shortest', tmpOut);
    } else {
      ffArgs.push('-i', directTarget);
      if (mode === 'audio') {
        ffArgs.push('-vn');
        if (format === 'mp3') ffArgs.push('-c:a', 'libmp3lame', '-b:a', `${bitrateKbps}k`);
        else if (format === 'opus') ffArgs.push('-c:a', 'libopus', '-b:a', `${bitrateKbps}k`);
        else ffArgs.push('-c:a', 'aac', '-b:a', `${bitrateKbps}k`);
      } else {
        ffArgs.push('-c', 'copy');
      }
      ffArgs.push(tmpOut);
    }
    try {
      await new Promise((resolve, reject) => {
        const proc = spawn(FFMPEG_BIN, ffArgs, { stdio: ['ignore', 'ignore', 'pipe'] });
        proc.on('close', (c) => (c === 0 && fs.existsSync(tmpOut) ? resolve() : reject(new Error(`ffmpeg exited ${c}`))));
        proc.on('error', reject);
      });
      const stat = fs.statSync(tmpOut);
      res.writeHead(200, {
        'Content-Type': 'application/octet-stream',
        'Content-Length': stat.size,
        'Content-Disposition': `attachment; filename="${fileName.replace(/"/g, '')}"`,
        'Access-Control-Allow-Origin': '*'
      });
      const stream = fs.createReadStream(tmpOut);
      stream.on('close', () => { fsp.unlink(tmpOut).catch(() => {}); });
      stream.pipe(res);
      return;
    } catch {
      fsp.unlink(tmpOut).catch(() => {});
    }
  }

  // Fallback: direct streamed HTTP download or yt-dlp direct pipe
  const streamTarget = directTarget || (isHttpUrl(sourceUrl) ? sourceUrl : null);
  if (!streamTarget) {
    sendError(res, 400, 'No downloadable source URL available.');
    return;
  }

  try {
    const upstream = await fetch(streamTarget, {
      headers: { 'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36' }
    });
    if (!upstream.ok || !upstream.body) throw new Error(`HTTP ${upstream.status}`);
    res.writeHead(200, {
      'Content-Type': upstream.headers.get('content-type') || 'application/octet-stream',
      ...(upstream.headers.get('content-length') ? { 'Content-Length': upstream.headers.get('content-length') } : {}),
      'Content-Disposition': `attachment; filename="${fileName.replace(/"/g, '')}"`,
      'Access-Control-Allow-Origin': '*'
    });
    const rs = Readable.fromWeb(upstream.body);
    rs.on('error', () => { try { res.destroy(); } catch {} });
    rs.pipe(res);
  } catch (e) {
    sendError(res, 502, e.message || 'Download stream failed.');
  }
}

async function handleStatic(req, res, pathname) {
  let cleanPath = pathname === '/' ? '/index.html' : pathname;
  cleanPath = decodeURIComponent(cleanPath);
  const absPath = path.resolve(__dirname, '.' + cleanPath);
  if (!absPath.startsWith(__dirname) || !fs.existsSync(absPath) || fs.statSync(absPath).isDirectory()) {
    res.writeHead(404);
    res.end('Not Found');
    return;
  }
  const ext = path.extname(absPath).toLowerCase();
  const mime = ext === '.svg' ? 'image/svg+xml' : (MIME_MAP[ext] || 'application/octet-stream');
  res.writeHead(200, {
    'Content-Type': mime,
    'Cache-Control': ext === '.html' ? 'no-cache' : 'public, max-age=3600'
  });
  fs.createReadStream(absPath).pipe(res);
}

const server = http.createServer(async (req, res) => {
  if (req.method === 'OPTIONS') {
    res.writeHead(204, {
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, POST, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type, Range'
    });
    res.end();
    return;
  }

  const u = new URL(req.url, `http://${HOST}:${DEFAULT_PORT}`);
  const p = u.pathname;

  try {
    if (p === '/api/health') {
      sendJson(res, 200, {
        ok: true,
        app: 'yplay-web',
        version: '1.2.0',
        versionCode: 3,
        ytdlp: Boolean(YTDLP_BIN),
        ytdlpReady: Boolean(YTDLP_BIN),
        ytdlpVersion: ytdlpVersion || '',
        ffmpegReady: Boolean(FFMPEG_BIN),
        newpipeReady: false,
        pipedReady: true
      });
      return;
    }
    if (p === '/api/warmup' && req.method === 'POST') {
      sendJson(res, 200, { ok: true, ytdlpReady: Boolean(YTDLP_BIN), ffmpegReady: Boolean(FFMPEG_BIN), pipedReady: true });
      return;
    }
    if (p === '/api/cache' && req.method === 'GET') {
      sendJson(res, 200, getCacheStats());
      return;
    }
    if (p === '/api/cache/clear' && req.method === 'POST') {
      const body = await readJsonBody(req);
      sendJson(res, 200, await clearCacheScope(String(body.scope || 'all')));
      return;
    }
    if (p === '/api/cache/config' && req.method === 'POST') {
      const body = await readJsonBody(req);
      cacheConfig.mediaLimitMb = Math.max(32, Math.min(2048, Number(body.mediaLimitMb || cacheConfig.mediaLimitMb)));
      cacheConfig.streamTtlMin = Math.max(1, Math.min(240, Number(body.streamTtlMin || cacheConfig.streamTtlMin)));
      await enforceDiskLimit();
      sendJson(res, 200, getCacheStats());
      return;
    }
    if (p === '/api/repo/fetch' && req.method === 'POST') {
      const body = await readJsonBody(req);
      const targetUrl = String(body.url || '').trim();
      if (!isHttpUrl(targetUrl)) {
        sendError(res, 400, 'Valid http(s) repo URL is required.');
        return;
      }
      const ctrl = new AbortController();
      const tid = setTimeout(() => ctrl.abort(), 15000);
      try {
        const up = await fetch(targetUrl, {
          signal: ctrl.signal,
          headers: { 'User-Agent': 'YPlay-Web/1.2.0' }
        });
        if (!up.ok) {
          sendError(res, 502, `Repo fetch returned HTTP ${up.status}`);
          return;
        }
        const text = await up.text();
        if (Buffer.byteLength(text, 'utf8') > MAX_REPO_BYTES) {
          sendError(res, 413, 'Repo manifest exceeds 4 MB cap.');
          return;
        }
        sendJson(res, 200, { ok: true, finalUrl: up.url || targetUrl, body: text });
      } finally {
        clearTimeout(tid);
      }
      return;
    }
    if (p === '/api/resolve' && req.method === 'POST') {
      const body = await readJsonBody(req);
      const payload = await resolveStream(body);
      sendJson(res, 200, payload);
      return;
    }
    if (p === '/api/stream' && (req.method === 'GET' || req.method === 'HEAD')) {
      await handleStreamProxy(req, res, u.searchParams.get('token') || '');
      return;
    }
    if (p === '/api/download' && req.method === 'GET') {
      await handleDownload(req, res, u);
      return;
    }
    if (req.method === 'GET' || req.method === 'HEAD') {
      await handleStatic(req, res, p);
      return;
    }
    sendError(res, 404, 'Endpoint not found.');
  } catch (e) {
    if (!res.headersSent) sendError(res, 502, e.message || 'Server error.');
  }
});

server.listen(DEFAULT_PORT, HOST, () => {
  console.log(`Y Play Web v1.2.0 listening at http://${HOST}:${DEFAULT_PORT}`);
  console.log(`Engines: yt-dlp=${YTDLP_BIN || 'none'} (${ytdlpVersion || 'n/a'}), ffmpeg=${FFMPEG_BIN || 'none'}, Piped/Invidious=ready`);
});
