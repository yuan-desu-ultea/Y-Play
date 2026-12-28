// AUNIX static site helpers: glass spotlight, hero 3D tilt, scroll progress, theme toggle, mobile nav, live version.json sync, gallery filter, lightbox & FAQ search.
(function () {
  "use strict";

  const root = document.documentElement;
  const savedTheme = localStorage.getItem("yplay_site_theme");
  if (savedTheme === "light" || savedTheme === "dark") {
    root.setAttribute("data-theme", savedTheme);
  } else if (window.matchMedia && window.matchMedia("(prefers-color-scheme: light)").matches) {
    root.setAttribute("data-theme", "light");
  } else {
    root.setAttribute("data-theme", "dark");
  }

  function updateThemeIcon(btn) {
    const isLight = root.getAttribute("data-theme") === "light";
    btn.setAttribute("aria-label", isLight ? "Switch to dark theme" : "Switch to light theme");
    btn.innerHTML = isLight
      ? '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>'
      : '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2m0 16v2M4.93 4.93l1.41 1.41m11.32 11.32l1.41 1.41M2 12h2m16 0h2M4.93 19.07l1.41-1.41m11.32-11.32l1.41-1.41"/></svg>';
  }

  const themeBtn = document.getElementById("themeToggle");
  if (themeBtn) {
    updateThemeIcon(themeBtn);
    themeBtn.addEventListener("click", () => {
      const next = root.getAttribute("data-theme") === "light" ? "dark" : "light";
      root.setAttribute("data-theme", next);
      localStorage.setItem("yplay_site_theme", next);
      updateThemeIcon(themeBtn);
    });
  }

  // Top scroll progress crimson hairline
  const prog = document.createElement("div");
  prog.className = "scroll-progress";
  prog.setAttribute("aria-hidden", "true");
  document.body.prepend(prog);
  let ticking = false;
  function updateProgress() {
    ticking = false;
    const h = document.documentElement.scrollHeight - window.innerHeight;
    const pct = h > 0 ? Math.min(100, Math.max(0, (window.scrollY / h) * 100)) : 0;
    prog.style.width = pct.toFixed(2) + "%";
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
      menuBtn.setAttribute("aria-expanded", "false");
    };
    menuBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      const open = navLinks.classList.toggle("open");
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
    const sectionIds = ["features", "screenshots", "download"];
    const sections = sectionIds.map((id) => document.getElementById(id)).filter(Boolean);
    if (sections.length && "IntersectionObserver" in window) {
      const navSpy = new IntersectionObserver(
        (entries) => {
          const vis = entries.find((en) => en.isIntersecting);
          if (vis) {
            const match = items.find((a) => a.getAttribute("href") === "#" + vis.target.id);
            if (match) {
              items.forEach((x) => x.classList.remove("is-active"));
              match.classList.add("is-active");
              moveIndicator(match);
            }
          } else if (window.scrollY < 260) {
            items.forEach((x) => x.classList.remove("is-active"));
            moveIndicator(getActive());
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

  // Interactive swipe-to-slide Hero phone carousel (drag, touch, arrows, dots, auto-slide)
  const deck = document.getElementById("heroDeck");
  if (deck) {
    const track = deck.querySelector(".phone-track");
    const screen = deck.querySelector(".phone-screen");
    const slides = Array.from(deck.querySelectorAll(".phone-slide"));
    const backImg = deck.querySelector(".phone-back img");
    const dotsWrap = document.getElementById("deckDots");
    const lbl = document.getElementById("deckLabel");
    const prevBtn = deck.querySelector(".deck-prev");
    const nextBtn = deck.querySelector(".deck-next");
    let cur = 0;
    let dragging = false;
    let startX = 0;
    let deltaX = 0;
    let paused = false;

    const dots = dotsWrap
      ? slides.map((s, i) => {
          const b = document.createElement("button");
          b.type = "button";
          b.className = "deck-dot" + (i === 0 ? " active" : "");
          b.setAttribute("aria-label", "Show " + (s.dataset.label || "slide " + (i + 1)));
          b.addEventListener("click", () => goTo(i));
          dotsWrap.appendChild(b);
          return b;
        })
      : [];

    function render(animate = true) {
      if (track) {
        track.classList.toggle("is-dragging", !animate);
        track.style.transform = `translateX(${(-cur * 100)}%)`;
      }
      if (backImg) {
        const nextSlide = slides[(cur + 1) % slides.length];
        const nextImg = nextSlide && nextSlide.querySelector("img");
        if (nextImg) backImg.src = nextImg.getAttribute("src");
      }
      dots.forEach((d, i) => d.classList.toggle("active", i === cur));
      if (lbl) lbl.textContent = slides[cur].dataset.label || "";
    }
    function goTo(i) {
      cur = ((i % slides.length) + slides.length) % slides.length;
      render(true);
    }
    if (prevBtn) prevBtn.addEventListener("click", () => goTo(cur - 1));
    if (nextBtn) nextBtn.addEventListener("click", () => goTo(cur + 1));

    if (screen && track) {
      screen.addEventListener("pointerdown", (e) => {
        dragging = true;
        paused = true;
        startX = e.clientX;
        deltaX = 0;
        screen.setPointerCapture(e.pointerId);
        track.classList.add("is-dragging");
      });
      screen.addEventListener("pointermove", (e) => {
        if (!dragging) return;
        deltaX = e.clientX - startX;
        const pct = (deltaX / Math.max(1, screen.clientWidth)) * 100;
        track.style.transform = `translateX(${(-cur * 100 + pct).toFixed(2)}%)`;
      });
      const finish = () => {
        if (!dragging) return;
        dragging = false;
        paused = false;
        if (Math.abs(deltaX) > 42) {
          goTo(deltaX < 0 ? cur + 1 : cur - 1);
        } else {
          render(true);
        }
        deltaX = 0;
      };
      screen.addEventListener("pointerup", finish);
      screen.addEventListener("pointercancel", finish);
    }
    deck.addEventListener("mouseenter", () => { paused = true; });
    deck.addEventListener("mouseleave", () => { paused = false; });
    if (!reduced) {
      setInterval(() => { if (!paused && !document.hidden) goTo(cur + 1); }, 4500);
    }
    render(true);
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

  // Screenshot category filter + lightbox
  const galBtns = document.querySelectorAll("[data-shot-filter]");
  const shotCards = document.querySelectorAll("[data-shot-cat]");
  galBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      const cat = btn.getAttribute("data-shot-filter");
      galBtns.forEach((b) => b.classList.toggle("active", b === btn));
      shotCards.forEach((card) => {
        card.hidden = !(cat === "all" || card.getAttribute("data-shot-cat") === cat);
      });
    });
  });

  const lightbox = document.getElementById("lightbox");
  const lightboxImg = document.getElementById("lightboxImg");
  const lightboxClose = document.getElementById("lightboxClose");
  function closeLightbox() {
    if (!lightbox) return;
    lightbox.hidden = true;
    document.body.style.overflow = "";
  }
  if (lightbox && lightboxImg) {
    shotCards.forEach((card) => {
      card.addEventListener("click", () => {
        const img = card.querySelector("img");
        if (!img) return;
        lightboxImg.src = img.currentSrc || img.src;
        lightboxImg.alt = img.alt || "AUNIX screenshot";
        lightbox.hidden = false;
        document.body.style.overflow = "hidden";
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

  // FAQ Live Search + Category Filter + Deep-Link Auto-Open
  const faqInput = document.getElementById("faqSearch");
  const faqGroups = document.querySelectorAll(".faq-group");
  const faqCount = document.getElementById("faqCount");
  const faqEmpty = document.getElementById("faqEmpty");
  const faqPills = document.querySelectorAll("[data-faq-cat]");
  const tocLinks = document.querySelectorAll(".faq-toc a");

  let activeCat = "all";

  function applyFaqFilter() {
    if (!faqGroups.length) return;
    const q = (faqInput ? faqInput.value : "").trim().toLowerCase();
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
        if (show) {
          groupVisible++;
          visible++;
          if (q) item.open = true;
        }
      });
      group.hidden = groupVisible === 0;
    });

    if (faqCount) {
      faqCount.textContent = q
        ? visible + (visible === 1 ? " matching answer" : " matching answers")
        : visible + " answers across " + faqGroups.length + " topics";
    }
    if (faqEmpty) faqEmpty.hidden = visible > 0;
  }

  if (faqInput) {
    faqInput.addEventListener("input", applyFaqFilter);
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

  if (tocLinks.length && "IntersectionObserver" in window) {
    const obs = new IntersectionObserver(
      (entries) => {
        entries.forEach((en) => {
          if (en.isIntersecting) {
            const id = en.target.getAttribute("id");
            tocLinks.forEach((l) => l.classList.toggle("active", l.getAttribute("href") === "#" + id));
          }
        });
      },
      { rootMargin: "-25% 0px -65% 0px" }
    );
    faqGroups.forEach((g) => obs.observe(g));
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

  // Scroll-to-fade reveal (failsafe: immediately reveal anything already inside viewport)
  const revealTargets = document.querySelectorAll(
    ".hero-copy > *, .hero-visual, .proof-cell, .section-head, .bento .flip-card, .shot-card, .steps-grid .card, .dl-card, .faq-item, .callout, .faq-group-title"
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
