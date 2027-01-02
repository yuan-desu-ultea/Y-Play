/* ==========================================================================
   AUNIX Multilingual Switcher (English, हिन्दी, Русский, 中文)
   Crisp inline SVG flags (works cleanly on Windows/macOS/Linux/iOS/Android)
   ========================================================================== */
(function () {
  "use strict";

  const STORE_KEY = "aunix_site_lang";
  const SUPPORTED = ["en", "hi", "ru", "zh"];

  const FLAGS = {
    en: `<svg class="lang-flag" viewBox="0 0 24 16" aria-hidden="true"><rect width="24" height="16" fill="#012169"/><path d="M0 0l24 16M24 0L0 16" stroke="#fff" stroke-width="3"/><path d="M0 0l24 16M24 0L0 16" stroke="#C8102E" stroke-width="1.5"/><path d="M12 0v16M0 8h24" stroke="#fff" stroke-width="5"/><path d="M12 0v16M0 8h24" stroke="#C8102E" stroke-width="2.8"/></svg>`,
    hi: `<svg class="lang-flag" viewBox="0 0 24 16" aria-hidden="true"><rect width="24" height="5.34" fill="#FF9933"/><rect y="5.33" width="24" height="5.34" fill="#FFFFFF"/><rect y="10.66" width="24" height="5.34" fill="#138808"/><circle cx="12" cy="8" r="2.1" fill="none" stroke="#000080" stroke-width="0.65"/><circle cx="12" cy="8" r="0.45" fill="#000080"/></svg>`,
    ru: `<svg class="lang-flag" viewBox="0 0 24 16" aria-hidden="true"><rect width="24" height="5.34" fill="#FFFFFF"/><rect y="5.33" width="24" height="5.34" fill="#0039A6"/><rect y="10.66" width="24" height="5.34" fill="#D52B1E"/></svg>`,
    zh: `<svg class="lang-flag" viewBox="0 0 24 16" aria-hidden="true"><rect width="24" height="16" fill="#DE2910"/><polygon fill="#FFDE00" points="5,2.2 5.9,5 8.8,5 6.45,6.7 7.35,9.5 5,7.8 2.65,9.5 3.55,6.7 1.2,5 4.1,5"/><g fill="#FFDE00"><circle cx="10.3" cy="2.6" r="0.72"/><circle cx="11.9" cy="4.4" r="0.72"/><circle cx="11.9" cy="6.8" r="0.72"/><circle cx="10.3" cy="8.6" r="0.72"/></g></svg>`
  };

  const LANGS = {
    en: { code: "EN", name: "English" },
    hi: { code: "HI", name: "हिन्दी" },
    ru: { code: "RU", name: "Русский" },
    zh: { code: "ZH", name: "中文" }
  };

  // High-quality, natural, idiomatic translations keyed by exact original English text
  const DICT = {
    hi: {
      // Nav & chrome
      "Overview": "ओवरव्यू",
      "Capabilities": "फ़ीचर्स",
      "Screens": "स्क्रीनशॉट्स",
      "Releases": "रिलीज़",
      "FAQ": "सवाल-जवाब",
      "Redesign": "नया डिज़ाइन",
      "Download": "डाउनलोड",
      "Download AUNIX": "AUNIX डाउनलोड करें",
      "Android APK": "Android APK",
      "Download Android": "Android डाउनलोड",
      // Hero
      "Your media. Your way.": "आपका मीडिया। आपके अंदाज़ में।",
      "Ad-free Android player, offline downloader, 10-band EQ, and synced watch parties.": "बिना विज्ञापन Android प्लेयर, ऑफ़लाइन डाउनलोडर, 10-बैंड EQ और सिंक वॉच पार्टीज़।",
      "Other builds & SHA-256": "अन्य बिल्ड और SHA-256",
      "Android only": "केवल Android",
      "iOS coming soon": "iOS जल्द आ रहा है",
      "NEW Redesign UI Mockup (Upcoming) →": "नया रीडिज़ाइन UI मॉकअप (आगामी) →",
      "NEW Redesign Mockup →": "नया रीडिज़ाइन मॉकअप →",
      "NEW Redesign UI Mockup": "नया रीडिज़ाइन UI मॉकअप",
      "NEW Redesign Mockup": "नया रीडिज़ाइन मॉकअप",
      "Offline Mux": "ऑफ़लाइन मक्स",
      "10-Band EQ": "10-बैंड EQ",
      // Download section
      "Download AUNIX for Android": "Android के लिए AUNIX डाउनलोड करें",
      "Full release archive": "सभी रिलीज़ देखें",
      "Recommended": "सुझाया गया",
      "All CPU architectures": "सभी CPU आर्किटेक्चर",
      "Download arm64-v8a": "arm64-v8a डाउनलोड करें",
      "Download Universal": "Universal डाउनलोड करें",
      "Copy SHA-256": "SHA-256 कॉपी करें",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "अधिकांश आधुनिक 64-बिट ARM Android फ़ोनों के लिए। वही साइनिंग कुंजी से पुराने वर्ज़न पर आसानी से अपडेट होता है।",
      "Android build only · iOS coming soon": "केवल Android बिल्ड · iOS जल्द आ रहा है",
      "iOS Coming Soon": "iOS जल्द आ रहा है",
      "iOS (Coming Soon)": "iOS (जल्द आ रहा है)",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "अन्य CPU बिल्ड (armeabi-v7a, x86_64, x86)",
      "Verify SHA-256 checksum": "SHA-256 चेकसम जांचें",
      // Sections & Closing
      "Get started with AUNIX": "AUNIX के साथ शुरुआत करें",
      "Read FAQ": "FAQ पढ़ें",
      "Product": "प्रोडक्ट",
      "Support": "सहायता",
      "Verify": "सत्यापन",
      "Project": "प्रोजेक्ट",
      "FAQ Center": "FAQ केंद्र",
      "Release archive": "रिलीज़ आर्काइव",
      "SHA-256 checksums": "SHA-256 चेकसम",
      "Security Policy": "सुरक्षा नीति",
      "Changelog": "बदलाव सूची",
      "Send feedback": "फ़ीडबैक भेजें",
      // iOS Coming Soon page
      "AUNIX for iOS": "iOS के लिए AUNIX",
      "Coming Soon": "जल्द आ रहा है",
      "Android available now": "Android अभी उपलब्ध",
      "Download Android Build": "Android बिल्ड डाउनलोड करें",
      "Available now": "अभी उपलब्ध",
      "Upcoming preview": "आगामी प्रीव्यू",
      "Coming soon": "जल्द आ रहा है",
      "iOS Edition": "iOS संस्करण",
      "Go to Android downloads": "Android डाउनलोड पर जाएं",
      "Open interactive mockup": "इंटरैक्टिव मॉकअप खोलें",
      "Watch GitHub Releases": "GitHub रिलीज़ देखें",
      "No IPA or TestFlight download is published yet. Follow GitHub Releases for status updates — avoid unofficial third-party mirrors claiming to host an iOS build.": "अभी कोई IPA या TestFlight बिल्ड उपलब्ध नहीं है। अपडेट के लिए GitHub Releases देखें — किसी भी अनौपचारिक थर्ड-पार्टी मिरर से बचें।",
      "Explore all 25 interactive Liquid Glass screens (Home, Stream, Library, Player, EQ, XiTrue, Settings) and the live WebGL glass shader lab.": "सभी 25 इंटरैक्टिव Liquid Glass स्क्रीन (Home, Stream, Library, Player, EQ, XiTrue, Settings) और लाइव WebGL ग्लास शेडर लैब देखें।",
      // Releases / FAQ
      "Releases & checksums": "रिलीज़ और चेकसम",
      "Frequently asked questions": "अक्सर पूछे जाने वाले सवाल",
      "How TWINS sync works": "TWINS सिंक कैसे काम करता है",
      "News & Updates": "समाचार और अपडेट",
      "Latest releases, design previews, and platform updates.": "नवीनतम रिलीज़, डिज़ाइन प्रीव्यू और प्लेटफ़ॉर्म अपडेट।",
      "All releases": "सभी रिलीज़",
      "Preview": "प्रीव्यू",
      "Roadmap": "रोडमैप",
      "Release": "रिलीज़",
      "NEW Redesign UI Mockup (Upcoming)": "नया रीडिज़ाइन UI मॉकअप (आगामी)",
      "Explore all 25 interactive Liquid Glass screens with live WebGL shaders, hourglass pill pinch, and streamlined navigation.": "लाइव WebGL शेडर, आवरग्लास पिल पिंच और सरल नेविगेशन के साथ सभी 25 इंटरैक्टिव Liquid Glass स्क्रीन देखें।",
      "Open preview": "प्रीव्यू खोलें",
      "iOS Edition Coming Soon": "iOS संस्करण जल्द आ रहा है",
      "Current downloadable builds are Android 10–16 only. Follow official updates before installing anything claiming to be iOS.": "वर्तमान डाउनलोड बिल्ड केवल Android 10–16 के लिए हैं। किसी भी अनौपचारिक iOS फ़ाइल से पहले आधिकारिक अपडेट देखें।",
      "View iOS status": "iOS स्थिति देखें",
      "AUNIX v1.8.1-Stable Live": "AUNIX v1.8.1-Stable लाइव",
      "Signed Android APKs for arm64-v8a (~63.4 MB) and Universal (~202.1 MB) with SHA-256 verification and OTA updater.": "SHA-256 सत्यापन और OTA अपडेटर के साथ arm64-v8a (~63.4 MB) और Universal (~202.1 MB) साइंड Android APK।",
      "Release notes": "रिलीज़ नोट्स"
    },
    ru: {
      // Nav & chrome
      "Overview": "Обзор",
      "Capabilities": "Возможности",
      "Screens": "Экраны",
      "Releases": "Релизы",
      "FAQ": "Вопросы",
      "Redesign": "Редизайн",
      "Download": "Скачать",
      "Download AUNIX": "Скачать AUNIX",
      "Android APK": "Android APK",
      "Download Android": "Скачать Android",
      // Hero
      "Your media. Your way.": "Ваше медиа. По-вашему.",
      "Ad-free Android player, offline downloader, 10-band EQ, and synced watch parties.": "Android-плеер без рекламы, офлайн-загрузчик, 10-полосный EQ и синхронный просмотр.",
      "Other builds & SHA-256": "Другие сборки и SHA-256",
      "Android only": "Только Android",
      "iOS coming soon": "iOS скоро",
      "NEW Redesign UI Mockup (Upcoming) →": "НОВЫЙ макет UI (скоро) →",
      "NEW Redesign Mockup →": "НОВЫЙ макет UI →",
      "NEW Redesign UI Mockup": "НОВЫЙ макет редизайна UI",
      "NEW Redesign Mockup": "НОВЫЙ макет UI",
      "Offline Mux": "Офлайн Mux",
      "10-Band EQ": "10-полос EQ",
      // Download section
      "Download AUNIX for Android": "Скачать AUNIX для Android",
      "Full release archive": "Весь архив релизов",
      "Recommended": "Рекомендуется",
      "All CPU architectures": "Все архитектуры CPU",
      "Download arm64-v8a": "Скачать arm64-v8a",
      "Download Universal": "Скачать Universal",
      "Copy SHA-256": "Копировать SHA-256",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "Для большинства современных 64-битных ARM-смартфонов Android. Обновляется поверх старых версий.",
      "Android build only · iOS coming soon": "Только сборка Android · iOS скоро",
      "iOS Coming Soon": "iOS скоро",
      "iOS (Coming Soon)": "iOS (скоро)",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "Другие сборки CPU (armeabi-v7a, x86_64, x86)",
      "Verify SHA-256 checksum": "Проверить SHA-256",
      // Sections & Closing
      "Get started with AUNIX": "Начните работу с AUNIX",
      "Read FAQ": "Открыть FAQ",
      "Product": "Продукт",
      "Support": "Поддержка",
      "Verify": "Проверка",
      "Project": "Проект",
      "FAQ Center": "Центр FAQ",
      "Release archive": "Архив релизов",
      "SHA-256 checksums": "Контрольные суммы SHA-256",
      "Security Policy": "Безопасность",
      "Changelog": "История изменений",
      "Send feedback": "Обратная связь",
      // iOS Coming Soon page
      "AUNIX for iOS": "AUNIX для iOS",
      "Coming Soon": "Скоро",
      "Android available now": "Android доступен",
      "Download Android Build": "Скачать для Android",
      "Available now": "Доступно сейчас",
      "Upcoming preview": "Скоро · Превью",
      "Coming soon": "Скоро",
      "iOS Edition": "Версия для iOS",
      "Go to Android downloads": "К загрузкам Android",
      "Open interactive mockup": "Открыть интерактивный макет",
      "Watch GitHub Releases": "Релизы на GitHub",
      "No IPA or TestFlight download is published yet. Follow GitHub Releases for status updates — avoid unofficial third-party mirrors claiming to host an iOS build.": "IPA или TestFlight-сборка пока не опубликованы. Следите за GitHub Releases и избегайте неофициальных зеркал.",
      "Explore all 25 interactive Liquid Glass screens (Home, Stream, Library, Player, EQ, XiTrue, Settings) and the live WebGL glass shader lab.": "Изучите все 25 интерактивных экранов Liquid Glass (Home, Stream, Library, Player, EQ, XiTrue, Settings) и WebGL-лабораторию.",
      // Releases / FAQ
      "Releases & checksums": "Релизы и контрольные суммы",
      "Frequently asked questions": "Частые вопросы",
      "How TWINS sync works": "Как работает TWINS",
      "News & Updates": "Новости и обновления",
      "Latest releases, design previews, and platform updates.": "Последние релизы, превью дизайна и обновления платформ.",
      "All releases": "Все релизы",
      "Preview": "Превью",
      "Roadmap": "Планы",
      "Release": "Релиз",
      "NEW Redesign UI Mockup (Upcoming)": "НОВЫЙ макет UI (скоро)",
      "Explore all 25 interactive Liquid Glass screens with live WebGL shaders, hourglass pill pinch, and streamlined navigation.": "Изучите все 25 интерактивных экранов Liquid Glass с WebGL-шейдерами, эффектом сжатия пилюли и чистой навигацией.",
      "Open preview": "Открыть превью",
      "iOS Edition Coming Soon": "Версия для iOS скоро",
      "Current downloadable builds are Android 10–16 only. Follow official updates before installing anything claiming to be iOS.": "Доступные сборки — только для Android 10–16. Следите за официальными обновлениями iOS.",
      "View iOS status": "Статус iOS",
      "AUNIX v1.8.1-Stable Live": "Вышел AUNIX v1.8.1-Stable",
      "Signed Android APKs for arm64-v8a (~63.4 MB) and Universal (~202.1 MB) with SHA-256 verification and OTA updater.": "Подписанные APK для arm64-v8a (~63.4 MB) и Universal (~202.1 MB) с проверкой SHA-256 и OTA.",
      "Release notes": "Описание релиза"
    },
    zh: {
      // Nav & chrome
      "Overview": "概览",
      "Capabilities": "核心功能",
      "Screens": "界面预览",
      "Releases": "版本发布",
      "FAQ": "常见问题",
      "Redesign": "新设计",
      "Download": "下载",
      "Download AUNIX": "下载 AUNIX",
      "Android APK": "Android APK",
      "Download Android": "下载 Android 版",
      // Hero
      "Your media. Your way.": "你的媒体，由你掌控。",
      "Ad-free Android player, offline downloader, 10-band EQ, and synced watch parties.": "无广告 Android 播放器、离线下载器、10 段均衡器与同步观影派对。",
      "Other builds & SHA-256": "其他架构与 SHA-256",
      "Android only": "仅支持 Android",
      "iOS coming soon": "iOS 即将推出",
      "NEW Redesign UI Mockup (Upcoming) →": "全新 UI 重设计原型（即将推出）→",
      "NEW Redesign Mockup →": "全新 UI 原型 →",
      "NEW Redesign UI Mockup": "全新重设计 UI 原型",
      "NEW Redesign Mockup": "全新 UI 原型",
      "Offline Mux": "离线混流",
      "10-Band EQ": "10 段 EQ",
      // Download section
      "Download AUNIX for Android": "下载 Android 版 AUNIX",
      "Full release archive": "全部历史版本",
      "Recommended": "推荐",
      "All CPU architectures": "全 CPU 架构",
      "Download arm64-v8a": "下载 arm64-v8a",
      "Download Universal": "下载通用版",
      "Copy SHA-256": "复制 SHA-256",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "专为大多数现代 64 位 ARM Android 手机打造，使用相同签名密钥可直接覆盖升级。",
      "Android build only · iOS coming soon": "目前仅提供 Android 构建 · iOS 即将推出",
      "iOS Coming Soon": "iOS 即将推出",
      "iOS (Coming Soon)": "iOS（即将推出）",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "其他 CPU 版本（armeabi-v7a、x86_64、x86）",
      "Verify SHA-256 checksum": "校验 SHA-256 哈希",
      // Sections & Closing
      "Get started with AUNIX": "立即体验 AUNIX",
      "Read FAQ": "查看 FAQ",
      "Product": "产品",
      "Support": "支持",
      "Verify": "校验",
      "Project": "项目",
      "FAQ Center": "帮助中心",
      "Release archive": "版本归档",
      "SHA-256 checksums": "SHA-256 校验值",
      "Security Policy": "安全政策",
      "Changelog": "更新日志",
      "Send feedback": "提交反馈",
      // iOS Coming Soon page
      "AUNIX for iOS": "AUNIX iOS 版",
      "Coming Soon": "即将推出",
      "Android available now": "Android 现已发布",
      "Download Android Build": "下载 Android 构建",
      "Available now": "现已可用",
      "Upcoming preview": "即将推出 · 预览",
      "Coming soon": "敬请期待",
      "iOS Edition": "iOS 版本",
      "Go to Android downloads": "前往 Android 下载",
      "Open interactive mockup": "打开交互式原型",
      "Watch GitHub Releases": "关注 GitHub Releases",
      "No IPA or TestFlight download is published yet. Follow GitHub Releases for status updates — avoid unofficial third-party mirrors claiming to host an iOS build.": "目前尚未发布任何 IPA 或 TestFlight 包。请关注 GitHub Releases 获取最新进展，切勿下载非官方第三方镜像。",
      "Explore all 25 interactive Liquid Glass screens (Home, Stream, Library, Player, EQ, XiTrue, Settings) and the live WebGL glass shader lab.": "体验全部 25 个交互式 Liquid Glass 页面（首页、流媒体、媒体库、播放器、EQ、XiTrue、设置）以及实时 WebGL 玻璃着色器实验室。",
      // Releases / FAQ
      "Releases & checksums": "版本与校验值",
      "Frequently asked questions": "常见问题",
      "How TWINS sync works": "TWINS 同步原理",
      "News & Updates": "新闻与动态",
      "Latest releases, design previews, and platform updates.": "最新版本发布、设计预览与平台进展。",
      "All releases": "全部版本",
      "Preview": "预览",
      "Roadmap": "路线图",
      "Release": "发布",
      "NEW Redesign UI Mockup (Upcoming)": "全新重设计 UI 原型（即将推出）",
      "Explore all 25 interactive Liquid Glass screens with live WebGL shaders, hourglass pill pinch, and streamlined navigation.": "体验全部 25 个交互式 Liquid Glass 页面，包含实时 WebGL 着色器、沙漏压缩药丸导航与精简交互。",
      "Open preview": "打开预览",
      "iOS Edition Coming Soon": "iOS 版本即将推出",
      "Current downloadable builds are Android 10–16 only. Follow official updates before installing anything claiming to be iOS.": "当前仅提供 Android 10–16 安装包。在官方正式发布前，请勿安装任何声称为 iOS 版的文件。",
      "View iOS status": "查看 iOS 状态",
      "AUNIX v1.8.1-Stable Live": "AUNIX v1.8.1-Stable 现已发布",
      "Signed Android APKs for arm64-v8a (~63.4 MB) and Universal (~202.1 MB) with SHA-256 verification and OTA updater.": "提供已签名的 arm64-v8a (~63.4 MB) 与通用版 (~202.1 MB) APK，支持 SHA-256 校验和 OTA 更新。",
      "Release notes": "更新说明"
    }
  };

  // Preserve exact original English text on translatable leaf text nodes once
  const tracked = [];
  const norm = (s) => (s || "").replace(/\s+/g, " ").trim();
  const SKIP_TAGS = new Set(["SCRIPT", "STYLE", "CODE", "PRE", "SVG", "PATH", "CIRCLE", "RECT", "POLYGON", "G", "TEXTAREA", "INPUT", "NOSCRIPT"]);

  function indexNodes() {
    const allKeys = new Set();
    Object.values(DICT).forEach((m) => Object.keys(m).forEach((k) => allKeys.add(k)));
    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, {
      acceptNode(node) {
        const p = node.parentElement;
        if (!p || SKIP_TAGS.has(p.tagName) || p.closest(".lang-wrap, .footer-wordmark")) return NodeFilter.FILTER_REJECT;
        const txt = norm(node.nodeValue);
        if (!txt) return NodeFilter.FILTER_REJECT;
        return allKeys.has(txt) ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_REJECT;
      }
    });
    let n;
    while ((n = walker.nextNode())) {
      const orig = n.nodeValue;
      const key = norm(orig);
      const lead = orig.match(/^\s*/)[0];
      const trail = orig.match(/\s*$/)[0];
      tracked.push({ node: n, key, orig, lead, trail });
    }
  }

  function applyLang(lang) {
    if (!SUPPORTED.includes(lang)) lang = "en";
    document.documentElement.lang = lang;
    try { localStorage.setItem(STORE_KEY, lang); } catch (e) {}

    tracked.forEach((item) => {
      if (lang === "en") {
        item.node.nodeValue = item.orig;
      } else {
        const tr = DICT[lang] && DICT[lang][item.key];
        item.node.nodeValue = tr ? (item.lead + tr + item.trail) : item.orig;
      }
    });

    // Update switcher UI
    const btn = document.getElementById("langToggleBtn");
    if (btn) {
      btn.innerHTML = `${FLAGS[lang]}<span class="lang-code">${LANGS[lang].code}</span><svg class="lang-chev" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="m4.5 6.5 3.5 3.5 3.5-3.5"/></svg>`;
      btn.setAttribute("aria-label", "Language: " + LANGS[lang].name);
    }
    document.querySelectorAll(".lang-opt").forEach((opt) => {
      const active = opt.dataset.lang === lang;
      opt.classList.toggle("is-active", active);
      opt.setAttribute("aria-selected", String(active));
    });

    // Reposition active nav pill after text width changes
    window.dispatchEvent(new Event("resize"));
  }

  function mountSwitcher() {
    const actions = document.querySelector(".nav-actions");
    if (!actions || document.getElementById("langWrap")) return;
    const wrap = document.createElement("div");
    wrap.className = "lang-wrap";
    wrap.id = "langWrap";
    wrap.innerHTML = `
      <button type="button" class="lang-btn" id="langToggleBtn" aria-haspopup="listbox" aria-expanded="false" aria-label="Change language"></button>
      <div class="lang-menu" id="langMenu" role="listbox" aria-label="Languages" hidden>
        ${SUPPORTED.map((k) => `<button type="button" class="lang-opt" role="option" data-lang="${k}" aria-selected="false">${FLAGS[k]}<span>${LANGS[k].name}</span><small>${LANGS[k].code}</small></button>`).join("")}
      </div>`;
    const themeBtn = document.getElementById("themeToggle");
    actions.insertBefore(wrap, themeBtn || actions.firstChild);

    const btn = document.getElementById("langToggleBtn");
    const menu = document.getElementById("langMenu");
    const close = () => { menu.hidden = true; btn.setAttribute("aria-expanded", "false"); };
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      const open = menu.hidden;
      menu.hidden = !open;
      btn.setAttribute("aria-expanded", String(open));
    });
    menu.querySelectorAll(".lang-opt").forEach((opt) => {
      opt.addEventListener("click", (e) => {
        e.stopPropagation();
        applyLang(opt.dataset.lang);
        close();
      });
    });
    document.addEventListener("click", (e) => { if (!wrap.contains(e.target)) close(); });
    document.addEventListener("keydown", (e) => { if (e.key === "Escape") close(); });
  }

  function init() {
    indexNodes();
    mountSwitcher();
    let initial = "en";
    try {
      const saved = localStorage.getItem(STORE_KEY);
      if (saved && SUPPORTED.includes(saved)) initial = saved;
    } catch (e) {}
    applyLang(initial);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
