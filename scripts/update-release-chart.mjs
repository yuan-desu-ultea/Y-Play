#!/usr/bin/env node
/**
 * Automatically fetches Y Play GitHub Releases, computes per-release & cumulative
 * download counts, and regenerates the dark-mode thin-pillar SVG chart plus the
 * GitHub README download breakdown section.
 *
 * Uses zero third-party packages (Node 22+ built-in fetch).
 */

import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const ROOT = path.resolve(__dirname, '..');

const REPO = process.env.GITHUB_REPOSITORY || 'yuan-desu-ultea/Y-Play';
const SVG_PATH = path.join(ROOT, 'docs', 'release-evolution-dark.svg');
const README_PATH = path.join(ROOT, 'README.md');
const FORCE = process.argv.includes('--force');

/**
 * Curated chronological Peak Feature metadata (strictly 1 peak feature per version).
 * Any future release not listed here falls back cleanly to its GitHub release name/tag.
 */
const PEAK_META = {
  'v1.2.0': {
    build: 3,
    shortDate: 'Dec 8',
    svgLines: ['Android 10+ &', 'Web Companion'],
    tablePeak: 'Android 10+ foundation & standalone Web Companion',
  },
  'v1.2.11-beta': {
    build: 4,
    shortDate: 'Dec 9',
    svgLines: ['Native Media3', '<200ms Engine'],
    tablePeak: 'Native Media3 `<200ms` cache playback & Social Sniffer',
  },
  'v1.2.12-beta': {
    build: 6,
    shortDate: 'Dec 10',
    svgLines: ['Compose Remake', '+ Self-Updater'],
    tablePeak: 'Pure Jetpack Compose remake & SHA-256 self-updater',
  },
  'v1.1.13-BETA': {
    build: 7,
    shortDate: 'Dec 11',
    svgLines: ['Zero-Pause Switch', '+ Downloader'],
    tablePeak: 'Zero-pause quality switching & offline MP3 / Opus / M4A / MP4 Downloader',
  },
  'v1.2.0-BETA': {
    build: 8,
    shortDate: 'Dec 12',
    svgLines: ['Hybrid Stage +', 'Holo Dev Card'],
    tablePeak: 'Hybrid `SurfaceView`/`TextureView` stage & hidden 3D Hologram `(i)` Dev Card',
  },
  'v1.3.0-BETA': {
    build: 9,
    shortDate: 'Dec 15',
    svgLines: ['XiTrue XT Card', '+ Live Audio FFT'],
    tablePeak: 'Offline XiTrue XT Cards (QR / `.html`) & Live Audio FFT Stage',
  },
  'v1.3.5-BETA': {
    build: 11,
    shortDate: 'Dec 16',
    svgLines: ['10-Band Float EQ', '+ Size & Small OTA'],
    tablePeak: '32-bit float 10-band EQ, Small/Universal OTA, Display Size presets & API 29–33 optimization',
  },
  'v1.4.0-BETA': {
    build: 12,
    shortDate: 'Dec 17',
    svgLines: ['Network DNS + 3D', 'Badges & Spring HUD'],
    tablePeak: 'Network Private DNS, 7-tier 3D Material Badges, un-mirrored Seeker spring HUD & orientation lock fixes',
  },
  'v1.5.0-Stable': {
    build: 13,
    shortDate: 'Dec 18',
    svgLines: ['8-Rank XiTrue +', 'DoH DNS & Muxed DL'],
    tablePeak: 'First Stable release: 8-rank XiTrue points/badges, 34x7 heatmap, Custom DoH + Ad/Popup blocker & Video->Audio->Mix downloads',
  },
  'v1.6.0-Stable': {
    build: 14,
    shortDate: 'Dec 19',
    svgLines: ['Minor Streaming', 'Bugs Fixed'],
    tablePeak: 'Minor streaming bugs fixed: proxy deadlock, sniffer probes, IG/social extraction, CandidateFallback & DNS/cookie hardening',
  },
  'v1.7.0-Stable': {
    build: 15,
    shortDate: 'Dec 22',
    svgLines: ['TWINS, For You', '& Mono B&W'],
    tablePeak: 'TWINS E2EE watch rooms, on-device For You YT feed, Mono B&W theme, HEVC 4K seek, BG video data saver, CC/LRC & Stream multi-delete',
  },
  'v1.7.1-Stable': {
    build: 16,
    shortDate: 'Dec 22',
    svgLines: ['TWINS Presence', '+ Friend Codes'],
    tablePeak: 'TWINS Online E2EE presence heartbeat, wrong-password detection, LAN roster-in-welcome & Add Friend by `YP-XXXX` code',
  },
  'v1.7.2-Stable': {
    build: 17,
    shortDate: 'Dec 23',
    svgLines: ['GPU Carousel +', 'Exact Back & UI'],
    tablePeak: 'GPU-only Home carousel, unified exact-location Back stack, decluttered Settings pills, Player HUD chat & PiP exit scale fix',
  },
  'v1.7.3-Stable': {
    build: 18,
    shortDate: 'Dec 24',
    svgLines: ['Monochrome Fix', '& Nav Spacing'],
    tablePeak: 'Monochrome visibility overhaul, keyboard-safe chat composer & profile PFP actions',
  },
  'v1.7.4-Stable': {
    build: 19,
    shortDate: 'Dec 26',
    svgLines: ['New Glass UI +', 'TWINS Sync Engine'],
    tablePeak: 'Host-authoritative TWINS sync engine, G2 continuous glass cards & motion overhaul',
  },
  'v1.7.5-Stable': {
    build: 20,
    shortDate: 'Dec 26',
    svgLines: ['Live TWINS Sync', '& UI Polish'],
    tablePeak: 'Activated live TWINS backend sync, top-bar refinements & YouTube search placement',
  },
  'v1.8.1-Stable': {
    build: 22,
    shortDate: 'Dec 29',
    svgLines: ['AUNIX Rebrand +', 'Auto Web Sync'],
    tablePeak: 'Full AUNIX rebrand, 5-page animated onboarding, radio-list Settings, iconized Player HUD, .zip backups & automated website release sync',
  },
};

function escapeXml(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function formatDateShort(iso) {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return 'Unknown';
  return d.toLocaleDateString('en-US', { month: 'short', day: 'numeric', timeZone: 'UTC' });
}

function formatDateFull(date = new Date()) {
  return date.toLocaleDateString('en-US', {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    timeZone: 'UTC',
  });
}

function formatIsoDay(date = new Date()) {
  return date.toISOString().slice(0, 10);
}

function extractBuild(release) {
  if (PEAK_META[release.tag_name]?.build) return PEAK_META[release.tag_name].build;
  const hay = `${release.name || ''}\n${release.body || ''}`;
  const m = hay.match(/\bbuild\s*(?:#|:|=)?\s*(\d+)\b/i) || hay.match(/versionCode\s*[:=]?\s*(\d+)/i);
  return m ? Number(m[1]) : null;
}

function splitTwoLines(text, maxChars = 17) {
  const clean = String(text || '')
    .replace(/`+/g, '')
    .replace(/\s+/g, ' ')
    .trim();
  if (!clean) return ['Latest Build', 'Release Update'];
  if (clean.length <= maxChars) return [clean, ''];
  const words = clean.split(' ');
  let line1 = '';
  let line2 = '';
  for (const w of words) {
    if ((line1 ? `${line1} ${w}` : w).length <= maxChars && !line2) {
      line1 = line1 ? `${line1} ${w}` : w;
    } else if ((line2 ? `${line2} ${w}` : w).length <= maxChars) {
      line2 = line2 ? `${line2} ${w}` : w;
    } else {
      if (!line2) line2 = `${w.slice(0, Math.max(3, maxChars - 1))}…`;
      else if (!line2.endsWith('…')) line2 = `${line2.slice(0, maxChars - 1)}…`;
      break;
    }
  }
  return [line1 || clean.slice(0, maxChars), line2];
}

function derivePeakInfo(release) {
  const tag = release.tag_name;
  if (PEAK_META[tag]) {
    return {
      build: PEAK_META[tag].build,
      shortDate: PEAK_META[tag].shortDate,
      svgLines: PEAK_META[tag].svgLines,
      tablePeak: PEAK_META[tag].tablePeak,
    };
  }
  const shortDate = formatDateShort(release.created_at || release.published_at);
  const build = extractBuild(release);
  let titlePeak = (release.name || tag)
    .replace(new RegExp(`^Y\\s*Play\\s*`, 'i'), '')
    .replace(new RegExp(tag.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'i'), '')
    .replace(/^[\s—–:\-()]+|[\s—–:\-()]+$/g, '')
    .replace(/\bbuild\s*\d+\b/gi, '')
    .replace(/^[\s—–:\-·•,]+|[\s—–:\-·•,]+$/g, '')
    .trim();
  if (!titlePeak) titlePeak = 'Release milestone update';
  return {
    build,
    shortDate,
    svgLines: splitTwoLines(titlePeak, 17),
    tablePeak: titlePeak,
  };
}

function computeNiceAxis(maxValue) {
  const target = Math.max(maxValue * 1.07, 10);
  const intervals = [
    5, 10, 15, 20, 25, 30, 40, 50, 75, 100, 125, 150, 200, 250, 300, 400, 500, 750, 1000,
    1500, 2000, 2500, 5000, 10000,
  ];
  let step = intervals[intervals.length - 1];
  for (const cand of intervals) {
    if (cand * 4 >= target) {
      step = cand;
      break;
    }
  }
  return { step, yMax: step * 4 };
}

async function fetchAllReleases() {
  const headers = {
    Accept: 'application/vnd.github+json',
    'User-Agent': 'Y-Play-Release-Chart-Bot',
  };
  if (process.env.GITHUB_TOKEN) {
    headers.Authorization = `Bearer ${process.env.GITHUB_TOKEN}`;
  }

  let url = `https://api.github.com/repos/${REPO}/releases?per_page=100`;
  const all = [];
  while (url) {
    const res = await fetch(url, { headers });
    if (!res.ok) {
      const text = await res.text();
      throw new Error(`GitHub API ${res.status} for ${url}: ${text.slice(0, 300)}`);
    }
    const page = await res.json();
    all.push(...page);
    const link = res.headers.get('link') || '';
    const nextMatch = link.match(/<([^>]+)>;\s*rel="next"/);
    url = nextMatch ? nextMatch[1] : null;
  }

  return all
    .filter((r) => !r.draft)
    .sort((a, b) => new Date(a.created_at).getTime() - new Date(b.created_at).getTime())
    .map((r) => {
      const downloads = (r.assets || []).reduce((acc, a) => acc + (Number(a.download_count) || 0), 0);
      const peakInfo = derivePeakInfo(r);
      return {
        tag: r.tag_name,
        htmlUrl: r.html_url,
        createdAt: r.created_at,
        downloads,
        ...peakInfo,
      };
    });
}

function selectChartColumns(releases) {
  // SVG cleanly fits up to 9 columns side by side; if more exist later, keep earliest + latest 8
  if (releases.length <= 9) return releases;
  return [releases[0], ...releases.slice(releases.length - 8)];
}

function buildSvg({ allReleases, chartReleases, totalDownloads, snapshotPretty, dataHash }) {
  const W = 980;
  const H = 488;
  const plotLeft = 66;
  const plotRight = 950;
  const plotWidth = plotRight - plotLeft; // 884px

  const n = chartReleases.length;
  const gap = n <= 7 ? 12 : 10;
  const cardWidth = Math.min(116, Math.floor((plotWidth - gap * (n - 1)) / n));
  const usedWidth = n * cardWidth + (n - 1) * gap;
  const startX = Math.round(plotLeft + (plotWidth - usedWidth) / 2);

  // Cumulative up to each release across ALL releases
  let running = 0;
  const cumByTag = new Map();
  for (const r of allReleases) {
    running += r.downloads;
    cumByTag.set(r.tag, running);
  }

  const maxReleaseDownloads = Math.max(...chartReleases.map((r) => r.downloads), 0);
  const { step, yMax } = computeNiceAxis(maxReleaseDownloads);

  // Find latest release matching max downloads (if > 0)
  let peakTag = null;
  if (maxReleaseDownloads > 0) {
    for (const r of chartReleases) {
      if (r.downloads >= maxReleaseDownloads) peakTag = r.tag;
    }
  }

  const firstBuild = allReleases[0]?.build ? `Build ${allReleases[0].build}` : allReleases[0]?.tag || 'Start';
  const lastRel = allReleases[allReleases.length - 1];
  const lastBuild = lastRel?.build ? `Build ${lastRel.build}` : lastRel?.tag || 'Latest';
  const kpiSub = peakTag
    ? `${allReleases.length} Releases · Peak ${maxReleaseDownloads} on ${peakTag}`
    : `${allReleases.length} Releases · Live GitHub Stats`;

  // Band 1 coordinates: y=114 (yMax) .. y=246 (0), height=132
  const barTopY = 114;
  const barBaseY = 246;
  const barSpanH = barBaseY - barTopY; // 132px
  const gridYs = [0, 1, 2, 3, 4].map((i) => ({
    val: yMax - i * step,
    y: barTopY + i * (barSpanH / 4),
    isBase: i === 4,
  }));

  // Band 2 coordinates: y=292..354, height=62
  const cumBaseY = 354;
  const cumSpanH = 62;
  const cumMax = Math.max(totalDownloads * 1.1, 10);

  const cols = chartReleases.map((r, i) => {
    const cardX = startX + i * (cardWidth + gap);
    const cx = Number((cardX + cardWidth / 2).toFixed(1));
    const cumVal = cumByTag.get(r.tag) ?? 0;
    const cumY = Number((cumBaseY - (cumVal / cumMax) * cumSpanH).toFixed(1));
    const isPeak = r.tag === peakTag && r.downloads > 0;
    const isLatest = r.tag === lastRel?.tag;
    const h = r.downloads > 0 ? Math.max(6, Number(((r.downloads / yMax) * barSpanH).toFixed(1))) : 0;
    const barY = Number((barBaseY - h).toFixed(1));
    return { ...r, i, cardX, cx, cumVal, cumY, isPeak, isLatest, h, barY };
  });

  const gridLinesXml = gridYs
    .map(
      (g) =>
        `  <line x1="60" y1="${g.y}" x2="956" y2="${g.y}" stroke="#FFFFFF" stroke-opacity="${
          g.isBase ? '0.16' : '0.06'
        }"/>`,
    )
    .join('\n');

  const gridLabelsXml = gridYs
    .map(
      (g) =>
        `  <text x="50" y="${g.y + 4}" text-anchor="end" fill="#6B7280" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="10.5">${g.val}</text>`,
    )
    .join('\n');

  const pillarXml = cols
    .map((c) => {
      if (c.downloads === 0) {
        const tagShort = c.build ? `0 (New b${c.build})` : '0 (New)';
        return [
          `  <!-- ${escapeXml(c.tag)}: 0 downloads -->`,
          `  <rect x="${c.cx - 6}" y="236" width="12" height="10" rx="5" fill="#180A0D" stroke="#FB7185" stroke-dasharray="3 2" stroke-width="1"/>`,
          `  <text x="${c.cx}" y="224" text-anchor="middle" fill="#FCA5A5" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="11" font-weight="600">${escapeXml(
            tagShort,
          )}</text>`,
        ].join('\n');
      }
      const label = c.isPeak ? `${c.downloads} Peak` : `${c.downloads}`;
      const labelY = c.isPeak ? Number(Math.max(106, c.barY - 12).toFixed(1)) : Number((c.barY - 10).toFixed(1));
      const labelColor = c.isPeak ? '#FCA5A5' : '#E5E7EB';
      const aura = c.isPeak
        ? `  <rect x="${c.cx - 10}" y="${Number((c.barY - 3).toFixed(1))}" width="20" height="${Number(
            (c.h + 3).toFixed(1),
          )}" rx="10" fill="#FB0B18" fill-opacity="0.16"/>\n`
        : '';
      return [
        `  <!-- ${escapeXml(c.tag)}: ${c.downloads} -->`,
        `${aura}  <rect x="${c.cx - 6}" y="${c.barY}" width="12" height="${c.h}" rx="6" fill="url(#${
          c.isPeak ? 'pillarPeakGrad' : 'pillarGrad'
        })" stroke="${c.isPeak ? '#FCA5A5' : '#FDA4AF'}" stroke-opacity="${c.isPeak ? '0.50' : '0.30'}" stroke-width="0.75"/>`,
        `  <text x="${c.cx}" y="${labelY}" text-anchor="middle" fill="${labelColor}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="12" font-weight="700">${escapeXml(
          label,
        )}</text>`,
      ].join('\n');
    })
    .join('\n\n');

  const connectorsXml = cols
    .map(
      (c) =>
        `  <line x1="${c.cx}" y1="${cumBaseY}" x2="${c.cx}" y2="370" stroke="${
          c.isLatest ? '#FB7185' : c.isPeak ? '#C61826' : '#FFFFFF'
        }" stroke-opacity="${c.isLatest || c.isPeak ? '0.45' : '0.10'}" stroke-dasharray="2 2"/>`,
    )
    .join('\n');

  const areaPoints = [
    `${cols[0].cx} ${cumBaseY}`,
    ...cols.map((c) => `${c.cx} ${c.cumY}`),
    `${cols[cols.length - 1].cx} ${cumBaseY}`,
  ];
  const areaPath = `M ${areaPoints.join(' L ')} Z`;

  // Split cumulative polyline if latest release still has 0 downloads (dashed plateau)
  const hasTrailingZero = cols.length > 1 && cols[cols.length - 1].downloads === 0;
  const solidCols = hasTrailingZero ? cols.slice(0, cols.length - 1) : cols;
  const solidPtsStr = solidCols.map((c) => `${c.cx},${c.cumY}`).join(' ');
  const dashedTail = hasTrailingZero
    ? `\n  <line x1="${cols[cols.length - 2].cx}" y1="${cols[cols.length - 2].cumY}" x2="${
        cols[cols.length - 1].cx
      }" y2="${cols[cols.length - 1].cumY}" stroke="#FB7185" stroke-width="1.8" stroke-dasharray="5 4"/>`
    : '';

  const cumDotsXml = cols
    .map((c, idx) => {
      const showPlus = c.isLatest && c.downloads === 0 && c.cumVal > 0;
      const textVal = showPlus ? `${c.cumVal}+` : `${c.cumVal}`;
      const labelY = Number((c.cumY - 12).toFixed(1));
      if (c.isPeak || (c.isLatest && c.downloads > 0)) {
        return `  <circle cx="${c.cx}" cy="${c.cumY}" r="4.2" fill="#FB0B18" stroke="#FFFFFF" stroke-width="1.5"/>\n  <text x="${c.cx}" y="${labelY}" text-anchor="middle" fill="#FFFFFF" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="11" font-weight="700">${textVal}</text>`;
      }
      if (c.isLatest && showPlus) {
        return `  <circle cx="${c.cx}" cy="${c.cumY}" r="3.6" fill="#110609" stroke="#FB7185" stroke-width="2"/>\n  <text x="${c.cx}" y="${labelY}" text-anchor="middle" fill="#FCA5A5" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="10.5" font-weight="600">${textVal}</text>`;
      }
      return `  <circle cx="${c.cx}" cy="${c.cumY}" r="3.6" fill="#050507" stroke="#FB7185" stroke-width="2"/>\n  <text x="${c.cx}" y="${Number(
        (c.cumY - 11).toFixed(1),
      )}" text-anchor="middle" fill="${idx === cols.length - 1 ? '#FFFFFF' : '#D1D5DB'}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="10.5" font-weight="600">${textVal}</text>`;
    })
    .join('\n\n');

  const tagFontSize = cardWidth < 104 ? 10.5 : 12;
  const subFontSize = cardWidth < 104 ? 9 : 10;
  const peakFontSize = cardWidth < 104 ? 9.5 : 10.5;

  const cardsXml = cols
    .map((c) => {
      const fill = c.isLatest || c.isPeak ? '#15080B' : '#0C0D12';
      const stroke = c.isLatest ? '#FB7185' : c.isPeak ? '#C61826' : '#FFFFFF';
      const strokeOp = c.isLatest ? '0.72' : c.isPeak ? '0.58' : '0.09';
      const titleFill = c.isLatest || c.isPeak ? '#FFFFFF' : '#F9FAFB';
      const metaFill = c.isLatest || c.isPeak ? '#FCA5A5' : '#9CA3AF';
      const peakFill = c.isLatest || c.isPeak ? '#FFFFFF' : '#E5E7EB';
      const subText = c.build ? `Build ${c.build} · ${c.shortDate}` : c.shortDate;
      const [l1, l2] = c.svgLines;
      return [
        `  <!-- Card ${c.i}: ${escapeXml(c.tag)} -->`,
        `  <rect x="${c.cardX}" y="370" width="${cardWidth}" height="94" rx="14" fill="${fill}" stroke="${stroke}" stroke-opacity="${strokeOp}"/>`,
        `  <text x="${c.cx}" y="392" text-anchor="middle" fill="${titleFill}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="${tagFontSize}" font-weight="700">${escapeXml(
          c.tag,
        )}</text>`,
        `  <text x="${c.cx}" y="408" text-anchor="middle" fill="${metaFill}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="${subFontSize}">${escapeXml(
          subText,
        )}</text>`,
        `  <line x1="${c.cardX + 14}" y1="418" x2="${c.cardX + cardWidth - 14}" y2="418" stroke="#FFFFFF" stroke-opacity="${
          c.isLatest || c.isPeak ? '0.10' : '0.08'
        }"/>`,
        `  <text x="${c.cx}" y="${l2 ? '436' : '443'}" text-anchor="middle" fill="${peakFill}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="${peakFontSize}" font-weight="600">${escapeXml(
          l1,
        )}</text>`,
        l2
          ? `  <text x="${c.cx}" y="451" text-anchor="middle" fill="${peakFill}" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="${peakFontSize}" font-weight="600">${escapeXml(
              l2,
            )}</text>`
          : '',
      ]
        .filter(Boolean)
        .join('\n');
    })
    .join('\n\n');

  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" width="${W}" height="${H}" role="img" aria-label="Y Play all-time GitHub release downloads and peak feature evolution graph">
  <!-- data-hash: ${dataHash} -->
  <defs>
    <linearGradient id="bgDark" x1="0%" y1="0%" x2="100%" y2="100%">
      <stop offset="0%" stop-color="#050507"/>
      <stop offset="60%" stop-color="#09090D"/>
      <stop offset="100%" stop-color="#120609"/>
    </linearGradient>
    <radialGradient id="carmineGlow" cx="84%" cy="12%" r="58%">
      <stop offset="0%" stop-color="#C61826" stop-opacity="0.20"/>
      <stop offset="100%" stop-color="#C61826" stop-opacity="0"/>
    </radialGradient>
    <linearGradient id="pillarGrad" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#F87171"/>
      <stop offset="32%" stop-color="#E11D48"/>
      <stop offset="100%" stop-color="#7F1D1D"/>
    </linearGradient>
    <linearGradient id="pillarPeakGrad" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#FF3B4E"/>
      <stop offset="45%" stop-color="#E1091C"/>
      <stop offset="100%" stop-color="#880D19"/>
    </linearGradient>
    <linearGradient id="cumArea" x1="0%" y1="0%" x2="0%" y2="100%">
      <stop offset="0%" stop-color="#C61826" stop-opacity="0.28"/>
      <stop offset="100%" stop-color="#C61826" stop-opacity="0.01"/>
    </linearGradient>
    <pattern id="dotMatrix" x="0" y="0" width="22" height="22" patternUnits="userSpaceOnUse">
      <circle cx="11" cy="11" r="0.9" fill="#FFFFFF" fill-opacity="0.055"/>
    </pattern>
  </defs>

  <rect x="0" y="0" width="${W}" height="${H}" rx="24" fill="url(#bgDark)"/>
  <rect x="0" y="0" width="${W}" height="${H}" rx="24" fill="url(#carmineGlow)"/>
  <rect x="520" y="16" width="440" height="190" fill="url(#dotMatrix)"/>
  <rect x="1" y="1" width="978" height="486" rx="23" fill="none" stroke="#FFFFFF" stroke-opacity="0.10" stroke-width="1.2"/>

  <!-- Header -->
  <rect x="28" y="24" width="3.5" height="42" rx="1.75" fill="#FB0B18"/>
  <text x="42" y="42" fill="#F9FAFB" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="19" font-weight="700">Y Play · Release Downloads &amp; Peak Feature Growth</text>
  <text x="42" y="62" fill="#9CA3AF" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="12">GitHub Releases · Chronological ${escapeXml(
    firstBuild,
  )} to ${escapeXml(lastBuild)} (Auto-Updated: ${escapeXml(snapshotPretty)})</text>

  <rect x="712" y="22" width="240" height="50" rx="14" fill="#110609" stroke="#C61826" stroke-opacity="0.52" stroke-width="1"/>
  <text x="832" y="44" text-anchor="middle" fill="#FFFFFF" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="14" font-weight="700">${totalDownloads} All-Time Downloads</text>
  <text x="832" y="61" text-anchor="middle" fill="#FCA5A5" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="11">${escapeXml(
    kpiSub,
  )}</text>

  <!-- Band 1: Thin Pillar Bars -->
  <text x="60" y="96" fill="#9CA3AF" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="11" font-weight="600">Downloads per Release</text>
${gridLinesXml}

${gridLabelsXml}

${pillarXml}

  <!-- Band 2: Cumulative Adoption Trajectory -->
  <text x="60" y="269" fill="#9CA3AF" font-family="'Segoe UI', -apple-system, BlinkMacSystemFont, Helvetica, Arial, sans-serif" font-size="11" font-weight="600">Cumulative All-Time Downloads &amp; Improvement Arc</text>
  <line x1="60" y1="${cumBaseY}" x2="956" y2="${cumBaseY}" stroke="#FFFFFF" stroke-opacity="0.10"/>

  <!-- Subtle column connectors to feature cards -->
${connectorsXml}

  <path d="${areaPath}" fill="url(#cumArea)"/>
  <polyline points="${solidPtsStr}" fill="none" stroke="#FB7185" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>${dashedTail}

${cumDotsXml}

  <!-- Band 3: Peak Feature Cards -->
${cardsXml}
</svg>
`;
}

function buildReadmeSection({ allReleases, totalDownloads, isoDay }) {
  const newestFirst = [...allReleases].reverse();
  const rows = newestFirst
    .map((r, idx) => {
      const badgeColor = idx === 0 ? 'C61826' : '1F2937';
      const buildCol = r.build ? `Build \`${r.build}\` · ${r.shortDate}` : r.shortDate;
      const snapNote =
        idx === 0 && r.downloads === 0
          ? '`0` on fresh Build ' + (r.build || 'assets') + (r.build ? ' assets' : '')
          : `\`${r.downloads}\` synced`;
      return `| [\`${r.tag}\`](${r.htmlUrl}) | ${buildCol} | ![${r.tag} downloads](https://img.shields.io/github/downloads/${REPO}/${encodeURIComponent(
        r.tag,
      )}/total?style=flat-square&color=${badgeColor}&labelColor=09090C&label=Live) (${snapNote}) | ${r.tablePeak} |`;
    })
    .join('\n');

  return [
    '<!-- RELEASE_GRAPH_START -->',
    '<p align="center">',
    '  <img src="docs/release-evolution-dark.svg" alt="Y Play GitHub Releases all-time download counts and peak feature progression chart" width="960" />',
    '</p>',
    '',
    '| Release | Build & Date | Downloads (Live / Synced) | Peak Feature |',
    '| --- | --- | --- | --- |',
    rows,
    '',
    `> **All-Time GitHub Total:** **\`${totalDownloads}\` downloads** across \`${allReleases.length}\` releases (auto-synced \`${isoDay}\` via GitHub Actions + live shields).`,
    '<!-- RELEASE_GRAPH_END -->',
  ].join('\n');
}

async function main() {
  const releases = await fetchAllReleases();
  if (!releases.length) {
    console.log('No published GitHub releases found; skipping update.');
    return;
  }

  const totalDownloads = releases.reduce((sum, r) => sum + r.downloads, 0);
  const dataHash = releases.map((r) => `${r.tag}:${r.downloads}`).join('|');

  const existingSvg = fs.existsSync(SVG_PATH) ? fs.readFileSync(SVG_PATH, 'utf8') : '';
  const hashMatch = existingSvg.match(/<!--\s*data-hash:\s*([^>]+?)\s*-->/);
  const existingReadme = fs.readFileSync(README_PATH, 'utf8');
  const hasMarkers =
    existingReadme.includes('<!-- RELEASE_GRAPH_START -->') &&
    existingReadme.includes('<!-- RELEASE_GRAPH_END -->');

  if (!FORCE && hasMarkers && hashMatch && hashMatch[1].trim() === dataHash) {
    console.log(`No release download changes detected (total=${totalDownloads}, hash=${dataHash}).`);
    return;
  }

  const now = new Date();
  const chartReleases = selectChartColumns(releases);
  const svg = buildSvg({
    allReleases: releases,
    chartReleases,
    totalDownloads,
    snapshotPretty: formatDateFull(now),
    dataHash,
  });

  fs.mkdirSync(path.dirname(SVG_PATH), { recursive: true });
  fs.writeFileSync(SVG_PATH, svg, 'utf8');

  const newBlock = buildReadmeSection({
    allReleases: releases,
    totalDownloads,
    isoDay: formatIsoDay(now),
  });

  if (!hasMarkers) {
    throw new Error('Missing <!-- RELEASE_GRAPH_START --> / <!-- RELEASE_GRAPH_END --> markers in README.md');
  }
  const updatedReadme = existingReadme.replace(
    /<!-- RELEASE_GRAPH_START -->[\s\S]*?<!-- RELEASE_GRAPH_END -->/,
    newBlock,
  );
  fs.writeFileSync(README_PATH, updatedReadme, 'utf8');

  console.log(`Updated chart & README: total=${totalDownloads}, releases=${releases.length}, hash=${dataHash}`);
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
