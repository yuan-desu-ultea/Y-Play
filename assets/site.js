/* AUNIX Editorial Experience Engine (?v=20261230a)
   Calm OpenAI-inspired editorial UX + purposeful motion:
   - View Transitions radial Dark / Light theme wipe (tap-origin circle + spring icon)
   - Desktop-only restrained magnetic CTAs + virtual keyboard suppression
   - Clean 860px drawer with focus trap & scroll-spy
   - Interactive 5-space showcase (crossfade + keyboard nav)
   - Layered multi-select Gallery & FAQ filters
   - Lightbox modal (swipe, keyboard arrows, focus trap)
   - Live version.json & GitHub Releases hydration (index.html + releases.html)
   - Real-time feedback validation + Hold-to-Clear */
(function () {
  "use strict";

  const root = document.documentElement;
  const motionMQ = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)");
  const isReduced = () => Boolean(motionMQ && motionMQ.matches);
  const anyFineMQ = window.matchMedia && window.matchMedia("(any-pointer: fine)");
  const hasAnyFinePointer = () => Boolean(anyFineMQ && anyFineMQ.matches);
  const hasCssScrollTimeline = Boolean(window.CSS && CSS.supports && CSS.supports("animation-timeline", "scroll()"));
  const dnt = navigator.doNotTrack === "1" || window.doNotTrack === "1";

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
     1. Animated Dark / Light Theme Switcher (Radial Wipe + Spring Morph)
     ------------------------------------------------------------------ */
  const THEMES = ["dark", "light"];
  const THEME_COLORS = { dark: "#000000", light: "#ffffff" };
  const metaTheme = document.querySelector('meta[name="theme-color"]');
  const themeBtn = document.getElementById("themeToggle");
  const themeTiles = document.querySelectorAll("[data-set-theme]");
  let initialTheme = "dark";
  try {
    const saved = localStorage.getItem("yplay_site_theme");
    if (THEMES.includes(saved)) initialTheme = saved;
    else if (saved === "mono") { initialTheme = "dark"; localStorage.setItem("yplay_site_theme", "dark"); }
    else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches) initialTheme = "light";
  } catch (e) {}

  function commitTheme(next) {
    if (!THEMES.includes(next)) next = "dark";
    root.setAttribute("data-theme", next);
    if (metaTheme) metaTheme.setAttribute("content", THEME_COLORS[next] || "#000000");
    try { localStorage.setItem("yplay_site_theme", next); } catch (e) {}
    themeTiles.forEach((t) => {
      const cur = t.getAttribute("data-set-theme") === next;
      t.classList.toggle("is-current", cur);
      t.setAttribute("aria-pressed", String(cur));
    });
    if (themeBtn) {
      const label = next === "dark" ? "Dark" : "Light";
      const nxt = next === "dark" ? "light" : "dark";
      themeBtn.setAttribute("aria-label", "Theme: " + label + " — switch to " + nxt);
      themeBtn.setAttribute("title", "Theme: " + label + " (click for " + nxt + ")");
    }
  }

  function spawnRing(x, y) {
    const ring = document.createElement("div");
    ring.className = "theme-wave-ring";
    ring.style.left = x + "px";
    ring.style.top = y + "px";
    document.body.appendChild(ring);
    setTimeout(() => ring.remove(), 660);
  }

  function applyTheme(next, originEl) {
    if (!THEMES.includes(next)) return;
    if (root.getAttribute("data-theme") === next) return;

    const rect = originEl ? originEl.getBoundingClientRect() : { left: window.innerWidth - 60, top: 32, width: 0, height: 0 };
    const x = Math.round(rect.left + rect.width / 2);
    const y = Math.round(rect.top + rect.height / 2);
    const maxR = Math.ceil(Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y))) + 12;
    root.style.setProperty("--vt-x", x + "px");
    root.style.setProperty("--vt-y", y + "px");
    root.style.setProperty("--vt-r", maxR + "px");

    if (themeBtn) {
      themeBtn.classList.remove("is-theme-pulsing");
      void themeBtn.offsetWidth;
      themeBtn.classList.add("is-theme-pulsing");
    }

    spawnRing(x, y);

    if (document.startViewTransition) {
      try {
        document.startViewTransition(() => commitTheme(next));
        return;
      } catch (e) {}
    }

    // Smooth radial overlay fallback when View Transitions API is unavailable
    const wave = document.createElement("div");
    wave.className = "theme-wave-fallback";
    wave.style.background = THEME_COLORS[next];
    document.body.appendChild(wave);
    setTimeout(() => commitTheme(next), 280);
    setTimeout(() => wave.remove(), 680);
  }

  if (themeBtn) {
    themeBtn.innerHTML =
      '<span class="theme-morph" aria-hidden="true">' +
        '<svg class="ico-sun" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"/></svg>' +
        '<svg class="ico-moon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>' +
      "</span>";
    themeBtn.addEventListener("click", () => {
      const cur = root.getAttribute("data-theme") || "dark";
      applyTheme(cur === "dark" ? "light" : "dark", themeBtn);
    });
  }
  themeTiles.forEach((btn) => btn.addEventListener("click", () => applyTheme(btn.getAttribute("data-set-theme"), btn)));
  commitTheme(initialTheme);

  /* ------------------------------------------------------------------
     2. Liquid Glass Critically-Damped Spring Physics (SKILL.md + glass-pill.html)
        - Press/Hover grow: k=600, d=49 (critically damped, zero bounce)
        - Nav slide:        k=320, d=36
        - Pull/Lean/Stretch: k=230, d=21 with 20*tanh(v/60)
     ------------------------------------------------------------------ */
  const springStep = (a, to, k, d, h) => {
    a.s += ((to - a.v) * k - a.s * d) * h;
    a.v += a.s * h;
  };
  const springSettled = (a, to, eps = 0.001) => Math.abs(a.v - to) < eps && Math.abs(a.s) < eps;

  // Bind critically-damped hover + press rubber lean/stretch/glow to buttons
  function bindLiquidButton(el, growAmount, maxShiftX, maxShiftY) {
    const Q = { v: 0, s: 0 };
    const U = { v: 0, s: 0 };
    const V = { v: 0, s: 0 };
    let hovered = false, pressed = false, bx = 0, by = 0;
    let raf = 0, last = 0;

    const tick = (now) => {
      const dt = Math.min(0.032, Math.max(0.001, (now - last) / 1000));
      last = now;
      const toQ = pressed ? 1 : (hovered ? 0.86 : 0);
      const toU = (pressed || hovered) ? bx : 0;
      const toV = (pressed || hovered) ? by : 0;
      for (let i = 0; i < 4; i++) {
        const h = dt / 4;
        springStep(Q, toQ, 600, 49, h);
        springStep(U, toU, 230, 21, h);
        springStep(V, toV, 230, 21, h);
      }
      const q = Math.max(0, Q.v);
      const kx = Math.tanh(U.v / 70);
      const ky = Math.tanh(V.v / 45);
      const sx = 1 + q * growAmount + Math.abs(kx) * 0.055 - Math.abs(ky) * 0.025;
      const sy = 1 + q * (growAmount * 0.92) + Math.abs(ky) * 0.055 - Math.abs(kx) * 0.025;
      const tx = kx * maxShiftX;
      const ty = ky * maxShiftY;
      el.style.transform = q < 0.001 && Math.abs(tx) < 0.05 && Math.abs(ty) < 0.05
        ? ""
        : "translate3d(" + tx.toFixed(2) + "px," + ty.toFixed(2) + "px,0) scale(" + sx.toFixed(4) + "," + sy.toFixed(4) + ")";
      el.style.setProperty("--lg-q", Math.min(1, q).toFixed(3));
      if (springSettled(Q, toQ) && springSettled(U, toU, 0.05) && springSettled(V, toV, 0.05)) {
        raf = 0;
        if (toQ === 0) el.style.transform = "";
        return;
      }
      raf = requestAnimationFrame(tick);
    };
    const wake = () => {
      if (!raf) { last = performance.now(); raf = requestAnimationFrame(tick); }
    };
    const trackPoint = (e) => {
      const r = el.getBoundingClientRect();
      const lx = e.clientX - r.left;
      const ly = e.clientY - r.top;
      bx = Math.max(-r.width * 0.6, Math.min(r.width * 0.6, lx - r.width / 2));
      by = Math.max(-r.height * 0.6, Math.min(r.height * 0.6, ly - r.height / 2));
      el.style.setProperty("--lg-x", lx.toFixed(1) + "px");
      el.style.setProperty("--lg-y", ly.toFixed(1) + "px");
    };

    el.classList.add("lg-active");
    el.addEventListener("pointerenter", (e) => {
      if (e.pointerType && e.pointerType !== "mouse") return;
      if (!hasAnyFinePointer()) return;
      hovered = true; trackPoint(e); wake();
    });
    el.addEventListener("pointermove", (e) => {
      if (e.pointerType && e.pointerType !== "mouse") return;
      if (!hasAnyFinePointer() || (!hovered && !pressed)) return;
      trackPoint(e); wake();
    });
    el.addEventListener("pointerleave", () => { hovered = false; pressed = false; bx = by = 0; wake(); });
    el.addEventListener("pointerdown", (e) => {
      pressed = true; trackPoint(e); wake();
    });
    el.addEventListener("pointerup", () => { pressed = false; if (!hovered) bx = by = 0; wake(); });
    el.addEventListener("pointercancel", () => { hovered = false; pressed = false; bx = by = 0; wake(); });
    el.addEventListener("blur", () => { hovered = false; pressed = false; bx = by = 0; wake(); });
  }

  document.querySelectorAll(".icon-btn").forEach((el) => bindLiquidButton(el, 0.17, 6, 4.5));
  document.querySelectorAll(".btn-primary, .btn-secondary, .btn-sm").forEach((el) => {
    if (el.classList.contains("btn-hold")) return;
    bindLiquidButton(el, el.hasAttribute("data-magnetic") ? 0.065 : 0.05, 5.5, 3.5);
  });
  document.querySelectorAll(".quick-pill, .theme-tile").forEach((el) => bindLiquidButton(el, 0.065, 4, 2.5));

  let kbTimer = null;
  const syncKeyboardState = () => {
    const active = document.activeElement;
    const isField = Boolean(active && /^(INPUT|TEXTAREA|SELECT)$/.test(active.tagName));
    const vv = window.visualViewport;
    const shrunk = Boolean(vv && vv.height < window.innerHeight * 0.78);
    document.body.classList.toggle("keyboard-open", isField || shrunk);
  };
  document.addEventListener("focusin", () => { clearTimeout(kbTimer); syncKeyboardState(); });
  document.addEventListener("focusout", () => { clearTimeout(kbTimer); kbTimer = setTimeout(syncKeyboardState, 120); });
  if (window.visualViewport) window.visualViewport.addEventListener("resize", syncKeyboardState);

  /* ------------------------------------------------------------------
     3. Header Scroll State, Scroll Hairline Fallback & Back-to-Top Ring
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
  const RING_C = 131.95;
  toTop.innerHTML =
    '<svg class="ring" viewBox="0 0 48 48" aria-hidden="true">' +
      '<circle class="ring-track" cx="24" cy="24" r="21" fill="none" stroke-width="2"/>' +
      '<circle class="ring-prog" cx="24" cy="24" r="21" fill="none" stroke-width="2.2" stroke-linecap="round" stroke-dasharray="' + RING_C + '" stroke-dashoffset="' + RING_C + '"/>' +
    "</svg>" +
    '<svg class="arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M12 19V5"/><path d="m6 11 6-6 6 6"/></svg>';
  document.body.appendChild(toTop);
  bindLiquidButton(toTop, 0.16, 4.5, 4.5);
  const ringProg = toTop.querySelector(".ring-prog");
  toTop.addEventListener("click", () => window.scrollTo({ top: 0, behavior: isReduced() ? "auto" : "smooth" }));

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
  let update3DScroll = () => {};
  let ticking = false;
  function onScroll() {
    ticking = false;
    const sy = window.scrollY || 0;
    const max = document.documentElement.scrollHeight - window.innerHeight;
    const frac = max > 0 ? Math.min(1, Math.max(0, sy / max)) : 0;
    if (!hasCssScrollTimeline) prog.style.width = (frac * 100).toFixed(2) + "%";
    if (headerEl) headerEl.classList.toggle("is-scrolled", sy > 12);
    toTop.classList.toggle("show", sy > 520);
    if (ringProg) ringProg.style.strokeDashoffset = (RING_C * (1 - frac)).toFixed(2);
    updateScrollSpy();
    update3DScroll(sy);
  }
  window.addEventListener("scroll", () => { if (!ticking) { ticking = true; requestAnimationFrame(onScroll); } }, { passive: true });
  onScroll();

  /* ------------------------------------------------------------------
     4. Responsive Nav Drawer (860px collapse, Focus Trap & Scroll-Spy)
     ------------------------------------------------------------------ */
  const menuBtn = document.getElementById("menuToggle");
  const navLinks = document.getElementById("navLinks");
  if (menuBtn && navLinks) {
    const NAV_COLLAPSE_W = 860;
    const setMenu = (open, restoreFocus) => {
      navLinks.classList.toggle("open", open);
      menuBtn.classList.toggle("is-open", open);
      menuBtn.setAttribute("aria-expanded", String(open));
      document.body.classList.toggle("menu-open", open);
      syncStickyCta();
      if (open) {
        const first = navLinks.querySelector("a");
        if (first) requestAnimationFrame(() => first.focus());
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
    document.addEventListener("keydown", (e) => {
      if (!navLinks.classList.contains("open")) return;
      if (e.key === "Escape") { setMenu(false, true); return; }
      if (e.key === "Tab") {
        const focusables = [menuBtn, ...Array.from(navLinks.querySelectorAll("a, button"))];
        const first = focusables[0], last = focusables[focusables.length - 1];
        if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      }
    });
    window.addEventListener("resize", () => { if (window.innerWidth > NAV_COLLAPSE_W && navLinks.classList.contains("open")) setMenu(false, false); });

    // Procedural SDF diverging rim-refraction displacement map (exact glass-pill.html math)
    // edge = b * 0.34, t = max(0, 1 - depth/edge), push = -t^3 (diverges outward; center stays 1:1)
    const buildCapsuleDisplacementUrl = (w, h, edgeFrac) => {
      const cv = document.createElement("canvas");
      cv.width = w; cv.height = h;
      const ctx = cv.getContext("2d");
      const img = ctx.createImageData(w, h);
      const data = img.data;
      const a = w / 2, b = h / 2, edge = b * edgeFrac;
      for (let j = 0; j < h; j++) {
        for (let i = 0; i < w; i++) {
          const dx = i + 0.5 - a;
          const dy = j + 0.5 - b;
          const qx = Math.sign(dx) * Math.max(Math.abs(dx) - (a - b), 0);
          const len = Math.hypot(qx, dy);
          const depth = b - len;
          let r = 128, g = 128;
          if (depth > 0 && len > 0) {
            const t = Math.max(0, 1 - depth / edge);
            const push = t * t * t;
            const nx = qx / len, ny = dy / len;
            r = Math.max(0, Math.min(255, Math.round(128 - nx * push * 127)));
            g = Math.max(0, Math.min(255, Math.round(128 - ny * push * 127)));
          }
          const idx = (j * w + i) * 4;
          data[idx] = r; data[idx + 1] = g; data[idx + 2] = 128; data[idx + 3] = 255;
        }
      }
      ctx.putImageData(img, 0, 0);
      return cv.toDataURL("image/png");
    };
    const ensureRefractSvg = () => {
      if (document.getElementById("lgRefractSvg")) return {
        navDisp: document.getElementById("lgNavDisp"),
        segDisp: document.getElementById("lgSegDisp")
      };
      const dispUrl = buildCapsuleDisplacementUrl(512, 128, 0.24);
      const ns = "http://www.w3.org/2000/svg";
      const svg = document.createElementNS(ns, "svg");
      svg.id = "lgRefractSvg";
      svg.setAttribute("class", "lg-svg-defs");
      svg.setAttribute("aria-hidden", "true");
      svg.innerHTML =
        "<defs>" +
          '<filter id="lg-refract-nav" x="0%" y="0%" width="100%" height="100%" color-interpolation-filters="sRGB">' +
            '<feImage href="' + dispUrl + '" x="0" y="0" width="100%" height="100%" preserveAspectRatio="none" result="disp"/>' +
            '<feDisplacementMap id="lgNavDisp" in="SourceGraphic" in2="disp" scale="0" xChannelSelector="R" yChannelSelector="G"/>' +
          "</filter>" +
          '<filter id="lg-refract-seg" x="0%" y="0%" width="100%" height="100%" color-interpolation-filters="sRGB">' +
            '<feImage href="' + dispUrl + '" x="0" y="0" width="100%" height="100%" preserveAspectRatio="none" result="disp"/>' +
            '<feDisplacementMap id="lgSegDisp" in="SourceGraphic" in2="disp" scale="0" xChannelSelector="R" yChannelSelector="G"/>' +
          "</filter>" +
        "</defs>";
      document.body.appendChild(svg);
      return {
        navDisp: document.getElementById("lgNavDisp"),
        segDisp: document.getElementById("lgSegDisp")
      };
    };
    const lgFilters = ensureRefractSvg();

    // Critically-damped Liquid Glass Nav Pill (k=320/36 slide, 600/49 lens swell, 230/21 stretch)
    const navAnchors = Array.from(navLinks.querySelectorAll('a:not(.btn)'));
    const navPill = document.createElement("span");
    navPill.className = "nav-slide-pill";
    navPill.setAttribute("aria-hidden", "true");
    navLinks.prepend(navPill);

    const navLens = document.createElement("span");
    navLens.className = "nav-lens-glass";
    navLens.setAttribute("aria-hidden", "true");
    navLinks.appendChild(navLens);

    const npX = { v: 0, s: 0 }, npW = { v: 0, s: 0 }, npP = { v: 0, s: 0 }, npT = { v: 0, s: 0 };
    let npTargetX = 0, npTargetW = 0, npPull = 0, npLens = false, npReady = false, npRaf = 0, npLast = 0;

    const renderNavPill = () => {
      const p = Math.max(0, npP.v);
      const vel = Math.min(Math.abs(npX.s) / 1400, 0.24);
      const over = 20 * Math.tanh(npT.v / 60);
      const w = Math.max(40, npW.v + p * 10 + Math.abs(over) * 0.55 - vel * 10);
      const h = 36 + p * 8 - Math.abs(over) * 0.12;
      const dx = npX.v + over * 0.32 - (w - npW.v) / 2;
      const dy = -(h - 36) / 2;
      const tf = "translate3d(" + dx.toFixed(1) + "px," + dy.toFixed(1) + "px,0)";
      navPill.style.width = w.toFixed(1) + "px";
      navPill.style.height = h.toFixed(1) + "px";
      navPill.style.transform = tf;
      navPill.classList.toggle("is-lens", p > 0.12);
      navPill.style.opacity = npTargetW > 0 ? "1" : "0";

      navLens.style.width = w.toFixed(1) + "px";
      navLens.style.height = h.toFixed(1) + "px";
      navLens.style.transform = tf;
      navLens.classList.toggle("is-active", p > 0.08 && npTargetW > 0);
      if (lgFilters.navDisp) {
        lgFilters.navDisp.setAttribute("scale", (p * 9).toFixed(1));
      }
    };
    const tickNavPill = (now) => {
      const dt = Math.min(0.032, Math.max(0.001, (now - npLast) / 1000));
      npLast = now;
      for (let i = 0; i < 4; i++) {
        const h = dt / 4;
        springStep(npX, npTargetX, 320, 36, h);
        springStep(npW, npTargetW, 320, 36, h);
        springStep(npP, npLens ? 1 : 0, 600, 49, h);
        springStep(npT, npPull, 230, 21, h);
      }
      renderNavPill();
      if (springSettled(npX, npTargetX, 0.2) && springSettled(npW, npTargetW, 0.2) && springSettled(npP, npLens ? 1 : 0) && springSettled(npT, npPull, 0.2)) {
        npRaf = 0; return;
      }
      npRaf = requestAnimationFrame(tickNavPill);
    };
    const wakeNavPill = () => {
      if (!npRaf) { npLast = performance.now(); npRaf = requestAnimationFrame(tickNavPill); }
    };
    const moveNavPill = (el, isHover) => {
      if (!el || window.innerWidth <= NAV_COLLAPSE_W) { npTargetW = 0; navPill.style.opacity = "0"; return; }
      const nr = navLinks.getBoundingClientRect();
      const r = el.getBoundingClientRect();
      const nx = r.left - nr.left;
      const nw = r.width;
      npTargetX = nx; npTargetW = nw;
      if (!npReady) { npX.v = nx; npW.v = nw; npReady = true; }
      npLens = Boolean(isHover);
      navAnchors.forEach((a) => a.classList.toggle("is-lens-over", Boolean(isHover && a === el)));
      wakeNavPill();
    };
    const getActiveNav = () =>
      navAnchors.find((a) => a.classList.contains("is-active")) ||
      navAnchors.find((a) => a.getAttribute("aria-current") === "page") ||
      null;

    requestAnimationFrame(() => moveNavPill(getActiveNav(), false));
    window.addEventListener("resize", () => requestAnimationFrame(() => moveNavPill(getActiveNav(), false)));
    navAnchors.forEach((a) => {
      a.addEventListener("mouseenter", () => moveNavPill(a, true));
      a.addEventListener("focus", () => moveNavPill(a, true));
    });
    navLinks.addEventListener("pointermove", (e) => {
      if (window.innerWidth <= NAV_COLLAPSE_W || !hasAnyFinePointer()) return;
      const pr = navLens.getBoundingClientRect();
      navLens.style.setProperty("--lx", (e.clientX - pr.left).toFixed(1) + "px");
      navLens.style.setProperty("--ly", (e.clientY - pr.top).toFixed(1) + "px");
    }, { passive: true });
    navLinks.addEventListener("pointerdown", (e) => {
      if (window.innerWidth <= NAV_COLLAPSE_W) return;
      npLens = true;
      const nr = navLinks.getBoundingClientRect();
      const px = e.clientX - nr.left;
      npPull = Math.max(-28, Math.min(28, px - (npTargetX + npTargetW / 2)) * 0.35);
      wakeNavPill();
    });
    window.addEventListener("pointerup", () => {
      if (npPull !== 0) { npPull = 0; wakeNavPill(); }
    });
    navLinks.addEventListener("mouseleave", () => {
      npPull = 0;
      navAnchors.forEach((a) => a.classList.remove("is-lens-over"));
      moveNavPill(getActiveNav(), false);
    });

    const spyAnchors = navAnchors.filter((a) => (a.getAttribute("href") || "").startsWith("#"));
    const spyEls = spyAnchors.map((a) => document.getElementById(a.getAttribute("href").slice(1))).filter(Boolean);
    if (spyEls.length) {
      let lastSpyId = "";
      updateScrollSpy = () => {
        const sy = window.scrollY || 0;
        let current = null;
        if (sy >= 160) {
          for (let i = 0; i < spyEls.length; i++) {
            if (spyEls[i].getBoundingClientRect().top <= 180) current = spyEls[i];
          }
        }
        const cid = current ? current.id : "";
        if (cid === lastSpyId) return;
        lastSpyId = cid;
        spyAnchors.forEach((a) => a.classList.toggle("is-active", Boolean(current && a.getAttribute("href") === "#" + cid)));
        moveNavPill(getActiveNav());
      };
    }
  }

  /* ------------------------------------------------------------------
     4b. Button Cursor Spotlight, Tap Ripple & Segmented Thumb / Footer Horizon
     ------------------------------------------------------------------ */
  document.addEventListener("pointermove", (e) => {
    if ((e.pointerType && e.pointerType !== "mouse") || !hasAnyFinePointer() || isReduced()) return;
    const btn = e.target.closest(".btn-primary");
    if (btn) {
      const r = btn.getBoundingClientRect();
      btn.style.setProperty("--lg-x", (e.clientX - r.left).toFixed(1) + "px");
      btn.style.setProperty("--lg-y", (e.clientY - r.top).toFixed(1) + "px");
    }
    const hz = e.target.closest(".footer-horizon, .site-footer");
    if (hz) {
      const r = hz.getBoundingClientRect();
      const px = Math.max(8, Math.min(92, ((e.clientX - r.left) / Math.max(1, r.width)) * 100));
      if (horizonGlowEl) horizonGlowEl.style.setProperty("--gx", px.toFixed(1) + "%");
      fwPointerTarget = px / 100;
      fwPointerActive = true;
    }
  }, { passive: true });

  document.addEventListener("pointerdown", (e) => {
    if (isReduced()) return;
    const btn = e.target.closest(".btn");
    if (!btn || btn.classList.contains("btn-hold") || btn.classList.contains("btn-ghost")) return;
    const r = btn.getBoundingClientRect();
    const size = Math.max(r.width, r.height) * 0.85;
    const rip = document.createElement("span");
    rip.className = "tap-ripple";
    rip.style.width = size + "px";
    rip.style.height = size + "px";
    rip.style.left = (e.clientX - r.left) + "px";
    rip.style.top = (e.clientY - r.top) + "px";
    btn.appendChild(rip);
    setTimeout(() => rip.remove(), 560);
  });

  // Live 3D Scroll-Driven Depth Engine (Hero Bento, Showcase, Capabilities, TWINS & 3D Footer AUNIX)
  const clamp01 = (v) => Math.max(0, Math.min(1, v));
  const easeOutCubic = (t) => 1 - Math.pow(1 - t, 3);
  const heroBentoFeature = document.querySelector(".bento-card--feature");
  const heroBentoRight = document.querySelector(".bento-right");
  const scStageEl = document.querySelector(".showcase-stage");
  const scPhoneEl = document.querySelector(".sc-phone-screen");
  const capCards = Array.from(document.querySelectorAll(".ed-grid-4 .ed-card"));
  const twinsMedias = Array.from(document.querySelectorAll(".twins-visual .ed-media"));
  const wordmarkEl = document.querySelector(".footer-wordmark");
  const horizonEl = document.querySelector(".footer-horizon");
  const horizonGlowEl = document.querySelector(".footer-horizon-glow");
  const horizonRidgeEl = document.querySelector(".footer-ridge");
  let fwPointerTarget = 0.5;
  let fwPointerActive = false;
  let fwScrollVel = 0;
  let fwLastScrollY = window.scrollY || 0;
  const fwWavePath = document.getElementById("fwWavePath");
  const fwMaskRibbon = document.getElementById("fwMaskRibbon");
  const fwDiffCyan = document.getElementById("fwDiffCyan");
  const fwDiffRed = document.getElementById("fwDiffRed");
  const fwCrestRim = document.getElementById("fwCrestRim");
  const fwSiteFooter = document.getElementById("siteFooter") || document.querySelector(".site-footer");
  if (fwSiteFooter) {
    fwSiteFooter.addEventListener("pointermove", (e) => {
      const r = fwSiteFooter.getBoundingClientRect();
      fwPointerTarget = Math.max(0.06, Math.min(0.94, (e.clientX - r.left) / Math.max(1, r.width)));
      fwPointerActive = true;
      if (horizonGlowEl) horizonGlowEl.style.setProperty("--gx", (fwPointerTarget * 100).toFixed(1) + "%");
    }, { passive: true });
    fwSiteFooter.addEventListener("pointerleave", () => { fwPointerActive = false; }, { passive: true });
  }

  // Sticky 3D Page Tour (#tour)
  const tourSec = document.getElementById("tour");
  const tourCards = Array.from(document.querySelectorAll("[data-tour-card]"));
  const tourDots = Array.from(document.querySelectorAll("[data-tour-dot]"));
  const tourStepNum = document.getElementById("tourStepNum");
  const tourTitle = document.getElementById("tourTitle");
  const tourDesc = document.getElementById("tourDesc");
  const tourChips = document.getElementById("tourChips");
  const tourRailFill = document.getElementById("tourRailFill");
  const TOUR_PAGES = [
    {
      title: "Home Hub",
      desc: "One calm OLED canvas uniting Continue Watching, XiTrue streaks, YouTube, and TWINS rooms — zero ads, zero nested clutter.",
      chips: ["Zero ads", "Single-tap resume"]
    },
    {
      title: "Universal Stream",
      desc: "Paste any link and resolve locally via Native, Piped, Invidious, Cobalt, or custom instances with seamless audio fallback.",
      chips: ["MP4 / HLS / M3U", "Multi-engine"]
    },
    {
      title: "Focused YouTube Feed",
      desc: "Sign in to browse Home, Shorts, Subscriptions, and History cleanly with inline top-bar search and zero download clutter.",
      chips: ["Inline search", "Clean feed"]
    },
    {
      title: "Player HUD & 10-Band EQ",
      desc: "Gesture seek, brightness/volume zones, hold-for-2x, 32-bit float parametric EQ, and live TWINS chat drawer.",
      chips: ["32-bit float EQ", "Hold-for-2x"]
    },
    {
      title: "TWINS Watch Parties",
      desc: "Host-authoritative sync with 5-sample NTP clock offset, 80–599 ms rate nudging, and zero-server Wi-Fi LAN mode.",
      chips: ["NTP clock sync", "Wi-Fi LAN"]
    }
  ];
  let activeTourIdx = -1;
  const setTourCopy = (idx) => {
    if (idx === activeTourIdx) return;
    activeTourIdx = idx;
    const item = TOUR_PAGES[idx];
    if (!item) return;
    if (tourStepNum) tourStepNum.textContent = "0" + (idx + 1) + " / 0" + TOUR_PAGES.length;
    if (tourTitle) tourTitle.textContent = item.title;
    if (tourDesc) tourDesc.textContent = item.desc;
    if (tourChips) {
      tourChips.textContent = "";
      item.chips.forEach((c) => {
        const sp = document.createElement("span");
        sp.textContent = c;
        tourChips.appendChild(sp);
      });
    }
    tourDots.forEach((d, di) => d.classList.toggle("active", di === idx));
  };
  tourDots.forEach((dot, idx) => {
    dot.addEventListener("click", () => {
      if (!tourSec) return;
      const top = tourSec.offsetTop;
      const span = Math.max(1, tourSec.offsetHeight - window.innerHeight);
      const frac = idx / Math.max(1, TOUR_PAGES.length - 1);
      window.scrollTo({ top: top + span * frac, behavior: "smooth" });
    });
  });
  setTourCopy(0);

  const viewProg = (el, startFrac = 1.0, endFrac = 0.28) => {
    const r = el.getBoundingClientRect();
    const vh = window.innerHeight || 900;
    return clamp01((vh * startFrac - r.top) / Math.max(1, vh * (startFrac - endFrac)));
  };

  update3DScroll = (sy) => {
    const isDesktop = window.innerWidth >= 768;
    const vh = window.innerHeight || 900;

    // 1. Hero Bento 3D stage flattening & multi-plane Z parallax
    if (heroBentoFeature) {
      const hp = clamp01(sy / (vh * 0.72));
      const tilt = isDesktop ? (6 * (1 - easeOutCubic(hp))) : 0;
      const sc = isDesktop ? (0.985 + easeOutCubic(hp) * 0.015) : 1;
      const ty = isDesktop ? (-12 * hp) : 0;
      heroBentoFeature.style.transform =
        "translate3d(0," + ty.toFixed(1) + "px,0) rotateX(" + tilt.toFixed(2) + "deg) scale(" + sc.toFixed(4) + ")";
    }
    if (heroBentoRight) {
      const hp = clamp01(sy / (vh * 0.9));
      const ty = isDesktop ? (16 - hp * 44) : 0;
      heroBentoRight.style.transform = "translate3d(0," + ty.toFixed(1) + "px,0)";
    }

    // 2. Showcase 3D stage & proud phone float
    if (scStageEl) {
      const sp = easeOutCubic(viewProg(scStageEl, 1.0, 0.35));
      const rx = isDesktop ? (7.5 * (1 - sp)) : (3 * (1 - sp));
      const ty = 26 * (1 - sp);
      const sc = 0.955 + sp * 0.045;
      scStageEl.style.transform =
        "translate3d(0," + ty.toFixed(1) + "px,0) rotateX(" + rx.toFixed(2) + "deg) scale(" + sc.toFixed(4) + ")";
      if (scPhoneEl) {
        const pp = viewProg(scStageEl, 1.05, 0.05);
        scPhoneEl.style.transform = "translate3d(0," + ((1 - pp) * 18 - pp * 10).toFixed(1) + "px," + (isDesktop ? 26 : 0) + "px)";
      }
    }

    // 3. Capabilities staggered 3D entrance
    if (capCards.length) {
      const weights = [1, 1.32, 0.92, 1.24];
      capCards.forEach((c, idx) => {
        const p = easeOutCubic(viewProg(c, 1.02, 0.42));
        const rx = isDesktop ? (6 * (1 - p)) : (2.5 * (1 - p));
        const ty = (1 - p) * 28 * weights[idx % weights.length];
        c.style.transform =
          "translate3d(0," + ty.toFixed(1) + "px,0) rotateX(" + rx.toFixed(2) + "deg)";
      });
    }

    // 4. TWINS opposing 3D depth planes
    if (twinsMedias.length === 2) {
      const tp = viewProg(twinsMedias[0], 1.05, 0.1);
      const shift = (tp - 0.5) * (isDesktop ? 34 : 16);
      const ry = isDesktop ? (5 * (1 - easeOutCubic(clamp01(tp * 1.4)))) : 0;
      twinsMedias[0].style.transform = "translate3d(0," + (-shift).toFixed(1) + "px,0) rotateY(" + ry.toFixed(2) + "deg)";
      twinsMedias[1].style.transform = "translate3d(0," + shift.toFixed(1) + "px,0) rotateY(" + (-ry).toFixed(2) + "deg)";
    }

    // 4b. Sticky 3D Fanned Walkthrough of AUNIX Pages (#tour)
    if (tourSec && tourCards.length) {
      const r = tourSec.getBoundingClientRect();
      const span = Math.max(1, tourSec.offsetHeight - vh);
      const raw = clamp01((-r.top + 64) / span);
      const floatIdx = raw * (tourCards.length - 1);
      const activeIdx = Math.max(0, Math.min(tourCards.length - 1, Math.round(floatIdx)));
      setTourCopy(activeIdx);
      if (tourRailFill) tourRailFill.style.width = (raw * 100).toFixed(1) + "%";
      const spreadX = isDesktop ? 148 : 88;
      tourCards.forEach((card, i) => {
        const d = i - floatIdx; // 0 = centered active
        const ad = Math.abs(d);
        const tx = d * spreadX;
        const tz = -ad * (isDesktop ? 135 : 75) + (1 - Math.min(1, ad)) * (isDesktop ? 65 : 25);
        const ty = d > 0 ? ad * 18 : -ad * 10;
        const ry = Math.max(-34, Math.min(34, -d * (isDesktop ? 22 : 16)));
        const sc = Math.max(0.68, 1 - ad * 0.14);
        const op = Math.max(0, 1 - Math.pow(ad / 2.35, 1.55));
        card.style.transform =
          "translate3d(" + tx.toFixed(1) + "px," + ty.toFixed(1) + "px," + tz.toFixed(1) + "px) rotateY(" + ry.toFixed(2) + "deg) scale(" + sc.toFixed(4) + ")";
        card.style.opacity = op.toFixed(3);
        card.style.zIndex = String(20 - Math.round(ad * 5));
      });
    }

    // 5. Showstopper: 3D Rising AUNIX Footer Wordmark emerging out of horizon ridge
    if (horizonEl && wordmarkEl) {
      const r = horizonEl.getBoundingClientRect();
      const rawP = clamp01((vh - r.top) / Math.max(1, r.height * 0.94));
      const ep = easeOutCubic(rawP);
      const tyPct = (1 - ep) * 76;
      const tz = -(1 - ep) * 180;
      const rx = (1 - ep) * 56;
      const sc = 0.84 + ep * 0.16;
      const ls = (0.07 * (1 - ep) - 0.045);
      const dyScroll = (sy - fwLastScrollY);
      fwLastScrollY = sy;
      fwScrollVel = Math.max(-18, Math.min(18, fwScrollVel * 0.6 + dyScroll * 0.35));
      wordmarkEl.style.transform =
        "translate3d(0," + tyPct.toFixed(2) + "%," + tz.toFixed(1) + "px) rotateX(" + rx.toFixed(2) + "deg) scale(" + sc.toFixed(4) + ")";
      wordmarkEl.style.opacity = (0.14 + ep * 0.86).toFixed(3);
      wordmarkEl.style.setProperty("--fw-ls", ls.toFixed(4) + "em");
      if (horizonGlowEl) {
        horizonGlowEl.style.transform = "translate3d(0," + ((1 - ep) * 26).toFixed(1) + "px,0) scale(" + (0.68 + ep * 0.44).toFixed(3) + ")";
        horizonGlowEl.style.opacity = (0.28 + ep * 0.72).toFixed(3);
      }
      if (horizonRidgeEl) {
        horizonRidgeEl.style.transform = "translate3d(0," + ((1 - ep) * 14).toFixed(1) + "px,0) scaleY(" + (1.14 - ep * 0.14).toFixed(3) + ")";
      }
    }
  };
  requestAnimationFrame(() => update3DScroll(window.scrollY || 0));
  window.addEventListener("resize", () => requestAnimationFrame(() => update3DScroll(window.scrollY || 0)), { passive: true });

  // Flowing Liquid-Glass Smear Wave across Footer AUNIX (runs only while footer is visible)
  if (wordmarkEl && fwWavePath && fwCrestRim) {
    let fwInView = false;
    let fwRaf = 0;
    let fwBulgeX = 0.34;
    let fwBulgeV = 0;
    let fwStart = performance.now();
    const FW_SAMPLES = 28;
    const renderLiquidWave = (now) => {
      const t = (now - fwStart) * 0.001;
      const autoX = 0.5 + 0.34 * Math.sin(t * 0.52) + 0.08 * Math.sin(t * 1.18 + 1.2);
      const targetX = fwPointerActive ? fwPointerTarget : autoX;
      // Critically damped spring for molten liquid glide & smear stretch
      const dt = 0.016;
      const force = (targetX - fwBulgeX) * 26 - fwBulgeV * 7.2;
      fwBulgeV += force * dt;
      fwBulgeX += fwBulgeV * dt;
      fwScrollVel *= 0.90;
      const smearMag = Math.max(-16, Math.min(16, fwBulgeV * 24 + fwScrollVel * 0.55));
      const sigma = 0.175 + Math.min(0.085, Math.abs(smearMag) * 0.005);

      const isCompact = (horizonEl ? horizonEl.clientWidth : window.innerWidth) < 640;
      const swellAmp = isCompact ? 0.16 : 0.25;
      const waveScale = isCompact ? 0.72 : 1.0;
      const baseY = isCompact ? 0.60 : 0.54;
      const minY = isCompact ? 0.30 : 0.14;
      const maxY = isCompact ? 0.82 : 0.82;
      const pts = [];
      for (let i = 0; i <= FW_SAMPLES; i++) {
        const u = i / FW_SAMPLES;
        const dx = u - fwBulgeX;
        // Asymmetric smeared Gaussian liquid swell (trails opposite to movement direction)
        const lag = smearMag * 0.0035;
        const skew = dx + lag * Math.exp(-(dx * dx) / 0.05);
        const swell = -swellAmp * Math.exp(-(skew * skew) / (2 * sigma * sigma));
        const wave = waveScale * (
          0.068 * Math.sin(u * Math.PI * 2.4 - t * 1.35) +
          0.036 * Math.sin(u * Math.PI * 4.8 + t * 1.95 + 0.7) +
          0.018 * Math.cos(u * Math.PI * 7.2 - t * 2.4)
        );
        const y = Math.max(minY, Math.min(maxY, baseY + wave + swell));
        pts.push([u, y]);
      }

      // Dynamic optical divergence diffraction offset (widens smoothly with liquid motion velocity)
      const divPx = 1.45 + Math.min(2.2, Math.abs(smearMag) * 0.22);
      const divSvgY = divPx * 1.05;
      const ribHalf = isCompact ? 0.030 : 0.024;

      // Smooth quadratic curves for objectBoundingBox clip-path + feathered ribbon mask + diffraction hairlines
      let clipD = "M0,1 L0," + pts[0][1].toFixed(4);
      let ribTop = "M0," + Math.max(0, pts[0][1] - ribHalf).toFixed(4);
      let rimD = "M0," + (pts[0][1] * 300).toFixed(1);
      let cyanD = "M0," + (pts[0][1] * 300 - divSvgY).toFixed(1);
      let redD = "M0," + (pts[0][1] * 300 + divSvgY).toFixed(1);
      for (let i = 1; i < pts.length; i++) {
        const prev = pts[i - 1];
        const curr = pts[i];
        const mx = (prev[0] + curr[0]) * 0.5;
        const my = (prev[1] + curr[1]) * 0.5;
        clipD += " Q" + prev[0].toFixed(4) + "," + prev[1].toFixed(4) + " " + mx.toFixed(4) + "," + my.toFixed(4);
        ribTop += " Q" + prev[0].toFixed(4) + "," + Math.max(0, prev[1] - ribHalf).toFixed(4) + " " + mx.toFixed(4) + "," + Math.max(0, my - ribHalf).toFixed(4);
        rimD += " Q" + (prev[0] * 1000).toFixed(1) + "," + (prev[1] * 300).toFixed(1) + " " + (mx * 1000).toFixed(1) + "," + (my * 300).toFixed(1);
        cyanD += " Q" + (prev[0] * 1000).toFixed(1) + "," + (prev[1] * 300 - divSvgY).toFixed(1) + " " + (mx * 1000).toFixed(1) + "," + (my * 300 - divSvgY).toFixed(1);
        redD += " Q" + (prev[0] * 1000).toFixed(1) + "," + (prev[1] * 300 + divSvgY).toFixed(1) + " " + (mx * 1000).toFixed(1) + "," + (my * 300 + divSvgY).toFixed(1);
      }
      const last = pts[pts.length - 1];
      clipD += " L1," + last[1].toFixed(4) + " L1,1 Z";
      ribTop += " L1," + Math.max(0, last[1] - ribHalf).toFixed(4);
      let ribBot = " L1," + Math.min(1, last[1] + ribHalf).toFixed(4);
      for (let i = pts.length - 2; i >= 0; i--) {
        const curr = pts[i];
        ribBot += " L" + curr[0].toFixed(4) + "," + Math.min(1, curr[1] + ribHalf).toFixed(4);
      }
      rimD += " L1000," + (last[1] * 300).toFixed(1);
      cyanD += " L1000," + (last[1] * 300 - divSvgY).toFixed(1);
      redD += " L1000," + (last[1] * 300 + divSvgY).toFixed(1);

      fwWavePath.setAttribute("d", clipD);
      if (fwMaskRibbon) fwMaskRibbon.setAttribute("d", ribTop + ribBot + " Z");
      fwCrestRim.setAttribute("d", rimD);
      if (fwDiffCyan) fwDiffCyan.setAttribute("d", cyanD);
      if (fwDiffRed) fwDiffRed.setAttribute("d", redD);

      wordmarkEl.style.setProperty("--fw-bulge-x", (fwBulgeX * 100).toFixed(1) + "%");
      wordmarkEl.style.setProperty("--fw-sheen-x", ((0.5 + 0.36 * Math.sin(t * 0.44)) * 100).toFixed(1) + "%");
      wordmarkEl.style.setProperty("--fw-sheen-pos", ((t * 14) % 100).toFixed(1) + "%");
      wordmarkEl.style.setProperty("--fw-smear-x", (-smearMag * 0.9).toFixed(1) + "px");
      wordmarkEl.style.setProperty("--fw-diff-px", divPx.toFixed(2) + "px");

      if (fwInView) fwRaf = requestAnimationFrame(renderLiquidWave);
      else fwRaf = 0;
    };

    // Paint initial frame immediately so SSR/static screenshots show the curve
    renderLiquidWave(performance.now());
    if ("IntersectionObserver" in window && horizonEl) {
      const fwIO = new IntersectionObserver((entries) => {
        entries.forEach((en) => {
          fwInView = en.isIntersecting;
          if (fwInView && !fwRaf) fwRaf = requestAnimationFrame(renderLiquidWave);
        });
      }, { rootMargin: "120px 0px" });
      fwIO.observe(horizonEl);
    } else {
      fwInView = true;
      fwRaf = requestAnimationFrame(renderLiquidWave);
    }
  }

  // Subtle interactive 3D card tilt on desktop fine-pointer hover
  document.querySelectorAll(".bento-card, .ed-card").forEach((card) => {
    card.addEventListener("pointermove", (e) => {
      if ((e.pointerType && e.pointerType !== "mouse") || !hasAnyFinePointer() || window.innerWidth < 900) return;
      const r = card.getBoundingClientRect();
      const nx = ((e.clientX - r.left) / Math.max(1, r.width)) - 0.5;
      const ny = ((e.clientY - r.top) / Math.max(1, r.height)) - 0.5;
      card.classList.add("s3d-tilt");
      card.style.transform =
        "perspective(900px) rotateY(" + (nx * 6.5).toFixed(2) + "deg) rotateX(" + (-ny * 6.5).toFixed(2) + "deg) translate3d(0,-3px,12px)";
    });
    card.addEventListener("pointerleave", () => {
      card.classList.add("s3d-tilt");
      card.style.transform = "";
      setTimeout(() => { card.classList.remove("s3d-tilt"); update3DScroll(window.scrollY || 0); }, 260);
    });
  });

  /* ------------------------------------------------------------------
     5. Layered Multi-Select Filter Helper
     ------------------------------------------------------------------ */
  function createMultiFilter(buttons, attr, clearBtn, onChange) {
    const selected = new Set();
    const sync = () => {
      buttons.forEach((b) => {
        const val = b.getAttribute(attr);
        const isAll = val === "all";
        const active = isAll ? selected.size === 0 : selected.has(val);
        b.classList.toggle("active", active);
        b.setAttribute("aria-pressed", String(active));
      });
      if (clearBtn) clearBtn.hidden = selected.size === 0;
      onChange(selected);
    };
    buttons.forEach((b) => b.addEventListener("click", () => {
      const val = b.getAttribute(attr);
      if (val === "all") selected.clear();
      else if (selected.has(val)) selected.delete(val);
      else selected.add(val);
      sync();
    }));
    if (clearBtn) clearBtn.addEventListener("click", () => { selected.clear(); sync(); });
    sync();
    return {
      clear: () => { selected.clear(); sync(); }
    };
  }

  /* ------------------------------------------------------------------
     6. Interactive 5-Space Product Showcase
     ------------------------------------------------------------------ */
  const scRows = Array.from(document.querySelectorAll("[data-sc-idx]"));
  const scImg = document.getElementById("scImg");
  const scTitle = document.getElementById("scTitle");
  const scDesc = document.getElementById("scDesc");
  const scPoints = document.getElementById("scPoints");
  const scScreen = document.getElementById("scScreen");
  const scList = document.querySelector(".showcase-list");
  let scInd = null;
  if (scList && scRows.length) {
    scInd = document.createElement("span");
    scInd.className = "sc-indicator";
    scInd.setAttribute("aria-hidden", "true");
    scList.appendChild(scInd);
  }
  const syncScInd = () => {
    if (!scInd || !scList) return;
    const active = scRows[scIndex];
    if (!active || window.innerWidth <= 860) { scInd.style.opacity = "0"; return; }
    scInd.style.height = Math.max(24, active.offsetHeight - 28) + "px";
    scInd.style.transform = "translate3d(0, " + (active.offsetTop + 14) + "px, 0)";
    scInd.style.opacity = "1";
  };
  const SPACES = [
    {
      title: "Home & Continue Watching",
      desc: "Resume where you stopped, glance at your XiTrue streak, and jump straight into YouTube, Library, or TWINS without nested menus.",
      img: "assets/mockups/home.jpg",
      alt: "AUNIX Home screen mockup",
      pts: ["Zero ads, popups, or sponsored feeds", "Single-tap resume with local progress", "Clean monochrome OLED styling"]
    },
    {
      title: "Universal Stream & Resolve",
      desc: "Paste any video or playlist link. Switch seamlessly between Native extraction, Piped, Invidious, Cobalt, or custom instances.",
      img: "assets/mockups/stream.jpg",
      alt: "AUNIX Stream screen mockup",
      pts: ["MP4, HLS, M3U, and social URLs", "Local fallback & cookie import", "Direct background audio handoff"]
    },
    {
      title: "Focused YouTube Feed",
      desc: "Sign in to browse your own Home, Shorts, Subscriptions, and History cleanly inside AUNIX with inline top-bar search.",
      img: "assets/mockups/youtube.jpg",
      alt: "AUNIX YouTube Feed mockup",
      pts: ["No download clutter on feed cards", "Inline search toggle in top bar", "Separate from your TWINS account"]
    },
    {
      title: "Live Audio & 10-Band EQ",
      desc: "Studio-grade 32-bit float Media3 parametric equalizer with 10 RBJ bands, manual preamp, auto-headroom limiter, and audio-only streaming.",
      img: "assets/mockups/audio.jpg",
      alt: "AUNIX Live Audio stage mockup",
      pts: ["31 Hz to 16 kHz parametric control", "8 presets plus custom curves", "Drops video segments in background"]
    },
    {
      title: "XiTrue Offline Stats",
      desc: "Private watch-time analytics, 34×7 heatmap, and 8 achievement ranks from Wood to Crimson — stored strictly on your phone.",
      img: "assets/mockups/xitrue.jpg",
      alt: "AUNIX XiTrue stats mockup",
      pts: ["PNG & expiring offline HTML cards", "Incognito toggle pauses tracking", "No cloud profile required"]
    }
  ];

  let scIndex = 0;
  function selectSpace(i) {
    if (!scImg || !scTitle || !scRows.length) return;
    scIndex = (i + SPACES.length) % SPACES.length;
    const item = SPACES[scIndex];
    scRows.forEach((r, idx) => {
      const act = idx === scIndex;
      r.classList.toggle("active", act);
      r.setAttribute("aria-selected", String(act));
    });
    syncScInd();
    if (scScreen) {
      scScreen.classList.add("is-swapping", "is-img-loading");
      const loader = new Image();
      loader.onload = loader.onerror = () => {
        scImg.src = item.img;
        scImg.alt = item.alt;
        scScreen.classList.remove("is-img-loading");
        requestAnimationFrame(() => scScreen.classList.remove("is-swapping"));
      };
      loader.src = item.img;
    } else {
      scImg.src = item.img;
      scImg.alt = item.alt;
    }
    scTitle.textContent = item.title;
    if (scDesc) scDesc.textContent = item.desc;
    if (scPoints) {
      scPoints.textContent = "";
      item.pts.forEach((pt) => {
        const li = document.createElement("li");
        li.textContent = pt;
        scPoints.appendChild(li);
      });
    }
  }
  scRows.forEach((r, idx) => {
    r.addEventListener("click", () => selectSpace(idx));
    r.addEventListener("keydown", (e) => {
      if (e.key === "ArrowDown") { e.preventDefault(); const n = (idx + 1) % scRows.length; scRows[n].focus(); selectSpace(n); }
      else if (e.key === "ArrowUp") { e.preventDefault(); const p = (idx - 1 + scRows.length) % scRows.length; scRows[p].focus(); selectSpace(p); }
    });
  });
  if (scInd) {
    requestAnimationFrame(syncScInd);
    window.addEventListener("resize", () => requestAnimationFrame(syncScInd));
  }

  /* ------------------------------------------------------------------
     7. Screens Gallery — Multi-Select Filters & Horizontal Snap Rail
     ------------------------------------------------------------------ */
  const srcBtns = document.querySelectorAll("[data-gallery-src]");
  const galBtns = Array.from(document.querySelectorAll("[data-shot-filter]"));
  const shotCards = Array.from(document.querySelectorAll("[data-shot-src]"));
  const shotMatchCount = document.getElementById("shotMatchCount");
  const shotClearFilters = document.getElementById("shotClearFilters");
  const shotsRail = document.getElementById("shotsRail");
  const shotsPrev = document.getElementById("shotsPrev");
  const shotsNext = document.getElementById("shotsNext");
  let activeSource = "live";
  let activeShotCats = new Set();

  const syncGallery = (resetScroll) => {
    let visible = 0, totalInSource = 0;
    shotCards.forEach((c) => {
      const inSrc = c.getAttribute("data-shot-src") === activeSource;
      if (inSrc) totalInSource++;
      const okCat = activeShotCats.size === 0 || activeShotCats.has(c.getAttribute("data-shot-cat"));
      const show = inSrc && okCat;
      c.hidden = !show;
      if (show) visible++;
    });
    if (shotMatchCount) {
      shotMatchCount.textContent = activeShotCats.size === 0
        ? "Showing " + visible + " of " + totalInSource + " screens"
        : "Showing " + visible + (visible === 1 ? " matching screen (" : " matching screens (") + activeShotCats.size + (activeShotCats.size === 1 ? " filter active)" : " filters active)");
    }
    if (resetScroll && shotsRail) shotsRail.scrollTo({ left: 0, behavior: isReduced() ? "auto" : "smooth" });
  };

  const shotFilterCtrl = galBtns.length ? createMultiFilter(galBtns, "data-shot-filter", shotClearFilters, (set) => {
    activeShotCats = set;
    syncGallery(true);
  }) : null;

  const segSwitch = document.querySelector(".seg-switch");
  let segThumb = null, segLensEl = null;
  const sgX = { v: 3, s: 0 }, sgW = { v: 100, s: 0 }, sgP = { v: 0, s: 0 };
  let sgTX = 3, sgTW = 100, sgLens = false, sgReady = false, sgRaf = 0, sgLast = 0;
  const renderSeg = () => {
    if (!segThumb) return;
    const p = Math.max(0, sgP.v);
    const w = sgW.v + p * 6;
    const h = 32 + p * 5;
    const x = sgX.v - (w - sgW.v) / 2;
    const y = -(h - 32) / 2;
    const tf = "translate3d(" + x.toFixed(1) + "px," + y.toFixed(1) + "px,0)";
    segThumb.style.width = w.toFixed(1) + "px";
    segThumb.style.height = h.toFixed(1) + "px";
    segThumb.style.transform = tf;
    segThumb.classList.toggle("is-lens", p > 0.15);
    if (segLensEl) {
      segLensEl.style.width = w.toFixed(1) + "px";
      segLensEl.style.height = h.toFixed(1) + "px";
      segLensEl.style.transform = tf;
      segLensEl.classList.toggle("is-active", p > 0.08);
      const sd = document.getElementById("lgSegDisp");
      if (sd) sd.setAttribute("scale", (p * 6.5).toFixed(1));
    }
  };
  const tickSeg = (now) => {
    const dt = Math.min(0.032, Math.max(0.001, (now - sgLast) / 1000));
    sgLast = now;
    for (let i = 0; i < 4; i++) {
      const h = dt / 4;
      springStep(sgX, sgTX, 320, 36, h);
      springStep(sgW, sgTW, 320, 36, h);
      springStep(sgP, sgLens ? 1 : 0, 600, 49, h);
    }
    renderSeg();
    if (springSettled(sgX, sgTX, 0.2) && springSettled(sgW, sgTW, 0.2) && springSettled(sgP, sgLens ? 1 : 0)) {
      sgRaf = 0; return;
    }
    sgRaf = requestAnimationFrame(tickSeg);
  };
  const syncSegThumb = () => {
    if (!segSwitch || !segThumb) return;
    const act = Array.from(srcBtns).find((b) => b.classList.contains("active"));
    if (!act) return;
    sgTX = act.offsetLeft; sgTW = act.offsetWidth;
    if (!sgReady) { sgX.v = sgTX; sgW.v = sgTW; sgReady = true; renderSeg(); return; }
    if (!sgRaf) { sgLast = performance.now(); sgRaf = requestAnimationFrame(tickSeg); }
  };
  if (segSwitch && srcBtns.length) {
    segSwitch.classList.add("has-thumb");
    segThumb = document.createElement("span");
    segThumb.className = "seg-thumb";
    segThumb.setAttribute("aria-hidden", "true");
    segSwitch.prepend(segThumb);
    segLensEl = document.createElement("span");
    segLensEl.className = "seg-lens-glass";
    segLensEl.setAttribute("aria-hidden", "true");
    segSwitch.appendChild(segLensEl);
    requestAnimationFrame(syncSegThumb);
    window.addEventListener("resize", () => requestAnimationFrame(syncSegThumb));
    segSwitch.addEventListener("pointerenter", () => { if (!hasAnyFinePointer()) return; sgLens = true; if (!sgRaf) { sgLast = performance.now(); sgRaf = requestAnimationFrame(tickSeg); } });
    segSwitch.addEventListener("pointermove", (e) => {
      if (!hasAnyFinePointer()) return;
      const pr = segLensEl.getBoundingClientRect();
      segLensEl.style.setProperty("--lx", (e.clientX - pr.left).toFixed(1) + "px");
      segLensEl.style.setProperty("--ly", (e.clientY - pr.top).toFixed(1) + "px");
    }, { passive: true });
    segSwitch.addEventListener("pointerleave", () => { sgLens = false; if (!sgRaf) { sgLast = performance.now(); sgRaf = requestAnimationFrame(tickSeg); } });
    segSwitch.addEventListener("pointerdown", () => { sgLens = true; if (!sgRaf) { sgLast = performance.now(); sgRaf = requestAnimationFrame(tickSeg); } });
    window.addEventListener("pointerup", () => { if (sgLens) { sgLens = false; if (!sgRaf) { sgLast = performance.now(); sgRaf = requestAnimationFrame(tickSeg); } } });
  }

  srcBtns.forEach((b) => b.addEventListener("click", () => {
    activeSource = b.getAttribute("data-gallery-src") || "live";
    srcBtns.forEach((x) => {
      const act = x === b;
      x.classList.toggle("active", act);
      x.setAttribute("aria-pressed", String(act));
    });
    syncSegThumb();
    if (shotFilterCtrl) shotFilterCtrl.clear();
    else syncGallery(true);
  }));
  if (shotCards.length) syncGallery(false);

  const stepRail = (dir) => {
    if (!shotsRail) return;
    const dist = Math.max(260, Math.round(shotsRail.clientWidth * 0.72));
    shotsRail.scrollBy({ left: dir * dist, behavior: isReduced() ? "auto" : "smooth" });
  };
  if (shotsPrev) shotsPrev.addEventListener("click", () => stepRail(-1));
  if (shotsNext) shotsNext.addEventListener("click", () => stepRail(1));

  /* ------------------------------------------------------------------
     8. Lightbox Modal (Gallery, Hero Bento, View Map — Swipe + Arrows)
     ------------------------------------------------------------------ */
  const lb = document.getElementById("lightbox");
  const lbImg = document.getElementById("lightboxImg");
  const lbCap = document.getElementById("lightboxCap");
  const lbTitle = document.getElementById("lightboxTitle");
  const lbSub = document.getElementById("lightboxSub");
  const lbCounter = document.getElementById("lightboxCounter");
  const lbClose = document.getElementById("lightboxClose");
  const lbPrev = document.getElementById("lightboxPrev");
  const lbNext = document.getElementById("lightboxNext");
  let lbItems = [];
  let lbIdx = 0;
  let lbOpener = null;

  const renderLb = () => {
    if (!lbImg || !lbItems.length) return;
    const cur = lbItems[lbIdx];
    lbImg.src = cur.src;
    lbImg.alt = cur.title || "AUNIX preview";
    if (lbTitle) lbTitle.textContent = cur.title || "";
    if (lbSub) lbSub.textContent = cur.sub || "";
    if (lbCap) lbCap.hidden = !(cur.title || cur.sub);
    if (lbCounter) {
      lbCounter.hidden = lbItems.length <= 1;
      lbCounter.textContent = (lbIdx + 1) + " / " + lbItems.length;
    }
    if (lbPrev) lbPrev.hidden = lbItems.length <= 1;
    if (lbNext) lbNext.hidden = lbItems.length <= 1;
  };
  const openLb = (items, index, opener) => {
    if (!lb || !items.length) return;
    lbItems = items;
    lbIdx = Math.max(0, Math.min(items.length - 1, index || 0));
    lbOpener = opener || document.activeElement;
    renderLb();
    lb.hidden = false;
    lb.setAttribute("aria-hidden", "false");
    document.body.style.overflow = "hidden";
    if (lbClose) requestAnimationFrame(() => lbClose.focus());
  };
  const closeLb = () => {
    if (!lb || lb.hidden) return;
    lb.hidden = true;
    lb.setAttribute("aria-hidden", "true");
    if (!document.body.classList.contains("menu-open")) document.body.style.overflow = "";
    if (lbOpener && lbOpener.focus) lbOpener.focus();
  };
  const moveLb = (dir) => {
    if (lbItems.length <= 1) return;
    lbIdx = (lbIdx + dir + lbItems.length) % lbItems.length;
    renderLb();
  };

  if (lbClose) lbClose.addEventListener("click", closeLb);
  if (lbPrev) lbPrev.addEventListener("click", () => moveLb(-1));
  if (lbNext) lbNext.addEventListener("click", () => moveLb(1));
  if (lb) {
    lb.addEventListener("click", (e) => { if (e.target === lb) closeLb(); });
    let startX = 0;
    lb.addEventListener("touchstart", (e) => { if (e.touches[0]) startX = e.touches[0].clientX; }, { passive: true });
    lb.addEventListener("touchend", (e) => {
      if (!e.changedTouches[0]) return;
      const dx = e.changedTouches[0].clientX - startX;
      if (Math.abs(dx) > 48) moveLb(dx < 0 ? 1 : -1);
    }, { passive: true });
    document.addEventListener("keydown", (e) => {
      if (lb.hidden) return;
      if (e.key === "Escape") closeLb();
      else if (e.key === "ArrowLeft") moveLb(-1);
      else if (e.key === "ArrowRight") moveLb(1);
      else if (e.key === "Tab") {
        const focusables = [lbClose, lbPrev, lbNext].filter((el) => el && !el.hidden);
        if (!focusables.length) return;
        const first = focusables[0], last = focusables[focusables.length - 1];
        if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); }
        else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
      }
    });
  }

  shotCards.forEach((card) => {
    card.addEventListener("click", () => {
      const visible = shotCards.filter((c) => !c.hidden);
      const items = visible.map((c) => {
        const img = c.querySelector("img");
        const st = c.querySelector(".shot-cap strong");
        const sp = c.querySelector(".shot-cap span");
        return {
          src: (img && (img.getAttribute("data-full-src") || img.src)) || "",
          title: st ? st.textContent : "",
          sub: sp ? sp.textContent : ""
        };
      });
      openLb(items, Math.max(0, visible.indexOf(card)), card);
    });
  });

  document.querySelectorAll("[data-lb-src]").forEach((el) => {
    el.addEventListener("click", (e) => {
      if (el.tagName === "A") e.preventDefault();
      openLb([{
        src: el.getAttribute("data-lb-src"),
        title: el.getAttribute("data-lb-title") || "",
        sub: el.getAttribute("data-lb-sub") || ""
      }], 0, el);
    });
  });

  document.querySelectorAll("[data-map-src]").forEach((btn) => {
    btn.addEventListener("click", () => {
      openLb([{
        src: btn.getAttribute("data-map-src"),
        title: btn.getAttribute("data-map-title") || "",
        sub: btn.getAttribute("data-map-sub") || ""
      }], 0, btn);
    });
  });

  const viewMapDetails = document.getElementById("viewMapDetails");
  const openMapIfHash = () => {
    if (viewMapDetails && (location.hash === "#view-map" || location.hash === "#viewMapDetails")) viewMapDetails.open = true;
  };
  openMapIfHash();
  window.addEventListener("hashchange", openMapIfHash);

  /* ------------------------------------------------------------------
     9. Copy Feedback, Double-Tap Guard & ABI Helper
     ------------------------------------------------------------------ */
  const tapGuard = new WeakMap();
  const isRapidTap = (el, ms) => {
    const now = Date.now();
    const prev = tapGuard.get(el) || 0;
    if (now - prev < ms) return true;
    tapGuard.set(el, now);
    return false;
  };

  document.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("[data-copy]");
    if (!btn || isRapidTap(btn, 450)) return;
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
    announce(ok ? "Copied to clipboard." : "Could not copy automatically.");
    setTimeout(() => {
      btn.classList.remove("is-copied", "is-copy-fail");
      if (label) label.textContent = orig; else btn.textContent = orig;
    }, 1800);
  });

  document.querySelectorAll("[data-dl-btn]").forEach((a) => {
    a.addEventListener("click", (ev) => {
      if (isRapidTap(a, 600)) { ev.preventDefault(); return; }
      track("download_click", { url: a.getAttribute("href") || "" });
      a.classList.add("is-done");
      const sp = a.querySelector("span");
      const orig = sp ? sp.textContent : "";
      if (sp) sp.textContent = "Starting download...";
      setTimeout(() => { a.classList.remove("is-done"); if (sp) sp.textContent = orig; }, 2400);
    });
  });

  const abiNotes = {
    "arm64-v8a": ["Most modern 64-bit ARM phones use ", "arm64-v8a", " for the smallest download."],
    "universal": ["", "Universal", " bundles all 4 Android CPU architectures in one APK — ideal if unsure."],
    "armeabi-v7a": ["Older 32-bit ARM phones use ", "armeabi-v7a", ". See Other CPU builds below."],
    "x86_64": ["Chromebooks and most Android emulators use ", "x86_64", ". See Other CPU builds below."]
  };
  const abiPicks = document.querySelectorAll("[data-abi-pick]");
  const abiAdvice = document.getElementById("abiAdvice");
  const abiDetectedNote = document.getElementById("abiDetectedNote");
  const otherAbis = document.getElementById("otherAbis");
  const selectAbi = (key) => {
    const matchBtn = Array.from(abiPicks).find((x) => x.getAttribute("data-abi-pick") === key);
    if (!matchBtn) return;
    abiPicks.forEach((x) => x.classList.toggle("active", x === matchBtn));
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
  };
  abiPicks.forEach((btn) => btn.addEventListener("click", () => selectAbi(btn.getAttribute("data-abi-pick") || "arm64-v8a")));
  if (abiDetectedNote && /Android/i.test(navigator.userAgent || "")) {
    const ua = navigator.userAgent || "";
    const hint = /x86_64|amd64/i.test(ua) ? "x86_64" : /aarch64|arm64/i.test(ua) ? "arm64-v8a" : "";
    if (hint) {
      abiDetectedNote.textContent = "Detected: " + hint;
      abiDetectedNote.hidden = false;
      selectAbi(hint);
    }
  }

  /* ------------------------------------------------------------------
     10. Live version.json & GitHub Releases API Hydration
     ------------------------------------------------------------------ */
  const fmtMb = (b) => (Number(b || 0) / (1024 * 1024)).toFixed(1) + " MB";
  const shortSha = (s) => (s && s.length > 16) ? s.slice(0, 8) + "\u2026" + s.slice(-6) : s;
  const fmtDate = (iso) => {
    const d = new Date(iso);
    return isNaN(d.getTime()) ? "" : d.toLocaleDateString("en-GB", { day: "2-digit", month: "short", year: "numeric" });
  };
  const safeHttps = (u) => typeof u === "string" && /^https:\/\/github\.com\//.test(u);
  const notesListEl = document.getElementById("releaseNotesList");
  const verNoteEl = document.getElementById("versionFetchNote");

  if (document.querySelector("[data-ver-label]") && window.fetch) {
    fetch("./version.json", { cache: "no-cache" })
      .then((r) => { if (!r.ok) throw new Error("HTTP " + r.status); return r.text(); })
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
            li.innerHTML = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m5 12 4.5 4.5L19 7"/></svg>';
            const sp = document.createElement("span");
            sp.textContent = String(line);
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
          document.querySelectorAll("[data-univ-sha-short]").forEach((el) => { el.textContent = shortSha(m.sha256); });
          document.querySelectorAll("[data-univ-sha-copy]").forEach((el) => { el.setAttribute("data-copy", m.sha256); });
        }
      })
      .catch(() => { if (verNoteEl) verNoteEl.hidden = false; });
  }

  const liveRelEl = document.getElementById("liveReleasesInfo");
  const relHistEl = document.getElementById("releaseHistoryList");
  const relFullEl = document.getElementById("releasesFullList");
  const relHistStatus = document.getElementById("relHistoryStatus");
  const relHistSkel = document.getElementById("relHistorySkel");
  if ((liveRelEl || relHistEl || relFullEl) && window.fetch) {
    if (relHistSkel) relHistSkel.hidden = false;
    fetch("https://api.github.com/repos/yuan-desu-ultea/Y-Play/releases?per_page=100")
      .then((r) => (r.ok ? r.json() : null))
      .then((list) => {
        if (!Array.isArray(list) || !list.length) return;
        const pub = list.filter((x) => !x.draft);
        if (liveRelEl) {
          let total = 0;
          pub.forEach((rel) => { (rel.assets || []).forEach((a) => { total += Number(a.download_count || 0); }); });
          liveRelEl.textContent = pub.length + " releases \u00b7 " + total.toLocaleString() + " downloads";
        }
        const renderRows = (target, rows) => {
          target.textContent = "";
          rows.forEach((rel) => {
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
            target.appendChild(row);
          });
        };
        if (relHistEl && pub.length) renderRows(relHistEl, pub.slice(0, 8));
        if (relFullEl && pub.length) renderRows(relFullEl, pub);
        if (relHistStatus) {
          relHistStatus.textContent = "Synced live from GitHub Releases API (" + pub.length + " releases). ";
          const allLink = document.createElement("a");
          allLink.href = "https://github.com/yuan-desu-ultea/Y-Play/releases";
          allLink.textContent = "View on GitHub \u2192";
          relHistStatus.appendChild(allLink);
        }
      })
      .catch(() => {})
      .finally(() => { if (relHistSkel) relHistSkel.hidden = true; });
  }

  /* ------------------------------------------------------------------
     11. FAQ Search, Multi-Select Filter, Quick Chips & ?q=
     ------------------------------------------------------------------ */
  const faqInput = document.getElementById("faqSearch");
  const faqClear = document.getElementById("faqClear");
  const faqGroups = document.querySelectorAll(".faq-group");
  const faqCount = document.getElementById("faqCount");
  const faqEmpty = document.getElementById("faqEmpty");
  const faqPills = Array.from(document.querySelectorAll("[data-faq-cat]"));
  const faqCatClear = document.getElementById("faqCatClear");
  const faqChips = document.querySelectorAll("[data-faq-chip]");

  const origTitles = new Map();
  document.querySelectorAll(".faq-group .faq-item summary > span:first-child").forEach((sp) => origTitles.set(sp, sp.textContent || ""));
  function highlightSpan(sp, q) {
    const raw = sp.dataset.i18nText || origTitles.get(sp) || sp.textContent || "";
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

  let activeFaqCats = new Set();
  function applyFaq() {
    if (!faqGroups.length) return;
    const q = (faqInput ? faqInput.value : "").trim().toLowerCase();
    if (faqClear) faqClear.classList.toggle("show", q.length > 0);
    let visible = 0;
    faqGroups.forEach((group) => {
      const cat = group.getAttribute("data-group");
      const catOk = activeFaqCats.size === 0 || activeFaqCats.has(cat);
      let gv = 0;
      group.querySelectorAll(".faq-item").forEach((item) => {
        const ts = item.querySelector("summary > span:first-child");
        const enRef = ts && ts.dataset.enOrig ? ts.dataset.enOrig.toLowerCase() : "";
        const show = catOk && (!q || (item.textContent || "").toLowerCase().includes(q) || enRef.includes(q));
        item.hidden = !show;
        if (ts) highlightSpan(ts, show ? q : "");
        if (show) { gv++; visible++; if (q) item.open = true; }
      });
      group.hidden = gv === 0;
    });
    if (faqCount) {
      faqCount.textContent = (q || activeFaqCats.size > 0)
        ? visible + (visible === 1 ? " match" : " matches") + (activeFaqCats.size > 1 ? " (" + activeFaqCats.size + " topics)" : "")
        : visible + " answers";
    }
    if (faqEmpty) faqEmpty.hidden = visible > 0;
  }
  window.AUNIX_FAQ_REFRESH = applyFaq;

  const faqFilterCtrl = faqPills.length ? createMultiFilter(faqPills, "data-faq-cat", faqCatClear, (set) => {
    activeFaqCats = set;
    applyFaq();
  }) : null;
  if (faqInput) {
    const uq = new URLSearchParams(location.search).get("q");
    if (uq) faqInput.value = uq;
    faqInput.addEventListener("input", applyFaq);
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
    if (faqFilterCtrl) faqFilterCtrl.clear(); else applyFaq();
    faqInput.focus();
  }));
  const resetBtn = document.getElementById("faqReset");
  if (resetBtn && faqInput) resetBtn.addEventListener("click", () => {
    faqInput.value = "";
    if (faqFilterCtrl) faqFilterCtrl.clear(); else applyFaq();
    faqInput.focus();
  });
  applyFaq();

  /* ------------------------------------------------------------------
     12. Hold-to-Confirm & Real-Time Feedback Validation
     ------------------------------------------------------------------ */
  function setupHoldButton(btn, durationMs, onConfirm) {
    if (!btn) return;
    const fill = btn.querySelector(".hold-fill");
    const label = btn.querySelector("span:not(.hold-fill)");
    const origText = label ? label.textContent : "";
    let raf = 0, active = false, startTs = 0, kbHolding = false;
    const reset = (keep) => {
      active = false; kbHolding = false; cancelAnimationFrame(raf);
      btn.classList.remove("is-holding");
      if (!keep) { if (fill) fill.style.width = "0%"; if (label) label.textContent = origText; }
    };
    const finish = () => {
      reset(true);
      if (fill) fill.style.width = "100%";
      btn.classList.add("is-confirmed");
      if (label) label.textContent = "Cleared";
      onConfirm();
      setTimeout(() => { btn.classList.remove("is-confirmed"); if (fill) fill.style.width = "0%"; if (label) label.textContent = origText; }, 1400);
    };
    const start = () => {
      if (active) return;
      active = true; startTs = performance.now();
      btn.classList.add("is-holding");
      if (label) label.textContent = "Keep holding...";
      const tick = (now) => {
        if (!active) return;
        const pct = Math.min(1, (now - startTs) / durationMs);
        if (fill) fill.style.width = (pct * 100).toFixed(1) + "%";
        if (pct >= 1) { finish(); return; }
        raf = requestAnimationFrame(tick);
      };
      raf = requestAnimationFrame(tick);
    };
    btn.addEventListener("pointerdown", (e) => { if (e.button === 0 || e.pointerType !== "mouse") start(); });
    btn.addEventListener("pointerup", () => { if (active) reset(false); });
    btn.addEventListener("pointerleave", () => { if (active && !kbHolding) reset(false); });
    btn.addEventListener("pointercancel", () => { if (active) reset(false); });
    btn.addEventListener("keydown", (e) => { if ((e.key === " " || e.key === "Enter") && !e.repeat) { e.preventDefault(); kbHolding = true; start(); } });
    btn.addEventListener("keyup", (e) => { if (e.key === " " || e.key === "Enter") { if (active) reset(false); } });
  }

  const fbCatBtns = document.querySelectorAll("[data-fb-cat]");
  const fbDevice = document.getElementById("fbDevice");
  const fbMessage = document.getElementById("fbMessage");
  const fbDeviceHint = document.getElementById("fbDeviceHint");
  const fbMsgHint = document.getElementById("fbMsgHint");
  const fbMsgCount = document.getElementById("fbMsgCount");
  const fbSubmit = document.getElementById("fbSubmitBtn");
  const fbCopy = document.getElementById("fbCopyBtn");
  const fbClearHold = document.getElementById("fbClearHold");
  const fbStatus = document.getElementById("fbStatus");

  if (fbSubmit && fbDevice && fbMessage) {
    let fbCat = "Review";
    const MIN_MSG = 10;
    const validate = (force) => {
      const dev = fbDevice.value.trim();
      const msg = fbMessage.value.trim();
      if (fbMsgCount) fbMsgCount.textContent = fbMessage.value.length + " / 1200";
      if (dev.length >= 4) {
        fbDevice.classList.add("is-valid");
        if (fbDeviceHint) { fbDeviceHint.textContent = "Device context attached."; fbDeviceHint.className = "field-hint is-ok"; }
      } else {
        fbDevice.classList.remove("is-valid");
        if (fbDeviceHint) { fbDeviceHint.textContent = "Optional: device model & Android version."; fbDeviceHint.className = "field-hint"; }
      }
      if (msg.length >= MIN_MSG) {
        fbMessage.classList.add("is-valid"); fbMessage.classList.remove("is-invalid");
        fbMessage.setAttribute("aria-invalid", "false");
        if (fbMsgHint) { fbMsgHint.textContent = "Ready to submit on GitHub."; fbMsgHint.className = "field-hint is-ok"; }
        return true;
      }
      fbMessage.classList.remove("is-valid");
      const warn = force || (msg.length > 0 && msg.length < MIN_MSG);
      fbMessage.classList.toggle("is-invalid", warn);
      fbMessage.setAttribute("aria-invalid", String(force));
      if (fbMsgHint) {
        const need = MIN_MSG - msg.length;
        fbMsgHint.textContent = msg.length === 0 ? "Write at least 10 characters." : "Add " + need + " more character" + (need === 1 ? "" : "s") + ".";
        fbMsgHint.className = "field-hint" + (warn ? " is-warn" : "");
      }
      return false;
    };
    const buildText = () => {
      const ver = (document.querySelector("[data-ver-label]") || {}).textContent || "v1.8.1-Stable";
      return "Category: " + fbCat + "\nApp Version: " + ver + "\nDevice / Android: " + (fbDevice.value.trim() || "Not specified") + "\n\nFeedback:\n" + (fbMessage.value.trim() || "(Write feedback)");
    };
    const syncHref = () => {
      const ver = (document.querySelector("[data-ver-label]") || {}).textContent || "v1.8.1-Stable";
      fbSubmit.href = "https://github.com/yuan-desu-ultea/Y-Play/issues/new?title=" + encodeURIComponent("[" + fbCat + "] AUNIX " + ver) + "&body=" + encodeURIComponent(buildText());
    };
    fbCatBtns.forEach((b) => b.addEventListener("click", () => {
      fbCat = b.getAttribute("data-fb-cat") || "Review";
      fbCatBtns.forEach((x) => { x.classList.toggle("active", x === b); x.setAttribute("aria-pressed", String(x === b)); });
      syncHref();
    }));
    fbDevice.addEventListener("input", () => { validate(false); syncHref(); });
    fbMessage.addEventListener("input", () => { validate(false); syncHref(); });
    validate(false);
    syncHref();
    fbSubmit.addEventListener("click", (e) => {
      if (!validate(true)) {
        e.preventDefault();
        fbSubmit.classList.remove("is-shake");
        void fbSubmit.offsetWidth;
        fbSubmit.classList.add("is-shake");
        fbMessage.classList.remove("is-shake");
        void fbMessage.offsetWidth;
        fbMessage.classList.add("is-shake");
        if (fbStatus) { fbStatus.textContent = "Enter at least 10 characters before submitting."; fbStatus.className = "feedback-status is-warn"; }
        fbMessage.focus();
      }
    });
    if (fbCopy) fbCopy.addEventListener("click", async () => {
      try { await navigator.clipboard.writeText(buildText()); if (fbStatus) { fbStatus.textContent = "Copied."; fbStatus.className = "feedback-status"; } }
      catch { if (fbStatus) { fbStatus.textContent = "Use Submit on GitHub."; fbStatus.className = "feedback-status is-warn"; } }
      setTimeout(() => { if (fbStatus) fbStatus.textContent = ""; }, 2000);
    });
    setupHoldButton(fbClearHold, 680, () => {
      fbDevice.value = ""; fbMessage.value = ""; validate(false); syncHref();
      if (fbStatus) { fbStatus.textContent = "Draft cleared."; fbStatus.className = "feedback-status"; }
      announce("Feedback draft cleared.");
      setTimeout(() => { if (fbStatus) fbStatus.textContent = ""; }, 1800);
    });
  }
})();
