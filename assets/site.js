/* AUNIX Website Experience Engine (?v=20261228s)
   Zero dependencies, progressive enhancement, reduced-motion safe,
   DNT-respecting local telemetry hook (no cookies / no third-party beacons). */
(function () {
  "use strict";

  const root = document.documentElement;
  const reduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const dnt = navigator.doNotTrack === "1" || window.doNotTrack === "1";

  /* ------------------------------------------------------------------
     0. Privacy-Conscious Local Event Hook (Part 20)
        Dispatches CustomEvent("aunix:track") strictly inside the page.
        Zero cookies, zero PII, zero external requests. Click != install.
     ------------------------------------------------------------------ */
  const track = (event, meta) => {
    if (dnt) return;
    try {
      window.dispatchEvent(new CustomEvent("aunix:track", { detail: { event, meta: meta || {}, ts: Date.now() } }));
    } catch (e) {}
  };
  window.AUNIX_TRACK = track;
  const announcer = document.getElementById("a11yAnnouncer");
  const announce = (msg) => {
    if (!announcer || !msg) return;
    announcer.textContent = "";
    requestAnimationFrame(() => { announcer.textContent = msg; });
  };
  document.addEventListener("click", (e) => {
    const cta = e.target.closest("[data-track-cta]");
    if (cta) track("cta_click", { id: cta.getAttribute("data-track-cta") });
    const gh = e.target.closest("[data-track-gh]");
    if (gh) track("github_click", { id: gh.getAttribute("data-track-gh") });
  });

  /* ------------------------------------------------------------------
     1. 3-Theme Switcher (Dark OLED / Light Hero / Mono OLED)
     ------------------------------------------------------------------ */
  const THEMES = ["dark", "light", "mono"];
  const THEME_COLORS = { dark: "#050505", light: "#f4f4f6", mono: "#000000" };
  const metaTheme = document.querySelector('meta[name="theme-color"]');
  const themeBtn = document.getElementById("themeToggle");
  const themeTiles = document.querySelectorAll("[data-set-theme]");
  let initialTheme = "dark";
  try {
    const saved = localStorage.getItem("yplay_site_theme");
    if (THEMES.includes(saved)) initialTheme = saved;
    else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches) initialTheme = "light";
  } catch (e) {}

  function applyTheme(next) {
    if (!THEMES.includes(next)) next = "dark";
    root.setAttribute("data-theme", next);
    if (metaTheme) metaTheme.setAttribute("content", THEME_COLORS[next] || "#050505");
    try { localStorage.setItem("yplay_site_theme", next); } catch (e) {}
    themeTiles.forEach((t) => t.classList.toggle("is-current", t.getAttribute("data-set-theme") === next));
    if (themeBtn) {
      const label = next === "dark" ? "Dark" : next === "light" ? "Light" : "Mono";
      const nxt = THEMES[(THEMES.indexOf(next) + 1) % THEMES.length];
      themeBtn.setAttribute("aria-label", "Theme: " + label + " — switch to " + nxt);
      themeBtn.setAttribute("title", "Theme: " + label + " (click for " + nxt + ")");
    }
    announce("Theme set to " + (next === "dark" ? "Dark OLED" : next === "light" ? "Light Hero" : "Mono OLED"));
  }
  if (themeBtn) {
    themeBtn.innerHTML =
      '<span class="theme-morph" aria-hidden="true">' +
        '<svg class="ico-sun" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"/></svg>' +
        '<svg class="ico-moon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>' +
        '<svg class="ico-mono" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><circle cx="12" cy="12" r="9"/><path d="M12 3a9 9 0 0 0 0 18z" fill="currentColor"/></svg>' +
      "</span>";
    themeBtn.addEventListener("click", () => {
      const cur = root.getAttribute("data-theme") || "dark";
      applyTheme(THEMES[(THEMES.indexOf(cur) + 1) % THEMES.length]);
    });
  }
  themeTiles.forEach((btn) => btn.addEventListener("click", () => applyTheme(btn.getAttribute("data-set-theme"))));
  applyTheme(initialTheme);

  /* ------------------------------------------------------------------
     2. Scroll Progress, Header Scroll State, Back-to-Top Ring & Sticky CTA
     ------------------------------------------------------------------ */
  const headerEl = document.getElementById("siteHeader");
  const prog = document.createElement("div");
  prog.className = "scroll-progress";
  prog.setAttribute("aria-hidden", "true");
  document.body.prepend(prog);

  const toTop = document.createElement("button");
  toTop.type = "button";
  toTop.className = "to-top";
  toTop.setAttribute("aria-label", "Back to top");
  const RING_C = 141.37;
  toTop.innerHTML =
    '<svg class="ring" viewBox="0 0 48 48" aria-hidden="true">' +
      '<circle class="ring-track" cx="24" cy="24" r="22.5" fill="none" stroke-width="2.2"/>' +
      '<circle class="ring-prog" cx="24" cy="24" r="22.5" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-dasharray="' + RING_C + '" stroke-dashoffset="' + RING_C + '"/>' +
    "</svg>" +
    '<svg class="arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m18 15-6-6-6 6"/></svg>';
  document.body.appendChild(toTop);
  const ringProg = toTop.querySelector(".ring-prog");
  toTop.addEventListener("click", () => window.scrollTo({ top: 0, behavior: reduced ? "auto" : "smooth" }));

  const stickyCta = document.getElementById("stickyMobileCta");
  const heroSec = document.getElementById("hero");
  const dlSec = document.getElementById("download");
  const footerSec = document.getElementById("siteFooter");
  const visState = { hero: true, dl: false, footer: false };
  function syncStickyCta() {
    if (!stickyCta) return;
    stickyCta.classList.toggle("show", !visState.hero && !visState.dl && !visState.footer && !document.body.classList.contains("menu-open"));
  }
  if (stickyCta && "IntersectionObserver" in window) {
    const sObs = new IntersectionObserver((entries) => {
      entries.forEach((en) => {
        if (en.target === heroSec) visState.hero = en.isIntersecting;
        if (en.target === dlSec) visState.dl = en.isIntersecting;
        if (en.target === footerSec) visState.footer = en.isIntersecting;
      });
      syncStickyCta();
    }, { threshold: 0.08 });
    [heroSec, dlSec, footerSec].forEach((el) => { if (el) sObs.observe(el); });
  }

  let updateScrollSpy = () => {};
  const scrollMilestones = new Set();
  let ticking = false;
  function onScroll() {
    ticking = false;
    const sy = window.scrollY || 0;
    const max = document.documentElement.scrollHeight - window.innerHeight;
    const frac = max > 0 ? Math.min(1, Math.max(0, sy / max)) : 0;
    prog.style.width = (frac * 100).toFixed(2) + "%";
    if (headerEl) headerEl.classList.toggle("is-scrolled", sy > 18);
    toTop.classList.toggle("show", sy > 480);
    if (ringProg) ringProg.style.strokeDashoffset = (RING_C * (1 - frac)).toFixed(2);
    [25, 50, 75, 100].forEach((m) => {
      if (frac * 100 >= m && !scrollMilestones.has(m)) {
        scrollMilestones.add(m);
        track("scroll_depth", { pct: m });
      }
    });
    updateScrollSpy();
  }
  window.addEventListener("scroll", () => { if (!ticking) { ticking = true; requestAnimationFrame(onScroll); } }, { passive: true });
  onScroll();

  /* ------------------------------------------------------------------
     3. Mobile Navigation Drawer (with Body Scroll-Lock) + Sliding Pill
     ------------------------------------------------------------------ */
  const menuBtn = document.getElementById("menuToggle");
  const navLinks = document.getElementById("navLinks");
  if (menuBtn && navLinks) {
    const setMenu = (open, restoreFocus) => {
      navLinks.classList.toggle("open", open);
      menuBtn.classList.toggle("is-open", open);
      menuBtn.setAttribute("aria-expanded", String(open));
      document.body.classList.toggle("menu-open", open);
      syncStickyCta();
      if (open) {
        const first = navLinks.querySelector("a");
        if (first) setTimeout(() => first.focus(), 40);
      } else if (restoreFocus) {
        menuBtn.focus();
      }
    };
    menuBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      const willOpen = !navLinks.classList.contains("open");
      setMenu(willOpen, !willOpen);
    });
    navLinks.querySelectorAll("a").forEach((a) => a.addEventListener("click", () => setMenu(false, false)));
    document.addEventListener("keydown", (e) => { if (e.key === "Escape" && navLinks.classList.contains("open")) setMenu(false, true); });
    window.addEventListener("resize", () => { if (window.innerWidth > 720 && navLinks.classList.contains("open")) setMenu(false, false); });

    // Sliding active indicator on desktop nav
    const items = Array.from(navLinks.querySelectorAll("a:not(.btn)"));
    let ind = navLinks.querySelector(".nav-indicator");
    if (!ind && items.length) {
      ind = document.createElement("span");
      ind.className = "nav-indicator";
      ind.setAttribute("aria-hidden", "true");
      navLinks.prepend(ind);
    }
    const moveInd = (el) => {
      if (!ind || !el || window.innerWidth <= 720) { if (ind) ind.style.opacity = "0"; return; }
      const nr = navLinks.getBoundingClientRect();
      const r = el.getBoundingClientRect();
      ind.style.width = r.width.toFixed(1) + "px";
      ind.style.transform = "translateX(" + (r.left - nr.left - 4).toFixed(1) + "px)";
      ind.style.opacity = "1";
    };
    const getActive = () =>
      items.find((a) => a.classList.contains("is-active")) ||
      items.find((a) => a.getAttribute("aria-current") === "page") ||
      items[0];
    requestAnimationFrame(() => moveInd(getActive()));
    window.addEventListener("resize", () => moveInd(getActive()));
    items.forEach((a) => {
      a.addEventListener("mouseenter", () => moveInd(a));
      a.addEventListener("focus", () => moveInd(a));
    });
    navLinks.addEventListener("mouseleave", () => moveInd(getActive()));

    const spyIds = ["twins", "features", "screenshots", "download"];
    const spyEls = spyIds.map((id) => document.getElementById(id)).filter(Boolean);
    if (spyEls.length) {
      let lastKey = "";
      updateScrollSpy = () => {
        const sy = window.scrollY || 0;
        const probe = 180;
        let current = null;
        if (sy >= 180) {
          for (let i = 0; i < spyEls.length; i++) {
            const el = spyEls[i];
            if (el.getBoundingClientRect().top <= probe) current = el;
          }
          // When scrolled near the bottom of the page, keep Download active if past FAQ
          if (!current && sy + window.innerHeight >= document.documentElement.scrollHeight - 40) {
            current = spyEls[spyEls.length - 1];
          }
        }
        const key = current ? current.id : "home";
        if (key === lastKey) return;
        lastKey = key;
        items.forEach((x) => x.classList.remove("is-active"));
        if (current) {
          const match = items.find((a) => a.getAttribute("href") === "#" + current.id);
          if (match) { match.classList.add("is-active"); moveInd(match); return; }
        }
        moveInd(getActive());
      };
      requestAnimationFrame(updateScrollSpy);
      window.addEventListener("hashchange", () => setTimeout(updateScrollSpy, 80));
    }
  }

  /* ------------------------------------------------------------------
     4. Stacked Card-Swipe Hero Deck
     ------------------------------------------------------------------ */
  const deck = document.getElementById("heroDeck");
  const stackEl = document.getElementById("cardStack");
  if (deck && stackEl) {
    const cards = Array.from(stackEl.querySelectorAll(".stack-card"));
    const dotsWrap = document.getElementById("deckDots");
    const lbl = document.getElementById("deckLabel");
    const prevBtn = deck.querySelector(".deck-prev");
    const nextBtn = deck.querySelector(".deck-next");
    const pauseBtn = document.getElementById("deckPause");
    const N = cards.length;
    let cur = 0, dragging = false, animating = false, startX = 0, deltaX = 0, paused = false, userPaused = reduced;
    const syncDeckPause = () => {
      deck.classList.toggle("is-paused", paused || userPaused);
      if (!pauseBtn) return;
      pauseBtn.setAttribute("aria-pressed", String(userPaused));
      pauseBtn.setAttribute("aria-label", userPaused ? "Play preview rotation" : "Pause preview rotation");
      pauseBtn.innerHTML = userPaused
        ? '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M7 4.8v14.4a1 1 0 0 0 1.5.86l11.6-7.2a1 1 0 0 0 0-1.72L8.5 3.94A1 1 0 0 0 7 4.8z"/></svg>'
        : '<svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><rect x="6" y="5" width="4" height="14" rx="1.2"/><rect x="14" y="5" width="4" height="14" rx="1.2"/></svg>';
    };
    if (pauseBtn) {
      syncDeckPause();
      pauseBtn.addEventListener("click", () => { userPaused = !userPaused; syncDeckPause(); });
    }

    const dots = dotsWrap ? cards.map((c, i) => {
      const b = document.createElement("button");
      b.type = "button";
      b.className = "deck-dot" + (i === 0 ? " active" : "");
      b.setAttribute("aria-label", "Preview " + (c.dataset.label || i + 1));
      b.addEventListener("click", () => { if (i !== cur && !animating) swipeTo(i, i > cur ? -1 : 1); });
      dotsWrap.appendChild(b);
      return b;
    }) : [];

    const setPositions = () => {
      cards.forEach((c, i) => {
        c.style.transform = ""; c.style.opacity = "";
        c.classList.remove("is-dragging", "is-fling-left", "is-fling-right");
        const d = (i - cur + N) % N;
        c.setAttribute("data-pos", d === 0 ? "0" : d === 1 ? "1" : d === 2 ? "2" : "back");
      });
      dots.forEach((d, i) => d.classList.toggle("active", i === cur));
      if (lbl) lbl.textContent = cards[cur].dataset.label || "";
    };
    const swipeTo = (nextIdx, dir) => {
      if (animating) return;
      animating = true;
      const top = cards[cur];
      top.classList.remove("is-dragging");
      top.classList.add(dir < 0 ? "is-fling-left" : "is-fling-right");
      cur = ((nextIdx % N) + N) % N;
      cards.forEach((c, i) => {
        if (c === top) return;
        c.style.transform = ""; c.style.opacity = "";
        c.classList.remove("is-dragging");
        const d = (i - cur + N) % N;
        c.setAttribute("data-pos", d === 0 ? "0" : d === 1 ? "1" : d === 2 ? "2" : "back");
      });
      dots.forEach((d, i) => d.classList.toggle("active", i === cur));
      if (lbl) lbl.textContent = cards[cur].dataset.label || "";
      setTimeout(() => {
        top.classList.remove("is-fling-left", "is-fling-right");
        top.setAttribute("data-pos", "back");
        top.style.transform = ""; top.style.opacity = "";
        animating = false;
      }, 390);
    };
    if (prevBtn) prevBtn.addEventListener("click", () => swipeTo((cur - 1 + N) % N, 1));
    if (nextBtn) nextBtn.addEventListener("click", () => swipeTo((cur + 1) % N, -1));

    stackEl.addEventListener("pointerdown", (e) => {
      if (animating) return;
      dragging = true; paused = true; deck.classList.add("is-paused");
      startX = e.clientX; deltaX = 0;
      stackEl.setPointerCapture(e.pointerId);
      cards[cur].classList.add("is-dragging");
    });
    stackEl.addEventListener("pointermove", (e) => {
      if (!dragging) return;
      deltaX = e.clientX - startX;
      cards[cur].style.transform = "translate3d(" + deltaX.toFixed(1) + "px," + (Math.abs(deltaX) * 0.06).toFixed(1) + "px,0) rotate(" + (deltaX * 0.06).toFixed(2) + "deg)";
      const next = cards[(cur + 1) % N];
      if (next) {
        const p = Math.min(1, Math.abs(deltaX) / 140);
        next.classList.add("is-dragging");
        next.style.transform = "translate3d(" + (34 * (1 - p)).toFixed(1) + "px," + (12 * (1 - p)).toFixed(1) + "px,0) rotate(" + (5.5 * (1 - p)).toFixed(2) + "deg) scale(" + (0.92 + 0.08 * p).toFixed(3) + ")";
        next.style.opacity = (0.84 + 0.16 * p).toFixed(2);
      }
    });
    const endDrag = () => {
      if (!dragging) return;
      dragging = false; paused = false; deck.classList.remove("is-paused");
      const next = cards[(cur + 1) % N];
      if (next) { next.classList.remove("is-dragging"); next.style.transform = ""; next.style.opacity = ""; }
      cards[cur].classList.remove("is-dragging");
      if (Math.abs(deltaX) > 60) swipeTo(deltaX < 0 ? (cur + 1) % N : (cur - 1 + N) % N, deltaX < 0 ? -1 : 1);
      else cards[cur].style.transform = "";
      deltaX = 0;
    };
    stackEl.addEventListener("pointerup", endDrag);
    stackEl.addEventListener("pointercancel", endDrag);
    deck.addEventListener("mouseenter", () => { paused = true; syncDeckPause(); });
    deck.addEventListener("mouseleave", () => { paused = false; syncDeckPause(); });
    if (!reduced) setInterval(() => { if (!paused && !userPaused && !animating && !document.hidden) swipeTo((cur + 1) % N, -1); }, 4500);
    setPositions();
  }

  /* ------------------------------------------------------------------
     5. Interactive 8-Screen Product Showcase Switcher (ARIA Tabpanel)
     ------------------------------------------------------------------ */
  const scTabs = Array.from(document.querySelectorAll(".sc-tab"));
  const scStage = document.getElementById("showcaseStage");
  const scImg = document.getElementById("scImg");
  const scBadge = document.getElementById("scBadge");
  const scTitle = document.getElementById("scTitle");
  const scDesc = document.getElementById("scDesc");
  const scSpec = document.getElementById("scSpec");
  const scHighlights = document.getElementById("scHighlights");
  const scJumpLive = document.getElementById("scJumpLive");
  let scTimer = null;

  function renderHighlights(csv) {
    if (!scHighlights) return;
    scHighlights.textContent = "";
    String(csv || "").split("|").map((s) => s.trim()).filter(Boolean).forEach((txt) => {
      const chip = document.createElement("span");
      chip.className = "sc-hl-chip";
      chip.textContent = txt;
      scHighlights.appendChild(chip);
    });
  }

  function selectShowcase(idx, fromUser) {
    const tab = scTabs[idx];
    if (!tab || !scImg) return;
    scTabs.forEach((t, i) => {
      t.classList.toggle("active", i === idx);
      t.setAttribute("aria-selected", String(i === idx));
      t.setAttribute("tabindex", i === idx ? "0" : "-1");
    });
    if (scStage && tab.id) scStage.setAttribute("aria-labelledby", tab.id);
    if (fromUser) track("showcase_tab", { idx: idx + 1, title: tab.getAttribute("data-sc-title") || "" });
    const src = tab.getAttribute("data-sc-src") || "";
    const apply = () => {
      scImg.src = src;
      scImg.alt = (tab.getAttribute("data-sc-title") || "AUNIX screen") + " mockup";
      if (scBadge) scBadge.textContent = "Preview 0" + (idx + 1) + " / 0" + scTabs.length;
      if (scTitle) scTitle.textContent = tab.getAttribute("data-sc-title") || "";
      if (scDesc) scDesc.textContent = tab.getAttribute("data-sc-desc") || "";
      if (scSpec) scSpec.textContent = tab.getAttribute("data-sc-spec") || "";
      renderHighlights(tab.getAttribute("data-sc-highlights"));
      scImg.classList.remove("is-switching");
    };
    clearTimeout(scTimer);
    if (reduced) { apply(); return; }
    scImg.classList.add("is-switching");
    scTimer = setTimeout(apply, 180);
  }
  scTabs.forEach((tab, i) => {
    tab.addEventListener("click", () => selectShowcase(i, true));
    tab.addEventListener("keydown", (e) => {
      if (e.key === "ArrowDown" || e.key === "ArrowRight") { e.preventDefault(); const n = (i + 1) % scTabs.length; scTabs[n].focus(); selectShowcase(n, true); }
      if (e.key === "ArrowUp" || e.key === "ArrowLeft") { e.preventDefault(); const p = (i - 1 + scTabs.length) % scTabs.length; scTabs[p].focus(); selectShowcase(p, true); }
      if (e.key === "Home") { e.preventDefault(); scTabs[0].focus(); selectShowcase(0, true); }
      if (e.key === "End") { e.preventDefault(); scTabs[scTabs.length - 1].focus(); selectShowcase(scTabs.length - 1, true); }
    });
  });
  if (scJumpLive) {
    scJumpLive.addEventListener("click", () => {
      const liveBtn = document.querySelector('[data-gallery-src="live"]');
      if (liveBtn) liveBtn.click();
      const gal = document.getElementById("screenshots");
      if (gal) gal.scrollIntoView({ behavior: reduced ? "auto" : "smooth", block: "start" });
      track("showcase_jump_live", {});
    });
  }

  /* ------------------------------------------------------------------
     6. Dedicated TWINS 6-Step Sync Sequence
     ------------------------------------------------------------------ */
  const twinsStage = document.getElementById("twinsStage");
  if (twinsStage) {
    const stepEls = Array.from(document.querySelectorAll(".twins-step"));
    const dot = document.getElementById("twinsDot");
    const conn = document.getElementById("twinsConnText");
    const cd = document.getElementById("twinsCountdown");
    const lbl = document.getElementById("twinsStatusLabel");
    const av2 = document.getElementById("twAv2");
    const av3 = document.getElementById("twAv3");
    const msg1 = document.getElementById("twMsg1");
    const msg2 = document.getElementById("twMsg2");
    const progFill = document.getElementById("twProgress");
    const drift = document.getElementById("twDrift");
    const replayBtn = document.getElementById("twinsReplay");
    const twPrev = document.getElementById("twinsPrev");
    const twNext = document.getElementById("twinsNext");
    const twPlayBtn = document.getElementById("twinsPlayToggle");

    const frames = [
      { conn: "Host room live", dot: "is-pending", cd: "1", synced: false, label: "Room created by host", av2: false, av3: false, m1: false, m2: false, p: 10, drift: "Drift: --" },
      { conn: "Joining room...", dot: "is-pending", cd: "2", synced: false, label: "Meera & Aarav joined", av2: true, av3: true, m1: false, m2: false, p: 24, drift: "Drift: --" },
      { conn: "Checking Ready", dot: "is-pending", cd: "3", synced: false, label: "All participants Ready", av2: true, av3: true, m1: true, m2: false, p: 38, drift: "Drift: 48 ms" },
      { conn: "Aligning NTP clock", dot: "is-pending", cd: "4", synced: false, label: "Offset locked (5 samples)", av2: true, av3: true, m1: true, m2: true, p: 52, drift: "Drift: 18 ms" },
      { conn: "Countdown started", dot: "is-connected", cd: "5s", synced: false, label: "Starting together in 5s", av2: true, av3: true, m1: true, m2: true, p: 66, drift: "Drift: 12 ms" },
      { conn: "Playing in sync", dot: "is-connected", cd: "OK", synced: true, label: "Everyone synced (<40 ms)", av2: true, av3: true, m1: true, m2: true, p: 100, drift: "Drift: 11 ms" }
    ];
    let timers = [];
    let twIdx = 0;
    let twPlaying = false;
    const syncTwPlayIcon = () => {
      if (!twPlayBtn) return;
      twPlayBtn.setAttribute("aria-pressed", String(!twPlaying));
      twPlayBtn.setAttribute("aria-label", twPlaying ? "Pause sequence" : "Play sequence");
      twPlayBtn.innerHTML = twPlaying
        ? '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1.2"/><rect x="14" y="5" width="4" height="14" rx="1.2"/></svg>'
        : '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 4.8v14.4a1 1 0 0 0 1.5.86l11.6-7.2a1 1 0 0 0 0-1.72L8.5 3.94A1 1 0 0 0 7 4.8z"/></svg>';
    };
    const clearTw = () => { timers.forEach(clearTimeout); timers = []; twPlaying = false; syncTwPlayIcon(); };
    const renderFrame = (i) => {
      twIdx = ((i % frames.length) + frames.length) % frames.length;
      const f = frames[twIdx];
      if (conn) conn.textContent = f.conn;
      if (dot) { dot.className = "status-dot " + f.dot; }
      if (cd) { cd.textContent = f.cd; cd.classList.toggle("is-synced", f.synced); }
      if (lbl) lbl.textContent = f.label;
      if (av2) av2.classList.toggle("is-on", f.av2);
      if (av3) av3.classList.toggle("is-on", f.av3);
      if (msg1) msg1.classList.toggle("is-on", f.m1);
      if (msg2) msg2.classList.toggle("is-on", f.m2);
      if (progFill) progFill.style.width = f.p + "%";
      if (drift) drift.textContent = f.drift;
      stepEls.forEach((s, idx) => {
        s.classList.toggle("is-active", idx === twIdx);
        s.classList.toggle("is-done", idx < twIdx);
      });
    };
    const playSequence = (isManual, startIdx) => {
      clearTw();
      if (reduced && !isManual) { renderFrame(5); return; }
      const from = typeof startIdx === "number" ? startIdx : 0;
      renderFrame(from);
      if (from >= frames.length - 1) { syncTwPlayIcon(); return; }
      twPlaying = true;
      syncTwPlayIcon();
      const stepMs = isManual ? 900 : 1150;
      for (let i = from + 1; i < frames.length; i++) {
        timers.push(setTimeout(() => {
          renderFrame(i);
          if (i === frames.length - 1) { twPlaying = false; syncTwPlayIcon(); }
        }, (i - from) * stepMs));
      }
    };
    if (replayBtn) replayBtn.addEventListener("click", () => { track("twins_action", { act: "replay" }); playSequence(true, 0); });
    if (twPrev) twPrev.addEventListener("click", () => { clearTw(); renderFrame(twIdx - 1); track("twins_action", { act: "prev", step: twIdx + 1 }); });
    if (twNext) twNext.addEventListener("click", () => { clearTw(); renderFrame(twIdx + 1); track("twins_action", { act: "next", step: twIdx + 1 }); });
    if (twPlayBtn) twPlayBtn.addEventListener("click", () => {
      if (twPlaying) { clearTw(); track("twins_action", { act: "pause" }); }
      else { track("twins_action", { act: "play" }); playSequence(true, twIdx >= frames.length - 1 ? 0 : twIdx); }
    });
    stepEls.forEach((s, i) => s.addEventListener("click", () => { clearTw(); renderFrame(i); track("twins_action", { act: "step", step: i + 1 }); }));
    if ("IntersectionObserver" in window && !reduced) {
      const twObs = new IntersectionObserver((entries, obs) => {
        if (entries.some((e) => e.isIntersecting)) { playSequence(false, 0); obs.disconnect(); }
      }, { threshold: 0.25 });
      twObs.observe(twinsStage);
    } else {
      renderFrame(5);
      syncTwPlayIcon();
    }
  }

  /* ------------------------------------------------------------------
     7. Screens Gallery (Live v1.8.1 vs Design Mockups Toggle + Auto-Slide)
     ------------------------------------------------------------------ */
  const srcBtns = document.querySelectorAll("[data-gallery-src]");
  const galBtns = document.querySelectorAll("[data-shot-filter]");
  const shotCards = Array.from(document.querySelectorAll("[data-shot-cat]"));
  const shotsRail = document.getElementById("shotsRail");
  const shotsPrev = document.getElementById("shotsPrev");
  const shotsNext = document.getElementById("shotsNext");
  const shotsToggle = document.getElementById("shotsToggle");
  let activeSource = "live";
  let activeShotCat = "all";
  let shotsAuto = !reduced;
  let shotsHover = false;

  const syncGallery = () => {
    shotCards.forEach((c) => {
      const okSrc = c.getAttribute("data-shot-src") === activeSource;
      const okCat = activeShotCat === "all" || c.getAttribute("data-shot-cat") === activeShotCat;
      c.hidden = !(okSrc && okCat);
    });
    if (shotsRail) shotsRail.scrollTo({ left: 0, behavior: reduced ? "auto" : "smooth" });
  };
  srcBtns.forEach((b) => b.addEventListener("click", () => {
    activeSource = b.getAttribute("data-gallery-src") || "mockups";
    srcBtns.forEach((x) => x.classList.toggle("active", x === b));
    syncGallery();
  }));
  galBtns.forEach((b) => b.addEventListener("click", () => {
    activeShotCat = b.getAttribute("data-shot-filter") || "all";
    galBtns.forEach((x) => x.classList.toggle("active", x === b));
    syncGallery();
  }));

  const updateShotsIcon = () => {
    if (!shotsToggle) return;
    shotsToggle.setAttribute("aria-pressed", String(!shotsAuto));
    shotsToggle.setAttribute("aria-label", shotsAuto ? "Pause auto-slide" : "Resume auto-slide");
    shotsToggle.innerHTML = shotsAuto
      ? '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1.2"/><rect x="14" y="5" width="4" height="14" rx="1.2"/></svg>'
      : '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 4.8v14.4a1 1 0 0 0 1.5.86l11.6-7.2a1 1 0 0 0 0-1.72L8.5 3.94A1 1 0 0 0 7 4.8z"/></svg>';
  };
  const stepShots = (dir) => {
    if (!shotsRail) return;
    const firstVis = shotCards.find((c) => !c.hidden);
    const step = firstVis ? firstVis.getBoundingClientRect().width + 16 : 260;
    const maxScroll = Math.max(0, shotsRail.scrollWidth - shotsRail.clientWidth);
    if (maxScroll < 8) return;
    let next = shotsRail.scrollLeft + dir * step;
    if (dir > 0 && shotsRail.scrollLeft >= maxScroll - 8) next = 0;
    if (dir < 0 && shotsRail.scrollLeft <= 8) next = maxScroll;
    shotsRail.scrollTo({ left: next, behavior: reduced ? "auto" : "smooth" });
  };
  if (shotsPrev) shotsPrev.addEventListener("click", () => stepShots(-1));
  if (shotsNext) shotsNext.addEventListener("click", () => stepShots(1));
  if (shotsToggle) {
    updateShotsIcon();
    shotsToggle.addEventListener("click", () => { shotsAuto = !shotsAuto; updateShotsIcon(); });
  }
  if (shotsRail) {
    shotsRail.addEventListener("mouseenter", () => { shotsHover = true; });
    shotsRail.addEventListener("mouseleave", () => { shotsHover = false; });
    shotsRail.addEventListener("pointerdown", () => { shotsHover = true; });
    shotsRail.addEventListener("pointerup", () => { setTimeout(() => { shotsHover = false; }, 1200); });
    if (!reduced) setInterval(() => { if (shotsAuto && !shotsHover && !document.hidden) stepShots(1); }, 3800);
  }

  /* ------------------------------------------------------------------
     8. Lightbox Preview Modal (Gallery + Interactive View Map)
     ------------------------------------------------------------------ */
  const lightbox = document.getElementById("lightbox");
  const lightboxImg = document.getElementById("lightboxImg");
  const lightboxCap = document.getElementById("lightboxCap");
  const lightboxTitle = document.getElementById("lightboxTitle");
  const lightboxSub = document.getElementById("lightboxSub");
  const lightboxClose = document.getElementById("lightboxClose");

  const openLightbox = (src, alt, title, sub) => {
    if (!lightbox || !lightboxImg) return;
    lightboxImg.src = src;
    lightboxImg.alt = alt || title || "AUNIX preview";
    if (lightboxCap && lightboxTitle && lightboxSub) {
      lightboxTitle.textContent = title || "";
      lightboxSub.textContent = sub || "";
      lightboxCap.hidden = !title;
    }
    lightbox.hidden = false;
    document.body.style.overflow = "hidden";
  };
  const closeLightbox = () => {
    if (!lightbox) return;
    lightbox.hidden = true;
    if (!document.body.classList.contains("menu-open")) document.body.style.overflow = "";
  };
  if (lightbox) {
    shotCards.forEach((c) => c.addEventListener("click", () => {
      const img = c.querySelector("img"), st = c.querySelector("strong"), sp = c.querySelector(".shot-cap span");
      const fullSrc = c.getAttribute("data-full-src");
      if (img) openLightbox(fullSrc || img.currentSrc || img.src, img.alt, st && st.textContent, sp && sp.textContent);
    }));
    document.querySelectorAll("[data-map-src]").forEach((node) => node.addEventListener("click", () => {
      openLightbox(node.getAttribute("data-map-src"), node.getAttribute("data-map-title"), node.getAttribute("data-map-title"), node.getAttribute("data-map-sub"));
    }));
    lightbox.addEventListener("click", (e) => {
      if (e.target === lightbox || e.target === lightboxClose || e.target.closest("#lightboxClose")) closeLightbox();
    });
    document.addEventListener("keydown", (e) => { if (e.key === "Escape" && !lightbox.hidden) closeLightbox(); });
  }

  // Auto-open collapsible View Map whenever navigating to #view-map
  const viewMapDetails = document.getElementById("viewMapDetails");
  const openMapIfHash = () => {
    if (viewMapDetails && (location.hash === "#view-map" || location.hash === "#viewMapDetails")) {
      viewMapDetails.open = true;
    }
  };
  openMapIfHash();
  window.addEventListener("hashchange", openMapIfHash);
  document.querySelectorAll('a[href$="#view-map"]').forEach((a) => {
    a.addEventListener("click", () => { if (viewMapDetails) viewMapDetails.open = true; });
  });

  /* ------------------------------------------------------------------
     9. Copy-to-Check SVG Morph (with Honest Failure Feedback), Download Ack & ABI Helper
     ------------------------------------------------------------------ */
  document.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("[data-copy]");
    if (!btn) return;
    const val = btn.getAttribute("data-copy") || "";
    const label = btn.querySelector("span");
    const orig = label ? label.textContent : btn.textContent;
    let ok = false;
    try {
      if (navigator.clipboard && navigator.clipboard.writeText) {
        await navigator.clipboard.writeText(val);
        ok = true;
      }
    } catch (e) {}
    if (!ok) {
      try {
        const ta = document.createElement("textarea");
        ta.value = val; ta.style.position = "fixed"; ta.style.opacity = "0";
        document.body.appendChild(ta); ta.select();
        ok = Boolean(document.execCommand && document.execCommand("copy"));
        ta.remove();
      } catch (e) { ok = false; }
    }
    btn.classList.toggle("is-copied", ok);
    btn.classList.toggle("is-copy-fail", !ok);
    const feedback = ok ? "Copied" : "Copy failed";
    if (label) label.textContent = feedback; else btn.textContent = feedback;
    announce(ok ? "Copied to clipboard." : "Could not copy automatically. Please expand and select the full text manually.");
    setTimeout(() => {
      btn.classList.remove("is-copied", "is-copy-fail");
      if (label) label.textContent = orig; else btn.textContent = orig;
    }, ok ? 1800 : 2800);
  });

  document.querySelectorAll("[data-dl-btn]").forEach((a) => {
    a.addEventListener("click", () => {
      track("download_click", { url: a.getAttribute("href") || "" });
      a.classList.add("is-done");
      const sp = a.querySelector("span");
      const orig = sp ? sp.textContent : "";
      if (sp) sp.textContent = "Starting download...";
      setTimeout(() => {
        a.classList.remove("is-done");
        if (sp) sp.textContent = orig;
      }, 2400);
    });
  });

  const abiNotes = {
    "arm64-v8a": ["Most 64-bit ARM phones built in recent years use ", "arm64-v8a", " for a much smaller download. Check Settings \u2192 About if unsure, or choose Universal."],
    "universal": ["", "Universal", " includes all 4 Android CPU architectures in one file \u2014 best if you are unsure of your device ABI or sharing across phones."],
    "armeabi-v7a": ["Older 32-bit ARM phones use ", "armeabi-v7a", ". Expanded inside Other CPU builds below."],
    "x86_64": ["Chromebooks and most Android emulators use ", "x86_64", " (or x86 for 32-bit emulators). Expanded inside Other CPU builds below."]
  };
  const abiPicks = document.querySelectorAll("[data-abi-pick]");
  const abiAdvice = document.getElementById("abiAdvice");
  const otherAbis = document.getElementById("otherAbis");
  abiPicks.forEach((btn) => btn.addEventListener("click", () => {
    const key = btn.getAttribute("data-abi-pick") || "arm64-v8a";
    track("abi_select", { abi: key });
    abiPicks.forEach((x) => x.classList.toggle("active", x === btn));
    if (abiAdvice && abiNotes[key]) {
      const [pre, hi, post] = abiNotes[key];
      abiAdvice.textContent = "";
      if (pre) abiAdvice.appendChild(document.createTextNode(pre));
      const st = document.createElement("strong");
      st.textContent = hi;
      abiAdvice.appendChild(st);
      if (post) abiAdvice.appendChild(document.createTextNode(post));
    }
    document.querySelectorAll("[data-abi-card]").forEach((c) => c.classList.toggle("is-highlighted", c.getAttribute("data-abi-card") === key));
    document.querySelectorAll("[data-abi-row]").forEach((r) => r.classList.toggle("is-highlighted", r.getAttribute("data-abi-row") === key));
    if ((key === "armeabi-v7a" || key === "x86_64") && otherAbis) otherAbis.open = true;
  }));

  /* ------------------------------------------------------------------
     10. Live version.json Hydration + Release Notes + GitHub History
     ------------------------------------------------------------------ */
  const fmtMb = (b) => (Number(b || 0) / (1024 * 1024)).toFixed(1) + " MB";
  const shortSha = (s) => (s && s.length > 16) ? s.slice(0, 8) + "\u2026" + s.slice(-6) : s;
  const fmtDate = (iso) => {
    const d = new Date(iso);
    if (isNaN(d.getTime())) return "";
    return d.toLocaleDateString("en-GB", { day: "2-digit", month: "short", year: "numeric" });
  };
  const notesListEl = document.getElementById("releaseNotesList");
  const verNoteEl = document.getElementById("versionFetchNote");
  const safeHttps = (u) => typeof u === "string" && /^https:\/\/github\.com\//.test(u);

  if (document.querySelector("[data-ver-label]") && window.fetch) {
    fetch("./version.json", { cache: "no-cache" })
      .then((r) => {
        if (!r.ok) throw new Error("HTTP " + r.status);
        return r.text();
      })
      .then((txt) => {
        const m = JSON.parse(txt.replace(/^\uFEFF/, ""));
        if (!m || !m.versionName) return;
        document.querySelectorAll("[data-ver-label]").forEach((el) => { el.textContent = "v" + m.versionName; });
        document.querySelectorAll("[data-ver-code]").forEach((el) => { el.textContent = "Build " + m.versionCode; });
        if (m.publishedAt) {
          const pretty = fmtDate(m.publishedAt);
          if (pretty) document.querySelectorAll("[data-ver-date]").forEach((el) => { el.textContent = pretty; });
        }
        if (safeHttps(m.releasePageUrl)) document.querySelectorAll("[data-release-url]").forEach((el) => { el.href = m.releasePageUrl; });
        if (notesListEl && Array.isArray(m.notes) && m.notes.length) {
          notesListEl.textContent = "";
          m.notes.forEach((line) => {
            const li = document.createElement("li");
            const ns = "http://www.w3.org/2000/svg";
            const svg = document.createElementNS(ns, "svg");
            svg.setAttribute("viewBox", "0 0 24 24");
            svg.setAttribute("fill", "none");
            svg.setAttribute("stroke", "currentColor");
            svg.setAttribute("stroke-width", "2.2");
            svg.setAttribute("stroke-linecap", "round");
            svg.setAttribute("stroke-linejoin", "round");
            const p = document.createElementNS(ns, "path");
            p.setAttribute("d", "m5 12 4.5 4.5L19 7");
            svg.appendChild(p);
            const sp = document.createElement("span");
            sp.textContent = String(line);
            li.appendChild(svg);
            li.appendChild(sp);
            notesListEl.appendChild(li);
          });
        }
        const abis = m.abiUrls || {};
        const bind = (abi, pref) => {
          const d = abis[abi]; if (!d) return;
          document.querySelectorAll("[data-" + pref + "-size]").forEach((el) => { el.textContent = fmtMb(d.sizeBytes); });
          if (safeHttps(d.url)) document.querySelectorAll("[data-" + pref + "-url]").forEach((el) => { el.href = d.url; });
          document.querySelectorAll("[data-" + pref + "-sha]").forEach((el) => { el.textContent = d.sha256; });
          document.querySelectorAll("[data-" + pref + "-sha-short]").forEach((el) => { el.textContent = shortSha(d.sha256); });
          document.querySelectorAll("[data-" + pref + "-sha-copy]").forEach((el) => { el.setAttribute("data-copy", d.sha256); });
        };
        bind("arm64-v8a", "arm");
        bind("armeabi-v7a", "v7a");
        bind("x86_64", "x64");
        bind("x86", "x86");
        if (m.apkUrl && safeHttps(m.apkUrl)) {
          document.querySelectorAll("[data-univ-size]").forEach((el) => { el.textContent = fmtMb(m.sizeBytes); });
          document.querySelectorAll("[data-univ-url]").forEach((el) => { el.href = m.apkUrl; });
          document.querySelectorAll("[data-univ-sha]").forEach((el) => { el.textContent = m.sha256; });
          document.querySelectorAll("[data-univ-sha-copy]").forEach((el) => { el.setAttribute("data-copy", m.sha256); });
        }
      })
      .catch(() => {
        if (verNoteEl) verNoteEl.hidden = false;
      });
  }

  const liveRelEl = document.getElementById("liveReleasesInfo");
  const relHistEl = document.getElementById("releaseHistoryList");
  const relHistStatus = document.getElementById("relHistoryStatus");
  if ((liveRelEl || relHistEl) && window.fetch) {
    fetch("https://api.github.com/repos/yuan-desu-ultea/Y-Play/releases?per_page=100")
      .then((r) => (r.ok ? r.json() : null))
      .then((list) => {
        if (!Array.isArray(list) || !list.length) return;
        if (liveRelEl) {
          let total = 0;
          list.forEach((rel) => { (rel.assets || []).forEach((a) => { total += Number(a.download_count || 0); }); });
          liveRelEl.textContent = list.length + " GitHub releases \u00b7 " + total.toLocaleString() + " asset downloads (live)";
        }
        if (relHistEl) {
          const recent = list.filter((x) => !x.draft).slice(0, 8);
          if (recent.length) {
            relHistEl.textContent = "";
            recent.forEach((rel) => {
              const row = document.createElement("div");
              row.className = "rel-row";
              const tag = document.createElement("span");
              tag.className = "rel-tag";
              tag.textContent = rel.tag_name || "";
              const dt = document.createElement("span");
              dt.className = "rel-date";
              dt.textContent = (rel.published_at || "").slice(0, 10);
              const title = document.createElement("span");
              title.className = "rel-title";
              title.textContent = rel.name || rel.tag_name || "";
              const a = document.createElement("a");
              a.className = "rel-link";
              a.textContent = "Release \u2192";
              a.href = safeHttps(rel.html_url) ? rel.html_url : "https://github.com/yuan-desu-ultea/Y-Play/releases";
              row.append(tag, dt, title, a);
              relHistEl.appendChild(row);
            });
            if (relHistStatus) {
              relHistStatus.textContent = "Synced live from GitHub Releases API (" + list.length + " releases). ";
              const allLink = document.createElement("a");
              allLink.href = "https://github.com/yuan-desu-ultea/Y-Play/releases";
              allLink.style.color = "var(--accent-text)";
              allLink.textContent = "View all releases \u2192";
              relHistStatus.appendChild(allLink);
            }
          }
        }
      })
      .catch(() => {});
  }

  /* ------------------------------------------------------------------
     11. FAQ Search, Category Filter, Quick Chips, Safe Highlight & ?q=
     ------------------------------------------------------------------ */
  const faqInput = document.getElementById("faqSearch");
  const faqClear = document.getElementById("faqClear");
  const faqGroups = document.querySelectorAll(".faq-group");
  const faqCount = document.getElementById("faqCount");
  const faqEmpty = document.getElementById("faqEmpty");
  const faqPills = document.querySelectorAll("[data-faq-cat]");
  const faqChips = document.querySelectorAll("[data-faq-chip]");

  const origTitles = new Map();
  document.querySelectorAll(".faq-group .faq-item summary > span:first-child").forEach((sp) => origTitles.set(sp, sp.textContent || ""));
  function highlightSpan(sp, q) {
    const raw = origTitles.get(sp) || sp.textContent || "";
    if (!q) { sp.textContent = raw; return; }
    const idx = raw.toLowerCase().indexOf(q);
    if (idx < 0) { sp.textContent = raw; return; }
    sp.textContent = "";
    if (idx > 0) sp.appendChild(document.createTextNode(raw.slice(0, idx)));
    const mk = document.createElement("mark");
    mk.className = "faq-mark";
    mk.textContent = raw.slice(idx, idx + q.length);
    sp.appendChild(mk);
    if (idx + q.length < raw.length) sp.appendChild(document.createTextNode(raw.slice(idx + q.length)));
  }

  let activeFaqCat = "all";
  function applyFaq() {
    if (!faqGroups.length) return;
    const q = (faqInput ? faqInput.value : "").trim().toLowerCase();
    if (faqClear) faqClear.classList.toggle("show", q.length > 0);
    let visible = 0;
    faqGroups.forEach((group) => {
      const cat = group.getAttribute("data-group");
      let gv = 0;
      group.querySelectorAll(".faq-item").forEach((item) => {
        const show = (activeFaqCat === "all" || cat === activeFaqCat) && (!q || (item.textContent || "").toLowerCase().includes(q));
        item.hidden = !show;
        const ts = item.querySelector("summary > span:first-child");
        if (ts) highlightSpan(ts, show ? q : "");
        if (show) { gv++; visible++; if (q) item.open = true; }
      });
      group.hidden = gv === 0;
    });
    if (faqCount) faqCount.textContent = (q || activeFaqCat !== "all") ? visible + (visible === 1 ? " match" : " matches") : visible + " answers";
    if (faqEmpty) faqEmpty.hidden = visible > 0;
  }
  if (faqInput) {
    const uq = new URLSearchParams(location.search).get("q");
    if (uq) faqInput.value = uq;
    let faqTrackTimer = null;
    faqInput.addEventListener("input", () => {
      applyFaq();
      clearTimeout(faqTrackTimer);
      const val = faqInput.value.trim();
      if (val.length >= 2) faqTrackTimer = setTimeout(() => track("faq_search", { q: val.slice(0, 40) }), 500);
    });
    faqInput.addEventListener("keydown", (e) => { if (e.key === "Escape" && faqInput.value) { faqInput.value = ""; applyFaq(); } });
    document.addEventListener("keydown", (e) => {
      if (e.key === "/" && document.activeElement !== faqInput && !e.ctrlKey && !e.metaKey && !e.altKey) {
        const tag = (document.activeElement && document.activeElement.tagName) || "";
        if (tag !== "INPUT" && tag !== "TEXTAREA") { e.preventDefault(); faqInput.focus(); }
      }
    });
  }
  if (faqClear && faqInput) faqClear.addEventListener("click", () => { faqInput.value = ""; applyFaq(); faqInput.focus(); });
  faqChips.forEach((chip) => chip.addEventListener("click", () => {
    if (!faqInput) return;
    faqInput.value = chip.getAttribute("data-faq-chip") || "";
    activeFaqCat = "all";
    faqPills.forEach((p) => p.classList.toggle("active", p.getAttribute("data-faq-cat") === "all"));
    applyFaq(); faqInput.focus();
  }));
  faqPills.forEach((pill) => pill.addEventListener("click", () => {
    activeFaqCat = pill.getAttribute("data-faq-cat") || "all";
    faqPills.forEach((p) => p.classList.toggle("active", p === pill));
    applyFaq();
  }));
  const resetBtn = document.getElementById("faqReset");
  if (resetBtn && faqInput) resetBtn.addEventListener("click", () => {
    faqInput.value = ""; activeFaqCat = "all";
    faqPills.forEach((p) => p.classList.toggle("active", p.getAttribute("data-faq-cat") === "all"));
    applyFaq(); faqInput.focus();
  });
  if (location.hash) {
    const tgt = document.getElementById(location.hash.slice(1));
    if (tgt && tgt.tagName === "DETAILS") { tgt.open = true; setTimeout(() => tgt.scrollIntoView({ behavior: reduced ? "auto" : "smooth", block: "center" }), 60); }
    else if (tgt && tgt.classList.contains("faq-body")) { const d = tgt.closest("details"); if (d) { d.open = true; setTimeout(() => d.scrollIntoView({ behavior: reduced ? "auto" : "smooth", block: "center" }), 60); } }
  }
  applyFaq();

  /* ------------------------------------------------------------------
     12. Grouped Scroll-Triggered Reveals (Trigger Once)
     ------------------------------------------------------------------ */
  const reveals = document.querySelectorAll(".reveal");
  if (reveals.length) {
    if (reduced || !("IntersectionObserver" in window)) {
      reveals.forEach((el) => el.classList.add("is-visible"));
    } else {
      const vh = window.innerHeight || 900;
      reveals.forEach((el) => {
        if (el.getBoundingClientRect().top < vh * 0.94) el.classList.add("is-visible");
      });
      const rObs = new IntersectionObserver((entries, obs) => {
        entries.forEach((en) => {
          if (en.isIntersecting) { en.target.classList.add("is-visible"); obs.unobserve(en.target); }
        });
      }, { threshold: 0.08, rootMargin: "0px 0px -30px 0px" });
      reveals.forEach((el) => { if (!el.classList.contains("is-visible")) rObs.observe(el); });
      window.addEventListener("hashchange", () => {
        reveals.forEach((el) => {
          if (el.getBoundingClientRect().top < (window.innerHeight || 900) * 1.1) {
            el.classList.add("is-visible");
            rObs.unobserve(el);
          }
        });
      });
    }
  }
  /* ------------------------------------------------------------------
     13. App Feedback & Review Builder
     ------------------------------------------------------------------ */
  const fbCatBtns = document.querySelectorAll("[data-fb-cat]");
  const fbDevice = document.getElementById("fbDevice");
  const fbMessage = document.getElementById("fbMessage");
  const fbSubmit = document.getElementById("fbSubmitBtn");
  const fbCopy = document.getElementById("fbCopyBtn");
  const fbStatus = document.getElementById("fbStatus");
  if (fbSubmit && fbDevice && fbMessage) {
    let fbCat = "Review";
    const buildFeedbackText = () => {
      const ver = (document.querySelector("[data-ver-label]") || {}).textContent || "v1.8.1-Stable";
      const dev = fbDevice.value.trim() || "Not specified";
      const msg = fbMessage.value.trim() || "(Write your feedback here)";
      return `Category: ${fbCat}\nApp Version: ${ver}\nDevice / Android: ${dev}\n\nFeedback:\n${msg}`;
    };
    const updateFbHref = () => {
      const ver = (document.querySelector("[data-ver-label]") || {}).textContent || "v1.8.1-Stable";
      const title = encodeURIComponent(`[${fbCat}] AUNIX ${ver}`);
      const body = encodeURIComponent(buildFeedbackText());
      fbSubmit.href = `https://github.com/yuan-desu-ultea/Y-Play/issues/new?title=${title}&body=${body}`;
    };
    fbCatBtns.forEach((b) => {
      b.addEventListener("click", () => {
        fbCat = b.getAttribute("data-fb-cat") || "Review";
        fbCatBtns.forEach((x) => x.classList.toggle("active", x === b));
        updateFbHref();
      });
    });
    fbDevice.addEventListener("input", updateFbHref);
    fbMessage.addEventListener("input", updateFbHref);
    updateFbHref();
    if (fbCopy) {
      fbCopy.addEventListener("click", async () => {
        try {
          await navigator.clipboard.writeText(buildFeedbackText());
          if (fbStatus) fbStatus.textContent = "Feedback copied to clipboard.";
        } catch {
          if (fbStatus) fbStatus.textContent = "Use Submit Feedback on GitHub.";
        }
        setTimeout(() => { if (fbStatus) fbStatus.textContent = ""; }, 2200);
      });
    }
  }
})();
