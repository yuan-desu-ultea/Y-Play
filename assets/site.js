// AUNIX static site helpers: glass spotlight, hero 3D tilt, scroll progress, theme toggle, mobile nav, live version.json sync, gallery filter, lightbox & FAQ search.
(function () {
  "use strict";

  const root = document.documentElement;
  const THEMES = ["dark", "light", "mono"];
  const savedTheme = localStorage.getItem("yplay_site_theme");
  if (THEMES.includes(savedTheme)) {
    root.setAttribute("data-theme", savedTheme);
  } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches) {
    root.setAttribute("data-theme", "light");
  } else {
    root.setAttribute("data-theme", "dark");
  }

  const themeBtn = document.getElementById("themeToggle");
  const themeTiles = document.querySelectorAll("[data-set-theme]");
  function applyTheme(next) {
    if (!THEMES.includes(next)) next = "dark";
    root.setAttribute("data-theme", next);
    try { localStorage.setItem("yplay_site_theme", next); } catch (e) {}
    themeTiles.forEach((t) => t.classList.toggle("is-current", t.getAttribute("data-set-theme") === next));
    if (themeBtn) {
      const label = next === "dark" ? "Dark" : next === "light" ? "Light" : "Mono";
      const nxt = THEMES[(THEMES.indexOf(next) + 1) % THEMES.length];
      themeBtn.setAttribute("aria-label", `Theme: ${label} — switch to ${nxt}`);
      themeBtn.setAttribute("title", `Theme: ${label} (click for ${nxt})`);
    }
  }
  if (themeBtn) {
    themeBtn.innerHTML =
      '<span class="theme-morph" aria-hidden="true">' +
        '<svg class="ico-sun" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"/></svg>' +
        '<svg class="ico-moon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>' +
        '<svg class="ico-mono" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><circle cx="12" cy="12" r="9"/><path d="M12 3a9 9 0 0 0 0 18z" fill="currentColor"/></svg>' +
      '</span>';
    themeBtn.addEventListener("click", () => {
      const cur = root.getAttribute("data-theme") || "dark";
      applyTheme(THEMES[(THEMES.indexOf(cur) + 1) % THEMES.length]);
    });
  }
  themeTiles.forEach((btn) => {
    btn.addEventListener("click", () => applyTheme(btn.getAttribute("data-set-theme")));
  });
  applyTheme(root.getAttribute("data-theme") || "dark");

  // Top scroll progress crimson hairline + header elevation + Back-to-Top glass FAB w/ ring
  const headerEl = document.querySelector(".site-header");
  const prog = document.createElement("div");
  prog.className = "scroll-progress";
  prog.setAttribute("aria-hidden", "true");
  document.body.prepend(prog);

  const toTop = document.createElement("button");
  toTop.type = "button";
  toTop.className = "to-top";
  toTop.setAttribute("aria-label", "Back to top");
  const RING_C = 141.37; // 2*pi*22.5
  toTop.innerHTML = `<svg class="ring" viewBox="0 0 48 48" aria-hidden="true"><circle cx="24" cy="24" r="22.5" fill="none" stroke="rgba(255,92,114,0.18)" stroke-width="2.5"/><circle class="ring-prog" cx="24" cy="24" r="22.5" fill="none" stroke="#ff4553" stroke-width="2.5" stroke-linecap="round" stroke-dasharray="${RING_C}" stroke-dashoffset="${RING_C}"/></svg><svg class="arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m18 15-6-6-6 6"/></svg>`;
  document.body.appendChild(toTop);
  const ringProg = toTop.querySelector(".ring-prog");
  toTop.addEventListener("click", () => window.scrollTo({ top: 0, behavior: "smooth" }));

  const reducedEarly = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const heroDeckParallax = document.querySelector(".hero-deck");
  const floatTop = document.querySelector(".hero-float-top");
  const floatBot = document.querySelector(".hero-float-bot");
  let ticking = false;
  function updateProgress() {
    ticking = false;
    const sy = window.scrollY || 0;
    const h = document.documentElement.scrollHeight - window.innerHeight;
    const frac = h > 0 ? Math.min(1, Math.max(0, sy / h)) : 0;
    prog.style.width = (frac * 100).toFixed(2) + "%";
    if (headerEl) headerEl.classList.toggle("is-scrolled", sy > 24);
    toTop.classList.toggle("show", sy > 420);
    if (ringProg) ringProg.style.strokeDashoffset = (RING_C * (1 - frac)).toFixed(2);
    if (!reducedEarly && sy < 1000 && window.innerWidth > 960) {
      if (heroDeckParallax) heroDeckParallax.style.transform = `translate3d(0, ${(sy * 0.08).toFixed(1)}px, 0)`;
      if (floatTop) floatTop.style.marginTop = `${(-sy * 0.06).toFixed(1)}px`;
      if (floatBot) floatBot.style.marginBottom = `${(sy * 0.05).toFixed(1)}px`;
    } else if (heroDeckParallax) {
      heroDeckParallax.style.transform = "";
    }
  }
  window.addEventListener("scroll", () => {
    if (!ticking) { ticking = true; requestAnimationFrame(updateProgress); }
  }, { passive: true });
  updateProgress();

  // Mobile nav drawer + outside-click close
  const reduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const menuBtn = document.getElementById("menuToggle");
  const navLinks = document.getElementById("navLinks");
  if (menuBtn && navLinks) {
    const closeMenu = () => {
      navLinks.classList.remove("open");
      menuBtn.classList.remove("is-open");
      menuBtn.setAttribute("aria-expanded", "false");
    };
    menuBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      const open = navLinks.classList.toggle("open");
      menuBtn.classList.toggle("is-open", open);
      menuBtn.setAttribute("aria-expanded", String(open));
    });
    navLinks.querySelectorAll("a").forEach((a) => a.addEventListener("click", closeMenu));
    document.addEventListener("click", (e) => {
      if (navLinks.classList.contains("open") && !navLinks.contains(e.target) && !menuBtn.contains(e.target)) {
        closeMenu();
      }
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") closeMenu();
    });
  }

  // Sliding glass indicator inside segmented desktop nav + scroll-spy
  if (navLinks) {
    const items = Array.from(navLinks.querySelectorAll("a:not(.btn)"));
    let indicator = navLinks.querySelector(".nav-indicator");
    if (!indicator && items.length) {
      indicator = document.createElement("span");
      indicator.className = "nav-indicator";
      indicator.setAttribute("aria-hidden", "true");
      navLinks.prepend(indicator);
    }
    const moveIndicator = (target) => {
      if (!indicator || !target || window.innerWidth <= 720) {
        if (indicator) indicator.style.opacity = "0";
        return;
      }
      const navRect = navLinks.getBoundingClientRect();
      const r = target.getBoundingClientRect();
      indicator.style.width = r.width.toFixed(1) + "px";
      indicator.style.transform = `translateX(${(r.left - navRect.left - 4).toFixed(1)}px)`;
      indicator.style.opacity = "1";
    };
    const getActive = () =>
      items.find((a) => a.classList.contains("is-active")) ||
      items.find((a) => a.getAttribute("aria-current") === "page") ||
      items[0];
    requestAnimationFrame(() => moveIndicator(getActive()));
    window.addEventListener("resize", () => moveIndicator(getActive()));
    items.forEach((a) => {
      a.addEventListener("mouseenter", () => moveIndicator(a));
      a.addEventListener("focus", () => moveIndicator(a));
      a.addEventListener("click", () => {
        items.forEach((x) => x.classList.remove("is-active"));
        a.classList.add("is-active");
        moveIndicator(a);
      });
    });
    navLinks.addEventListener("mouseleave", () => moveIndicator(getActive()));
    const sectionIds = ["features", "view-map", "screenshots", "download"];
    const sections = sectionIds.map((id) => document.getElementById(id)).filter(Boolean);
    if (sections.length && "IntersectionObserver" in window) {
      const navSpy = new IntersectionObserver(
        (entries) => {
          if (window.scrollY < 260) {
            items.forEach((x) => x.classList.remove("is-active"));
            moveIndicator(getActive());
            return;
          }
          const vis = entries.find((en) => en.isIntersecting);
          if (vis) {
            const match = items.find((a) => a.getAttribute("href") === "#" + vis.target.id);
            if (match) {
              items.forEach((x) => x.classList.remove("is-active"));
              match.classList.add("is-active");
              moveIndicator(match);
            }
          }
        },
        { rootMargin: "-30% 0px -55% 0px" }
      );
      sections.forEach((s) => navSpy.observe(s));
      window.addEventListener("scroll", () => {
        if (window.scrollY < 240) {
          items.forEach((x) => x.classList.remove("is-active"));
          moveIndicator(getActive());
        }
      }, { passive: true });
    }
  }

  // Real Stacked Card-Swipe Hero Deck (drag + tilt fling + fan promotion + auto-advance)
  const deck = document.getElementById("heroDeck");
  const stackEl = document.getElementById("cardStack");
  if (deck && stackEl) {
    const cards = Array.from(stackEl.querySelectorAll(".stack-card"));
    const dotsWrap = document.getElementById("deckDots");
    const lbl = document.getElementById("deckLabel");
    const prevBtn = deck.querySelector(".deck-prev");
    const nextBtn = deck.querySelector(".deck-next");
    const N = cards.length;
    let cur = 0;
    let dragging = false;
    let animating = false;
    let startX = 0;
    let deltaX = 0;
    let paused = false;

    const dots = dotsWrap
      ? cards.map((c, i) => {
          const b = document.createElement("button");
          b.type = "button";
          b.className = "deck-dot" + (i === 0 ? " active" : "");
          b.setAttribute("aria-label", "Show " + (c.dataset.label || "card " + (i + 1)));
          b.addEventListener("click", () => {
            if (i === cur || animating) return;
            swipeTo(i, i > cur ? -1 : 1);
          });
          dotsWrap.appendChild(b);
          return b;
        })
      : [];

    function applyPositions() {
      cards.forEach((c, i) => {
        c.style.transform = "";
        c.style.opacity = "";
        c.classList.remove("is-dragging", "is-fling-left", "is-fling-right");
        const d = (i - cur + N) % N;
        if (d === 0) c.setAttribute("data-pos", "0");
        else if (d === 1) c.setAttribute("data-pos", "1");
        else if (d === 2) c.setAttribute("data-pos", "2");
        else c.setAttribute("data-pos", "back");
      });
      dots.forEach((d, i) => d.classList.toggle("active", i === cur));
      if (lbl) lbl.textContent = cards[cur].dataset.label || "";
    }

    function swipeTo(nextIdx, dir = -1) {
      if (animating) return;
      animating = true;
      const topCard = cards[cur];
      const nextCard = cards[nextIdx];
      topCard.classList.remove("is-dragging");
      topCard.classList.add(dir < 0 ? "is-fling-left" : "is-fling-right");
      // Immediately promote cards underneath so they spring forward smoothly!
      cur = ((nextIdx % N) + N) % N;
      cards.forEach((c, i) => {
        if (c === topCard) return;
        c.style.transform = "";
        c.style.opacity = "";
        c.classList.remove("is-dragging");
        const d = (i - cur + N) % N;
        if (d === 0) c.setAttribute("data-pos", "0");
        else if (d === 1) c.setAttribute("data-pos", "1");
        else if (d === 2) c.setAttribute("data-pos", "2");
        else c.setAttribute("data-pos", "back");
      });
      if (nextCard) {
        dots.forEach((d, i) => d.classList.toggle("active", i === cur));
        if (lbl) lbl.textContent = cards[cur].dataset.label || "";
      }
      setTimeout(() => {
        topCard.classList.remove("is-fling-left", "is-fling-right");
        topCard.setAttribute("data-pos", "back");
        topCard.style.transform = "";
        topCard.style.opacity = "";
        animating = false;
      }, 420);
    }

    if (prevBtn) prevBtn.addEventListener("click", () => swipeTo((cur - 1 + N) % N, 1));
    if (nextBtn) nextBtn.addEventListener("click", () => swipeTo((cur + 1) % N, -1));

    stackEl.addEventListener("pointerdown", (e) => {
      if (animating) return;
      dragging = true;
      paused = true;
      deck.classList.add("is-paused");
      startX = e.clientX;
      deltaX = 0;
      stackEl.setPointerCapture(e.pointerId);
      cards[cur].classList.add("is-dragging");
    });
    stackEl.addEventListener("pointermove", (e) => {
      if (!dragging) return;
      deltaX = e.clientX - startX;
      const rot = (deltaX * 0.065).toFixed(2);
      const lift = (Math.abs(deltaX) * 0.07).toFixed(1);
      cards[cur].style.transform = `translate3d(${deltaX.toFixed(1)}px, ${lift}px, 0) rotate(${rot}deg)`;
      const next = cards[(cur + 1) % N];
      if (next) {
        const p = Math.min(1, Math.abs(deltaX) / 140);
        next.classList.add("is-dragging");
        next.style.transform = `translate3d(${(38 * (1 - p)).toFixed(1)}px, ${(14 * (1 - p)).toFixed(1)}px, 0) rotate(${(6 * (1 - p)).toFixed(2)}deg) scale(${(0.92 + 0.08 * p).toFixed(3)})`;
        next.style.opacity = (0.86 + 0.14 * p).toFixed(2);
      }
    });
    const finishDrag = () => {
      if (!dragging) return;
      dragging = false;
      paused = false;
      deck.classList.remove("is-paused");
      const next = cards[(cur + 1) % N];
      if (next) { next.classList.remove("is-dragging"); next.style.transform = ""; next.style.opacity = ""; }
      cards[cur].classList.remove("is-dragging");
      if (Math.abs(deltaX) > 64) {
        swipeTo(deltaX < 0 ? (cur + 1) % N : (cur - 1 + N) % N, deltaX < 0 ? -1 : 1);
      } else {
        cards[cur].style.transform = "";
      }
      deltaX = 0;
    };
    stackEl.addEventListener("pointerup", finishDrag);
    stackEl.addEventListener("pointercancel", finishDrag);

    deck.addEventListener("mouseenter", () => { paused = true; deck.classList.add("is-paused"); });
    deck.addEventListener("mouseleave", () => { paused = false; deck.classList.remove("is-paused"); });
    if (!reduced) {
      setInterval(() => { if (!paused && !animating && !document.hidden) swipeTo((cur + 1) % N, -1); }, 4500);
    }
    applyPositions();
  }

  // Pointer-tracking glass spotlight sheen on cards + subtle hero phone tilt (fine pointers only)
  const canHover = window.matchMedia && window.matchMedia("(hover: hover) and (pointer: fine)").matches;
  if (canHover && !reduced) {
    document.querySelectorAll(".card, .dl-card").forEach((el) => {
      el.addEventListener("pointermove", (e) => {
        const r = el.getBoundingClientRect();
        el.style.setProperty("--mx", (e.clientX - r.left).toFixed(1) + "px");
        el.style.setProperty("--my", (e.clientY - r.top).toFixed(1) + "px");
      });
    });

    const heroVisual = document.querySelector(".hero-visual");
    const phoneMain = document.querySelector(".phone-main");
    if (heroVisual && phoneMain) {
      heroVisual.addEventListener("pointermove", (e) => {
        const r = heroVisual.getBoundingClientRect();
        const nx = (e.clientX - r.left) / r.width - 0.5;
        const ny = (e.clientY - r.top) / r.height - 0.5;
        phoneMain.style.transform = `rotateY(${(nx * 10).toFixed(2)}deg) rotateX(${(-ny * 8).toFixed(2)}deg)`;
      });
      heroVisual.addEventListener("pointerleave", () => {
        phoneMain.style.transform = "";
      });
    }
  }

  // Copy buttons (SHA-256 & deep links)
  document.addEventListener("click", async (ev) => {
    const btn = ev.target.closest("[data-copy]");
    if (!btn) return;
    const val = btn.getAttribute("data-copy") || "";
    const orig = btn.textContent;
    try {
      await navigator.clipboard.writeText(val);
      btn.textContent = "Copied";
    } catch {
      const ta = document.createElement("textarea");
      ta.value = val;
      ta.style.position = "fixed";
      ta.style.opacity = "0";
      document.body.appendChild(ta);
      ta.select();
      document.execCommand("copy");
      ta.remove();
      btn.textContent = "Copied";
    }
    setTimeout(() => { btn.textContent = orig; }, 1600);
  });

  // Hydrate live version.json so download sizes/links never go stale
  function fmtMb(bytes) {
    return (Number(bytes || 0) / (1024 * 1024)).toFixed(1) + " MB";
  }
  const hasDl = document.querySelector("[data-ver-label]");
  if (hasDl && window.fetch) {
    fetch("./version.json", { cache: "no-cache" })
      .then((r) => (r.ok ? r.text() : null))
      .then((txt) => {
        if (!txt) return;
        const m = JSON.parse(txt.replace(/^\uFEFF/, ""));
        if (!m || !m.versionName) return;
        document.querySelectorAll("[data-ver-label]").forEach((el) => { el.textContent = "v" + m.versionName; });
        document.querySelectorAll("[data-ver-code]").forEach((el) => { el.textContent = "Build " + m.versionCode; });
        const arm = m.abiUrls && m.abiUrls["arm64-v8a"];
        if (arm) {
          document.querySelectorAll("[data-arm-size]").forEach((el) => { el.textContent = fmtMb(arm.sizeBytes); });
          document.querySelectorAll("[data-arm-url]").forEach((el) => { el.href = arm.url; });
          document.querySelectorAll("[data-arm-sha]").forEach((el) => { el.textContent = arm.sha256; });
          document.querySelectorAll("[data-arm-sha-copy]").forEach((el) => { el.setAttribute("data-copy", arm.sha256); });
        }
        if (m.apkUrl) {
          document.querySelectorAll("[data-univ-size]").forEach((el) => { el.textContent = fmtMb(m.sizeBytes); });
          document.querySelectorAll("[data-univ-url]").forEach((el) => { el.href = m.apkUrl; });
          document.querySelectorAll("[data-univ-sha]").forEach((el) => { el.textContent = m.sha256; });
          document.querySelectorAll("[data-univ-sha-copy]").forEach((el) => { el.setAttribute("data-copy", m.sha256); });
        }
      })
      .catch(() => {});
  }

  // Screenshots Auto-Slide Carousel + Category Filter + Lightbox
  const galBtns = document.querySelectorAll("[data-shot-filter]");
  const shotCards = document.querySelectorAll("[data-shot-cat]");
  const shotsRail = document.getElementById("shotsRail");
  const shotsPrev = document.getElementById("shotsPrev");
  const shotsNext = document.getElementById("shotsNext");
  const shotsToggle = document.getElementById("shotsToggle");
  let shotsAuto = !reduced;
  let shotsHover = false;

  const updateToggleIcon = () => {
    if (!shotsToggle) return;
    shotsToggle.setAttribute("aria-pressed", String(!shotsAuto));
    shotsToggle.classList.toggle("is-paused", !shotsAuto);
    shotsToggle.setAttribute("aria-label", shotsAuto ? "Pause auto-slide" : "Resume auto-slide");
    shotsToggle.innerHTML = shotsAuto
      ? '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4" height="14" rx="1.2"/><rect x="14" y="5" width="4" height="14" rx="1.2"/></svg>'
      : '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M7 4.8v14.4a1 1 0 0 0 1.5.86l11.6-7.2a1 1 0 0 0 0-1.72L8.5 3.94A1 1 0 0 0 7 4.8z"/></svg>';
  };
  const stepShots = (dir = 1) => {
    if (!shotsRail) return;
    const firstVis = Array.from(shotCards).find((c) => !c.hidden);
    const step = firstVis ? firstVis.getBoundingClientRect().width + 16 : 280;
    const maxScroll = Math.max(0, shotsRail.scrollWidth - shotsRail.clientWidth);
    if (maxScroll < 8) return;
    let next = shotsRail.scrollLeft + dir * step;
    if (dir > 0 && shotsRail.scrollLeft >= maxScroll - 8) next = 0;
    if (dir < 0 && shotsRail.scrollLeft <= 8) next = maxScroll;
    shotsRail.scrollTo({ left: next, behavior: "smooth" });
  };
  if (shotsPrev) shotsPrev.addEventListener("click", () => stepShots(-1));
  if (shotsNext) shotsNext.addEventListener("click", () => stepShots(1));
  if (shotsToggle) {
    updateToggleIcon();
    shotsToggle.addEventListener("click", () => {
      shotsAuto = !shotsAuto;
      updateToggleIcon();
    });
  }
  if (shotsRail) {
    shotsRail.addEventListener("mouseenter", () => { shotsHover = true; });
    shotsRail.addEventListener("mouseleave", () => { shotsHover = false; });
    shotsRail.addEventListener("pointerdown", () => { shotsHover = true; });
    shotsRail.addEventListener("pointerup", () => { setTimeout(() => { shotsHover = false; }, 1200); });
    if (!reduced) {
      setInterval(() => {
        if (shotsAuto && !shotsHover && !document.hidden) stepShots(1);
      }, 3600);
    }
  }
  galBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      const cat = btn.getAttribute("data-shot-filter");
      galBtns.forEach((b) => b.classList.toggle("active", b === btn));
      shotCards.forEach((card) => {
        card.hidden = !(cat === "all" || card.getAttribute("data-shot-cat") === cat);
      });
      if (shotsRail) shotsRail.scrollTo({ left: 0, behavior: "smooth" });
    });
  });

  const lightbox = document.getElementById("lightbox");
  const lightboxImg = document.getElementById("lightboxImg");
  const lightboxCap = document.getElementById("lightboxCap");
  const lightboxTitle = document.getElementById("lightboxTitle");
  const lightboxSub = document.getElementById("lightboxSub");
  const lightboxClose = document.getElementById("lightboxClose");
  function openPreview(src, alt, title, sub) {
    if (!lightbox || !lightboxImg) return;
    lightboxImg.src = src;
    lightboxImg.alt = alt || title || "AUNIX preview";
    if (lightboxCap && lightboxTitle && lightboxSub) {
      if (title) {
        lightboxTitle.textContent = title;
        lightboxSub.textContent = sub || "";
        lightboxCap.hidden = false;
      } else {
        lightboxCap.hidden = true;
      }
    }
    lightbox.hidden = false;
    document.body.style.overflow = "hidden";
  }
  function closeLightbox() {
    if (!lightbox) return;
    lightbox.hidden = true;
    document.body.style.overflow = "";
  }
  if (lightbox && lightboxImg) {
    shotCards.forEach((card) => {
      card.addEventListener("click", () => {
        const img = card.querySelector("img");
        const st = card.querySelector("strong");
        const sp = card.querySelector(".shot-cap span");
        if (!img) return;
        openPreview(img.currentSrc || img.src, img.alt, st && st.textContent, sp && sp.textContent);
      });
    });
    document.querySelectorAll("[data-map-src]").forEach((node) => {
      node.addEventListener("click", () => {
        openPreview(
          node.getAttribute("data-map-src"),
          node.getAttribute("data-map-title"),
          node.getAttribute("data-map-title"),
          node.getAttribute("data-map-sub")
        );
      });
    });
    lightbox.addEventListener("click", (e) => {
      if (e.target === lightbox || e.target === lightboxClose || e.target.closest("#lightboxClose")) {
        closeLightbox();
      }
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && !lightbox.hidden) closeLightbox();
    });
  }

  // Simplified FAQ Live Search + Quick Chips + Clear Morph + Safe Highlight + ?q=
  const faqInput = document.getElementById("faqSearch");
  const faqClear = document.getElementById("faqClear");
  const faqGroups = document.querySelectorAll(".faq-group");
  const faqCount = document.getElementById("faqCount");
  const faqEmpty = document.getElementById("faqEmpty");
  const faqPills = document.querySelectorAll("[data-faq-cat]");
  const faqChips = document.querySelectorAll("[data-faq-chip]");

  const origTitles = new Map();
  document.querySelectorAll(".faq-group .faq-item summary > span:first-child").forEach((sp) => {
    origTitles.set(sp, sp.textContent || "");
  });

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

  let activeCat = "all";

  function applyFaqFilter() {
    if (!faqGroups.length) return;
    const rawQ = faqInput ? faqInput.value : "";
    const q = rawQ.trim().toLowerCase();
    if (faqClear) faqClear.classList.toggle("show", q.length > 0);
    let visible = 0;

    faqGroups.forEach((group) => {
      const gCat = group.getAttribute("data-group");
      const items = group.querySelectorAll(".faq-item");
      let groupVisible = 0;
      items.forEach((item) => {
        const matchesCat = activeCat === "all" || gCat === activeCat;
        const text = (item.textContent || "").toLowerCase();
        const matchesQ = !q || text.includes(q);
        const show = matchesCat && matchesQ;
        item.hidden = !show;
        const titleSpan = item.querySelector("summary > span:first-child");
        if (titleSpan) highlightSpan(titleSpan, show ? q : "");
        if (show) {
          groupVisible++;
          visible++;
          if (q) item.open = true;
        }
      });
      group.hidden = groupVisible === 0;
    });

    if (faqCount) {
      faqCount.textContent = (q || activeCat !== "all")
        ? visible + (visible === 1 ? " match" : " matches")
        : visible + " answers";
    }
    if (faqEmpty) faqEmpty.hidden = visible > 0;
  }

  if (faqInput) {
    // Support ?q= query from Home page search bar!
    const urlQ = new URLSearchParams(location.search).get("q");
    if (urlQ) faqInput.value = urlQ;

    faqInput.addEventListener("input", applyFaqFilter);
    faqInput.addEventListener("keydown", (e) => {
      if (e.key === "Escape" && faqInput.value) {
        faqInput.value = "";
        applyFaqFilter();
      }
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "/" && document.activeElement !== faqInput && !e.ctrlKey && !e.metaKey && !e.altKey) {
        const tag = (document.activeElement && document.activeElement.tagName) || "";
        if (tag !== "INPUT" && tag !== "TEXTAREA") {
          e.preventDefault();
          faqInput.focus();
        }
      }
    });
  }
  if (faqClear && faqInput) {
    faqClear.addEventListener("click", () => {
      faqInput.value = "";
      applyFaqFilter();
      faqInput.focus();
    });
  }
  faqChips.forEach((chip) => {
    chip.addEventListener("click", () => {
      if (!faqInput) return;
      faqInput.value = chip.getAttribute("data-faq-chip") || "";
      activeCat = "all";
      faqPills.forEach((p) => p.classList.toggle("active", p.getAttribute("data-faq-cat") === "all"));
      applyFaqFilter();
      faqInput.focus();
    });
  });

  faqPills.forEach((pill) => {
    pill.addEventListener("click", () => {
      activeCat = pill.getAttribute("data-faq-cat") || "all";
      faqPills.forEach((p) => p.classList.toggle("active", p === pill));
      applyFaqFilter();
    });
  });

  const resetBtn = document.getElementById("faqReset");
  if (resetBtn && faqInput) {
    resetBtn.addEventListener("click", () => {
      faqInput.value = "";
      activeCat = "all";
      faqPills.forEach((p) => p.classList.toggle("active", p.getAttribute("data-faq-cat") === "all"));
      applyFaqFilter();
      faqInput.focus();
    });
  }

  if (location.hash) {
    const target = document.getElementById(location.hash.slice(1));
    if (target && target.tagName === "DETAILS") {
      target.open = true;
      setTimeout(() => target.scrollIntoView({ behavior: "smooth", block: "center" }), 60);
    }
  }
  applyFaqFilter();

  // 3D Flip Feature Cards (tap + keyboard support)
  document.querySelectorAll(".flip-card").forEach((card) => {
    const toggle = () => {
      const flipped = card.classList.toggle("is-flipped");
      card.setAttribute("aria-pressed", String(flipped));
    };
    card.addEventListener("click", toggle);
    card.addEventListener("keydown", (e) => {
      if (e.key === "Enter" || e.key === " ") {
        e.preventDefault();
        toggle();
      }
    });
  });

  // Animated number roll-up counter for Proof Metrics
  const counterEls = document.querySelectorAll("[data-count]");
  if (counterEls.length && "IntersectionObserver" in window && !reduced) {
    const animateNum = (el) => {
      const target = Number(el.getAttribute("data-count") || 0);
      const suffix = el.getAttribute("data-suffix") || "";
      const start = performance.now();
      const dur = 1100;
      const tick = (now) => {
        const p = Math.min(1, (now - start) / dur);
        const eased = 1 - Math.pow(1 - p, 3);
        el.textContent = Math.round(target * eased) + suffix;
        if (p < 1) requestAnimationFrame(tick);
      };
      requestAnimationFrame(tick);
    };
    const cObs = new IntersectionObserver(
      (entries, obs) => {
        entries.forEach((en) => {
          if (en.isIntersecting) {
            animateNum(en.target);
            obs.unobserve(en.target);
          }
        });
      },
      { threshold: 0.4 }
    );
    counterEls.forEach((el) => cObs.observe(el));
  }

  // Scroll-to-fade reveal (hero elements already use staggered CSS intro)
  const revealTargets = document.querySelectorAll(
    ".proof-cell, .section-head, .bento .flip-card, .steps-grid .card, .dl-card, .faq-item, .callout, .faq-group-title"
  );
  if (revealTargets.length) {
    if (reduced || !("IntersectionObserver" in window)) {
      revealTargets.forEach((el) => el.classList.add("is-visible"));
    } else {
      const vh = window.innerHeight || 900;
      revealTargets.forEach((el) => {
        el.classList.add("reveal");
        const r = el.getBoundingClientRect();
        if (r.top < vh * 0.92) {
          el.classList.add("is-visible");
          return;
        }
        const parent = el.parentElement;
        if (parent) {
          const idx = Array.from(parent.children).indexOf(el);
          if (idx > 0 && idx < 8) el.style.setProperty("--reveal-delay", idx * 55 + "ms");
        }
      });
      const revealObs = new IntersectionObserver(
        (entries, obs) => {
          entries.forEach((en) => {
            if (en.isIntersecting) {
              en.target.classList.add("is-visible");
              obs.unobserve(en.target);
            }
          });
        },
        { threshold: 0.08, rootMargin: "0px 0px -28px 0px" }
      );
      revealTargets.forEach((el) => {
        if (!el.classList.contains("is-visible")) revealObs.observe(el);
      });
    }
  }
})();
