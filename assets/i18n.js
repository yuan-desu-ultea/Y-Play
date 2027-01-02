/* ==========================================================================
   AUNIX Multilingual Engine (English, हिन्दी, Русский, 中文)
   Full-site coverage: index/aunix, faq (all 24 Q&A), releases, ios,
   and redesign-mockup. Preserves rich inline HTML, handles dynamic JS text,
   syncs FAQ search highlighting, and uses crisp inline SVG flags.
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

  // Document <title> translations keyed by filename
  const PAGE_TITLES = {
    "index.html": {
      hi: "AUNIX — आपका मीडिया। आपके अंदाज़ में।",
      ru: "AUNIX — Ваше медиа. По-вашему.",
      zh: "AUNIX — 你的媒体，由你掌控。"
    },
    "aunix.html": {
      hi: "AUNIX — आपका मीडिया। आपके अंदाज़ में।",
      ru: "AUNIX — Ваше медиа. По-вашему.",
      zh: "AUNIX — 你的媒体，由你掌控。"
    },
    "faq.html": {
      hi: "FAQ और सहायता केंद्र — Android के लिए AUNIX",
      ru: "FAQ и центр помощи — AUNIX для Android",
      zh: "常见问题与帮助中心 — AUNIX Android 版"
    },
    "releases.html": {
      hi: "AUNIX रिलीज़ और SHA-256 आर्काइव",
      ru: "Релизы AUNIX и архив SHA-256",
      zh: "AUNIX 版本发布与 SHA-256 归档"
    },
    "ios.html": {
      hi: "iOS के लिए AUNIX — जल्द आ रहा है",
      ru: "AUNIX для iOS — Скоро",
      zh: "AUNIX iOS 版 — 即将推出"
    },
    "redesign-mockup.html": {
      hi: "AUNIX — नया रीडिज़ाइन UI मॉकअप (आगामी)",
      ru: "AUNIX — НОВЫЙ макет редизайна UI (скоро)",
      zh: "AUNIX — 全新重设计 UI 原型（即将推出）"
    }
  };

  // Exact text dictionary (nav, headings, buttons, FAQ questions, filters, showcase, tour, news, footer, mockup studio)
  const DICT = {
    hi: {
      // Navigation & Chrome
      "Skip to content": "मुख्य सामग्री पर जाएं",
      "Skip to FAQ": "FAQ पर जाएं",
      "Skip to releases": "रिलीज़ पर जाएं",
      "Overview": "ओवरव्यू",
      "Capabilities": "फ़ीचर्स",
      "Screens": "स्क्रीनशॉट्स",
      "Releases": "रिलीज़",
      "FAQ": "सवाल-जवाब",
      "Redesign": "नया डिज़ाइन",
      "iOS": "iOS",
      "Download": "डाउनलोड",
      "Download AUNIX": "AUNIX डाउनलोड करें",
      "Android APK": "Android APK",
      "Download Android": "Android डाउनलोड",
      "Dark": "डार्क",
      "Light": "लाइट",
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
      "TWINS Sync": "TWINS सिंक",
      "Offline Mux": "ऑफ़लाइन मक्स",
      "10-Band EQ": "10-बैंड EQ",
      "Landscape Player HUD": "लैंडस्केप प्लेयर HUD",
      "Gestures, EQ & live chat": "जेस्चर, EQ और लाइव चैट",
      "Live Audio": "लाइव ऑडियो",
      "Home & XiTrue Stats": "Home और XiTrue आंकड़े",
      "Pure OLED, offline-first": "प्योर OLED, ऑफ़लाइन-फ़र्स्ट",
      // Showcase & Tour
      "Inside AUNIX": "AUNIX के अंदर",
      "Explore all screens": "सभी स्क्रीन देखें",
      "Home & Continue Watching": "Home और Continue Watching",
      "Resume where you stopped, glance at your XiTrue streak, and jump straight into YouTube, Library, or TWINS without nested menus.": "जहाँ छोड़ा था वहीं से शुरू करें, अपनी XiTrue स्ट्रीक देखें और बिना उलझे मेन्यू के सीधे YouTube, Library या TWINS खोलें।",
      "Zero ads, popups, or sponsored feeds": "कोई विज्ञापन, पॉपअप या स्पॉन्सर्ड फ़ीड नहीं",
      "Single-tap resume with local progress": "लोकल प्रोग्रेस के साथ एक टैप में फिर से चलाएं",
      "Clean monochrome OLED styling": "साफ़ मोनोक्रोम OLED स्टाइल",
      "Home": "होम",
      "Resume, YouTube & quick spaces": "रिज़्यूम, YouTube और त्वरित स्पेस",
      "Stream": "स्ट्रीम",
      "Native, Piped, Invidious & Cobalt": "Native, Piped, Invidious और Cobalt",
      "YouTube Feed": "YouTube फ़ीड",
      "Subscriptions, Shorts & inline search": "सब्सक्रिप्शन, Shorts और इनलाइन सर्च",
      "Audio & EQ": "ऑडियो और EQ",
      "10-band parametric float processor": "10-बैंड पैरामीट्रिक फ़्लोट प्रोसेसर",
      "XiTrue Stats": "XiTrue आंकड़े",
      "Private offline heatmap & rank tiers": "निजी ऑफ़लाइन हीटमैप और रैंक टियर",
      "Universal Stream & Resolve": "यूनिवर्सल स्ट्रीम और रिज़ॉल्व",
      "Paste any video or playlist link. Switch seamlessly between Native extraction, Piped, Invidious, Cobalt, or custom instances.": "कोई भी वीडियो या प्लेलिस्ट लिंक पेस्ट करें। Native एक्सट्रैक्शन, Piped, Invidious, Cobalt या कस्टम सर्वर के बीच आसानी से बदलें।",
      "MP4, HLS, M3U, and social URLs": "MP4, HLS, M3U और सोशल मीडिया लिंक",
      "Local fallback & cookie import": "लोकल फ़ॉलबैक और कुकी इम्पोर्ट",
      "Direct background audio handoff": "सीधा बैकग्राउंड ऑडियो स्विच",
      "Focused YouTube Feed": "फ़ोकस्ड YouTube फ़ीड",
      "Sign in to browse your own Home, Shorts, Subscriptions, and History cleanly inside AUNIX with inline top-bar search.": "AUNIX के अंदर ही इनलाइन टॉप-बार सर्च के साथ अपने Home, Shorts, Subscriptions और History साफ़-सुथरे अंदाज़ में ब्राउज़ करें।",
      "No download clutter on feed cards": "फ़ीड कार्ड पर डाउनलोड बटन का शोर नहीं",
      "Inline search toggle in top bar": "टॉप बार में इनलाइन सर्च टॉगल",
      "Separate from your TWINS account": "आपके TWINS अकाउंट से बिल्कुल अलग",
      "Live Audio & 10-Band EQ": "लाइव ऑडियो और 10-बैंड EQ",
      "Studio-grade 32-bit float Media3 parametric equalizer with 10 RBJ bands, manual preamp, auto-headroom limiter, and audio-only streaming.": "10 RBJ बैंड, मैनुअल प्रीऐम्प, ऑटो-हेडरूम लिमिटर और ऑडियो-ओनली स्ट्रीमिंग के साथ स्टूडियो-ग्रेड 32-बिट फ़्लोट Media3 इक्वलाइज़र।",
      "31 Hz to 16 kHz parametric control": "31 Hz से 16 kHz पैरामीट्रिक कंट्रोल",
      "8 presets plus custom curves": "8 प्रीसेट और कस्टम कर्व",
      "Drops video segments in background": "बैकग्राउंड में वीडियो डेटा रोक देता है",
      "XiTrue Offline Stats": "XiTrue ऑफ़लाइन आंकड़े",
      "Private watch-time analytics, 34×7 heatmap, and 8 achievement ranks from Wood to Crimson — stored strictly on your phone.": "निजी वॉच-टाइम एनालिटिक्स, 34×7 हीटमैप और Wood से Crimson तक 8 रैंक — पूरी तरह आपके फ़ोन में।",
      "PNG & expiring offline HTML cards": "PNG और एक्सपायर होने वाले ऑफ़लाइन HTML कार्ड",
      "Incognito toggle pauses tracking": "Incognito मोड ट्रैकिंग रोक देता है",
      "No cloud profile required": "किसी क्लाउड प्रोफ़ाइल की ज़रूरत नहीं",
      "Home Hub": "होम हब",
      "One calm OLED canvas uniting Continue Watching, XiTrue streaks, YouTube, and TWINS rooms — zero ads, zero nested clutter.": "Continue Watching, XiTrue स्ट्रीक, YouTube और TWINS रूम्स को जोड़ने वाला एक शांत OLED इंटरफ़ेस — बिना विज्ञापन, बिना भीड़।",
      "Zero ads": "शून्य विज्ञापन",
      "Single-tap resume": "एक-टैप रिज़्यूम",
      "Universal Stream": "यूनिवर्सल स्ट्रीम",
      "Paste any link and resolve locally via Native, Piped, Invidious, Cobalt, or custom instances with seamless audio fallback.": "कोई भी लिंक पेस्ट करें और Native, Piped, Invidious, Cobalt या कस्टम इंस्टेंस से लोकली चलाएं, ऑडियो फ़ॉलबैक के साथ।",
      "Multi-engine": "मल्टी-इंजन",
      "Sign in to browse Home, Shorts, Subscriptions, and History cleanly with inline top-bar search and zero download clutter.": "इनलाइन टॉप-बार सर्च के साथ Home, Shorts, Subscriptions और History को साफ़-सुथरा ब्राउज़ करें।",
      "Inline search": "इनलाइन सर्च",
      "Clean feed": "साफ़ फ़ीड",
      "Player HUD & 10-Band EQ": "प्लेयर HUD और 10-बैंड EQ",
      "Gesture seek, brightness/volume zones, hold-for-2x, 32-bit float parametric EQ, and live TWINS chat drawer.": "जेस्चर सीक, ब्राइटनेस/वॉल्यूम ज़ोन, होल्ड-फ़ॉर-2x, 32-बिट फ़्लोट पैरामीट्रिक EQ और लाइव TWINS चैट ड्रॉअर।",
      "32-bit float EQ": "32-बिट फ़्लोट EQ",
      "Hold-for-2x": "होल्ड-फ़ॉर-2x",
      "TWINS Watch Parties": "TWINS वॉच पार्टीज़",
      "Host-authoritative sync with 5-sample NTP clock offset, 80–599 ms rate nudging, and zero-server Wi-Fi LAN mode.": "5-सैंपल NTP क्लॉक ऑफ़सेट, 80–599 ms रेट नजिंग और बिना सर्वर Wi-Fi LAN मोड के साथ सटीक सिंक।",
      "NTP clock sync": "NTP क्लॉक सिंक",
      // Core capabilities
      "Core capabilities": "मुख्य फ़ीचर्स",
      "Read technical FAQ": "तकनीकी FAQ पढ़ें",
      "Downloads": "डाउनलोड्स",
      "Sequential offline muxing": "क्रमिक ऑफ़लाइन मक्सिंग",
      "Video, audio, and FFmpeg/MediaMuxer merge reliably into local storage.": "वीडियो, ऑडियो और FFmpeg/MediaMuxer सीधे लोकल स्टोरेज में मर्ज होते हैं।",
      "Audio": "ऑडियो",
      "10-band parametric EQ": "10-बैंड पैरामीट्रिक EQ",
      "31 Hz to 16 kHz RBJ bands, manual preamp, and auto-headroom limiter.": "31 Hz से 16 kHz RBJ बैंड, मैनुअल प्रीऐम्प और ऑटो-हेडरूम लिमिटर।",
      "Privacy": "प्राइवेसी",
      "Custom DoH DNS": "कस्टम DoH DNS",
      "AdGuard DNS default with Cloudflare, Quad9, or custom resolvers.": "डिफ़ॉल्ट AdGuard DNS, साथ में Cloudflare, Quad9 या कस्टम रिज़ॉल्वर।",
      "Local": "लोकल",
      "Fast offline library": "तेज़ ऑफ़लाइन लाइब्रेरी",
      "Browse folders, playlists, and saved files with zero cloud dependency.": "बिना क्लाउड निर्भरता के फ़ोल्डर, प्लेलिस्ट और सेव की गई फ़ाइलें देखें।",
      // TWINS Strip
      "Host-authoritative sync": "होस्ट-आधारित सटीक सिंक",
      "Host online rooms over Supabase Realtime with room chat and roles, or switch to Wi-Fi LAN with zero external server.": "चैट और रोल के साथ Supabase Realtime पर ऑनलाइन रूम बनाएं, या बिना किसी बाहरी सर्वर के Wi-Fi LAN चुनें।",
      "How TWINS sync works": "TWINS सिंक कैसे काम करता है",
      "5-sample": "5-सैंपल",
      "NTP clock offset": "NTP क्लॉक ऑफ़सेट",
      "Rate nudge window": "रेट नजिंग विंडो",
      "Host stall pause": "होस्ट पॉज़ सुरक्षा",
      // Gallery
      "Mockups & live builds": "मॉकअप और लाइव बिल्ड",
      "Live captures": "लाइव कैप्चर",
      "Upcoming mockups": "आगामी मॉकअप",
      "All": "सभी",
      "Core UI": "मुख्य UI",
      "Player & Stats": "प्लेयर और आंकड़े",
      "TWINS & Themes": "TWINS और थीम",
      "Settings": "सेटिंग्स",
      "Clear": "साफ़ करें",
      "Preview site & app appearance": "वेबसाइट और ऐप थीम प्रीव्यू करें",
      "Library": "लाइब्रेरी",
      "Player HUD": "प्लेयर HUD",
      "Light Hero": "लाइट हीरो",
      "Network & DNS": "नेटवर्क और DNS",
      "Live build · Dark OLED": "लाइव बिल्ड · डार्क OLED",
      "Native & proxy engines": "Native और प्रॉक्सी इंजन",
      "Offline files & folders": "ऑफ़लाइन फ़ाइलें और फ़ोल्डर",
      "Muxed MP4/MP3/Opus": "मक्स्ड MP4/MP3/Opus",
      "Portrait controls & sheets": "पोर्ट्रेट कंट्रोल और शीट",
      "10-band float equalizer": "10-बैंड फ़्लोट इक्वलाइज़र",
      "Watch heatmap & ranks": "वॉच हीटमैप और रैंक",
      "Watch rooms & sync": "वॉच रूम और सिंक",
      "Crisp daylight theme": "साफ़ डे-लाइट थीम",
      "Grouped OLED preferences": "व्यवस्थित OLED सेटिंग्स",
      "DoH AdGuard filtering": "DoH AdGuard फ़िल्टरिंग",
      "Home (Mockup)": "होम (मॉकअप)",
      "Upcoming editorial hub": "आगामी एडिटोरियल हब",
      "YouTube (Mockup)": "YouTube (मॉकअप)",
      "Inline search & clean feed": "इनलाइन सर्च और साफ़ फ़ीड",
      "Player HUD (Mockup)": "प्लेयर HUD (मॉकअप)",
      "Hold-for-2x & quick grid": "होल्ड-फ़ॉर-2x और क्विक ग्रिड",
      "Live Audio (Mockup)": "लाइव ऑडियो (मॉकअप)",
      "Focused listening stage": "फ़ोकस्ड ऑडियो स्टेज",
      "TWINS Lobby (Mockup)": "TWINS लॉबी (मॉकअप)",
      "Drift readout & Sync now": "ड्रिफ्ट रीडआउट और Sync Now",
      "Light Hero (Mockup)": "लाइट हीरो (मॉकअप)",
      "Daylight high contrast": "उच्च कॉन्ट्रास्ट लाइट थीम",
      "Appearance (Mockup)": "अपीयरेंस (मॉकअप)",
      "Theme & accent list": "थीम और एक्सेंट सूची",
      // Download section
      "Download AUNIX for Android": "Android के लिए AUNIX डाउनलोड करें",
      "Full release archive": "सभी रिलीज़ देखें",
      "Recommended": "सुझाया गया",
      "All CPU architectures": "सभी CPU आर्किटेक्चर",
      "Download arm64-v8a": "arm64-v8a डाउनलोड करें",
      "Download Universal": "Universal डाउनलोड करें",
      "Copy SHA-256": "SHA-256 कॉपी करें",
      "Copy": "कॉपी",
      "Copied": "कॉपी हो गया",
      "Copy failed": "कॉपी विफल",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "अधिकांश आधुनिक 64-बिट ARM Android फ़ोनों के लिए। वही साइनिंग कुंजी से पुराने वर्ज़न पर आसानी से अपडेट होता है।",
      "Android build only · iOS coming soon": "केवल Android बिल्ड · iOS जल्द आ रहा है",
      "iOS Coming Soon": "iOS जल्द आ रहा है",
      "iOS (Coming Soon)": "iOS (जल्द आ रहा है)",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "अन्य CPU बिल्ड (armeabi-v7a, x86_64, x86)",
      "Verify SHA-256 checksum": "SHA-256 चेकसम जांचें",
      "Recent releases": "हाल की रिलीज़",
      "43-screen architecture map": "43-स्क्रीन आर्किटेक्चर मैप",
      "Send feedback or report a bug": "फ़ीडबैक भेजें या बग रिपोर्ट करें",
      "Compare the output hash against the published digest before installing.": "इंस्टॉल करने से पहले आउटपुट हैश को प्रकाशित चेकसम से मिलाएं।",
      "Launch & Auth": "लॉन्च और लॉगिन",
      "Media & Audio": "मीडिया और ऑडियो",
      "Social & Settings": "सोशल और सेटिंग्स",
      "Onboarding": "ऑनबोर्डिंग",
      "Auth & OTP": "लॉगिन और OTP",
      "YouTube": "YouTube",
      "DoH DNS": "DoH DNS",
      "Review": "रिव्यू",
      "Bug": "बग",
      "Feature": "नया फ़ीचर",
      "Optional: device model & Android version.": "वैकल्पिक: डिवाइस मॉडल और Android वर्ज़न।",
      "Write at least 10 characters.": "कम से कम 10 अक्षर लिखें।",
      "Submit on GitHub": "GitHub पर भेजें",
      "Copy draft": "ड्राफ़्ट कॉपी करें",
      "Hold to clear": "मिटाने के लिए दबाए रखें",
      "Build": "बिल्ड",
      "Size": "आकार",
      "Full SHA-256": "पूरा SHA-256",
      "Action": "एक्शन",
      "ABI": "ABI",
      "SHA-256": "SHA-256",
      // News & Closing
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
      "Release notes": "रिलीज़ नोट्स",
      "Get started with AUNIX": "AUNIX के साथ शुरुआत करें",
      "Read FAQ": "FAQ पढ़ें",
      // Footer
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
      "Troubleshooting": "समस्या समाधान",
      "TWINS Help": "TWINS सहायता",
      "DoH DNS Help": "DoH DNS सहायता",
      "43-screen map": "43-स्क्रीन मैप",
      "GitHub Repo": "GitHub रिपॉज़िटरी",
      "All Releases": "सभी रिलीज़",
      "Issues": "इश्यूज़",
      "OTA version.json": "OTA version.json",
      // iOS page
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
      "No IPA or TestFlight download is published yet. Follow GitHub Releases for status updates — avoid unofficial third-party mirrors claiming to host an iOS build.": "अभी कोई IPA या TestFlight बिल्ड प्रकाशित नहीं हुआ है। अपडेट के लिए GitHub Releases देखें — किसी भी अनौपचारिक थर्ड-पार्टी मिरर से बचें।",
      "Explore all 25 interactive Liquid Glass screens (Home, Stream, Library, Player, EQ, XiTrue, Settings) and the live WebGL glass shader lab.": "सभी 25 इंटरैक्टिव Liquid Glass स्क्रीन (Home, Stream, Library, Player, EQ, XiTrue, Settings) और लाइव WebGL ग्लास शेडर लैब देखें।",
      // Releases page
      "Releases & checksums": "रिलीज़ और चेकसम",
      "Latest APK checksums": "नवीनतम APK चेकसम",
      "All published releases": "सभी प्रकाशित रिलीज़",
      "Verify locally": "लोकली सत्यापित करें",
      "Fetching GitHub Releases…": "GitHub रिलीज़ लोड हो रही हैं…",
      "Release →": "रिलीज़ →",
      // FAQ page chrome, categories, chips, and ALL 24 questions
      "Quick answers.": "सीधे और साफ़ जवाब।",
      "Search all 24 answers across General, Installation, Downloads, Playback, Streaming, TWINS, Privacy & Security, and Compatibility.": "सामान्य, इंस्टॉलेशन, डाउनलोड, प्लेबैक, स्ट्रीमिंग, TWINS, प्राइवेसी और सुरक्षा व कम्पैटिबिलिटी के सभी 24 सवालों में खोजें।",
      "Try:": "खोजें:",
      "Update": "अपडेट",
      "General": "सामान्य",
      "Installation": "इंस्टॉलेशन",
      "Playback": "प्लेबैक",
      "Playback & Audio": "प्लेबैक और ऑडियो",
      "Streaming": "स्ट्रीमिंग",
      "TWINS Watch Party": "TWINS वॉच पार्टी",
      "Privacy & Security": "प्राइवेसी और सुरक्षा",
      "Compatibility": "कम्पैटिबिलिटी",
      "Compatibility & Support": "कम्पैटिबिलिटी और सहायता",
      "No matching answers found.": "कोई मिलता-जुलता जवाब नहीं मिला।",
      "Reset Search & Filters": "सर्च और फ़िल्टर रीसेट करें",
      "Still stuck on something?": "अभी भी कोई सवाल बाकी है?",
      "Open a GitHub Issue with your Android version and AUNIX build number, or jump to the Download Center.": "अपने Android वर्ज़न और AUNIX बिल्ड नंबर के साथ GitHub Issue खोलें, या डाउनलोड सेंटर पर जाएं।",
      "Submit Feedback / Issue": "फ़ीडबैक / इश्यू भेजें",
      "Download Center →": "डाउनलोड सेंटर →",
      "What is AUNIX?": "AUNIX क्या है?",
      "Is AUNIX free and ad-free?": "क्या AUNIX मुफ़्त और विज्ञापन-रहित है?",
      "Do I need an account to use AUNIX?": "क्या AUNIX इस्तेमाल करने के लिए अकाउंट ज़रूरी है?",
      "Should I download Small (arm64-v8a) or Universal?": "मुझे Small (arm64-v8a) डाउनलोड करना चाहिए या Universal?",
      "How do I update AUNIX in-app?": "ऐप के अंदर से AUNIX को कैसे अपडेट करें?",
      "Why does Google Play Protect warn when installing?": "इंस्टॉल करते समय Google Play Protect चेतावनी क्यों दिखाता है?",
      "Will updating erase my Library, playlists, or XiTrue stats?": "क्या अपडेट करने से मेरी Library, प्लेलिस्ट या XiTrue आंकड़े मिट जाएंगे?",
      "What formats can AUNIX download?": "AUNIX किन फ़ॉर्मेट में डाउनलोड कर सकता है?",
      "Why are there no download buttons on the YouTube tab?": "YouTube टैब पर डाउनलोड बटन क्यों नहीं हैं?",
      "Where is YouTube search now?": "अब YouTube सर्च कहाँ है?",
      "How does the 10-band equalizer work?": "10-बैंड इक्वलाइज़र कैसे काम करता है?",
      "How does Background Audio Mode save mobile data?": "बैकग्राउंड ऑडियो मोड मोबाइल डेटा कैसे बचाता है?",
      "What are XiTrue ranks and share cards?": "XiTrue रैंक और शेयर कार्ड क्या हैं?",
      "Which streaming engines and links are supported?": "कौन से स्ट्रीमिंग इंजन और लिंक समर्थित हैं?",
      "A link fails to load or buffers — what should I try?": "कोई लिंक लोड न हो या बफ़र करे — तो क्या करें?",
      "How does TWINS watch-party sync stay accurate?": "TWINS वॉच-पार्टी सिंक इतना सटीक कैसे रहता है?",
      "Can I use TWINS offline without an account or server?": "क्या मैं बिना अकाउंट या सर्वर के TWINS ऑफ़लाइन चला सकता हूँ?",
      "What happens if the host leaves an active room?": "अगर होस्ट किसी चालू रूम को छोड़ दे तो क्या होता है?",
      "How does the Custom DoH DNS AdBlocker work?": "कस्टम DoH DNS AdBlocker कैसे काम करता है?",
      "What data stays strictly on my device?": "कौन सा डेटा पूरी तरह मेरे डिवाइस पर ही रहता है?",
      "How do @usernames, 7-day cooldowns, and password resets work?": "@username, 7-दिन का कूलडाउन और पासवर्ड रीसेट कैसे काम करते हैं?",
      "How do I delete my TWINS account?": "अपना TWINS अकाउंट कैसे डिलीट करें?",
      "Which Android versions and phones are supported?": "कौन से Android वर्ज़न और फ़ोन समर्थित हैं?",
      "How do I report a bug with diagnostic logs?": "डायग्नोस्टिक लॉग के साथ बग कैसे रिपोर्ट करें?",
      // Redesign Mockup Studio UI
      "Upcoming UI": "आगामी UI",
      "Core": "मुख्य",
      "Discovery": "डिस्कवरी",
      "Player": "प्लेयर",
      "Profile": "प्रोफ़ाइल",
      "iOS Soon": "iOS जल्द",
      "Android →": "Android →",
      "Refraction": "अपवर्तन (Refraction)",
      "Chromatic": "क्रोमैटिक",
      "Liquid blur": "लिक्विड ब्लर",
      "Motion blur": "मोशन ब्लर",
      "Pinch": "पिंच",
      "Touch glow": "टच ग्लो",
      "Interactive App (25)": "इंटरैक्टिव ऐप (25)",
      "WebGL Shader": "WebGL शेडर",
      "Auto Demo": "ऑटो डेमो",
      "Expand": "बड़ा करें",
      "Core Tabs": "मुख्य टैब",
      "Discovery & Feeds": "डिस्कवरी और फ़ीड",
      "Player & EQ": "प्लेयर और EQ",
      "Profile & XiTrue": "प्रोफ़ाइल और XiTrue",
      "Settings & System": "सेटिंग्स और सिस्टम",
      "Light mode": "लाइट मोड",
      "Playlist Detail": "प्लेलिस्ट विवरण",
      "Downloads Manager": "डाउनलोड मैनेजर",
      "Onboarding (5-Page)": "ऑनबोर्डिंग (5-पेज)",
      "Global Search": "ग्लोबल सर्च",
      "Live Audio Stage": "लाइव ऑडियो स्टेज",
      "Import Playlists": "प्लेलिस्ट इम्पोर्ट",
      "Player Portrait HUD": "प्लेयर पोर्ट्रेट HUD",
      "Player Landscape HUD": "प्लेयर लैंडस्केप HUD",
      "Subtitles & Lyrics": "सबटाइटल और लिरिक्स",
      "10-Band EQ & Audio": "10-बैंड EQ और ऑडियो",
      "Up Next & PiP": "Up Next और PiP",
      "Account Info Only": "केवल अकाउंट जानकारी",
      "Sign In & Email OTP": "साइन इन और ईमेल OTP",
      "XiTrue Hub & Rank": "XiTrue हब और रैंक",
      "QR Card Scanner": "QR कार्ड स्कैनर",
      "Settings Main": "मुख्य सेटिंग्स",
      "Appearance & Themes": "अपीयरेंस और थीम",
      "DNS & Performance": "DNS और परफ़ॉर्मेंस",
      "Backup & Storage": "बैकअप और स्टोरेज",
      "Updater & Support": "अपडेटर और सहायता"
    },

    ru: {
      // Navigation & Chrome
      "Skip to content": "Перейти к содержимому",
      "Skip to FAQ": "Перейти к FAQ",
      "Skip to releases": "Перейти к релизам",
      "Overview": "Обзор",
      "Capabilities": "Возможности",
      "Screens": "Экраны",
      "Releases": "Релизы",
      "FAQ": "Вопросы",
      "Redesign": "Редизайн",
      "iOS": "iOS",
      "Download": "Скачать",
      "Download AUNIX": "Скачать AUNIX",
      "Android APK": "Android APK",
      "Download Android": "Скачать Android",
      "Dark": "Тёмная",
      "Light": "Светлая",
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
      "TWINS Sync": "Синхр. TWINS",
      "Offline Mux": "Офлайн Mux",
      "10-Band EQ": "10-полосный EQ",
      "Landscape Player HUD": "Альбомный плеер HUD",
      "Gestures, EQ & live chat": "Жесты, EQ и живой чат",
      "Live Audio": "Живое аудио",
      "Home & XiTrue Stats": "Главная и статистика XiTrue",
      "Pure OLED, offline-first": "Чистый OLED, офлайн-режим",
      // Showcase & Tour
      "Inside AUNIX": "Внутри AUNIX",
      "Explore all screens": "Все экраны",
      "Home & Continue Watching": "Главная и Продолжить просмотр",
      "Resume where you stopped, glance at your XiTrue streak, and jump straight into YouTube, Library, or TWINS without nested menus.": "Продолжайте с места остановки, следите за серией XiTrue и мгновенно переходите в YouTube, Медиатеку или TWINS без лишних меню.",
      "Zero ads, popups, or sponsored feeds": "Без рекламы, всплывающих окон и спонсорских лент",
      "Single-tap resume with local progress": "Продолжение в одно касание с локальным прогрессом",
      "Clean monochrome OLED styling": "Лаконичный монохромный стиль OLED",
      "Home": "Главная",
      "Resume, YouTube & quick spaces": "Продолжить, YouTube и разделы",
      "Stream": "Поток",
      "Native, Piped, Invidious & Cobalt": "Native, Piped, Invidious и Cobalt",
      "YouTube Feed": "Лента YouTube",
      "Subscriptions, Shorts & inline search": "Подписки, Shorts и встроенный поиск",
      "Audio & EQ": "Аудио и EQ",
      "10-band parametric float processor": "10-полосный параметрический процессор",
      "XiTrue Stats": "Статистика XiTrue",
      "Private offline heatmap & rank tiers": "Приватная офлайн-карта и ранги",
      "Universal Stream & Resolve": "Универсальный поток",
      "Paste any video or playlist link. Switch seamlessly between Native extraction, Piped, Invidious, Cobalt, or custom instances.": "Вставьте ссылку на видео или плейлист. Мгновенно переключайтесь между Native, Piped, Invidious, Cobalt и своими серверами.",
      "MP4, HLS, M3U, and social URLs": "Ссылки MP4, HLS, M3U и соцсетей",
      "Local fallback & cookie import": "Локальный резерв и импорт cookies",
      "Direct background audio handoff": "Мгновенный переход в фоновое аудио",
      "Focused YouTube Feed": "Чистая лента YouTube",
      "Sign in to browse your own Home, Shorts, Subscriptions, and History cleanly inside AUNIX with inline top-bar search.": "Войдите и смотрите свою Главную, Shorts, Подписки и Историю прямо в AUNIX со встроенным поиском в верхней панели.",
      "No download clutter on feed cards": "Никаких лишних кнопок загрузки на карточках",
      "Inline search toggle in top bar": "Встроенный поиск в верхней панели",
      "Separate from your TWINS account": "Отдельно от аккаунта TWINS",
      "Live Audio & 10-Band EQ": "Живое аудио и 10-полосный EQ",
      "Studio-grade 32-bit float Media3 parametric equalizer with 10 RBJ bands, manual preamp, auto-headroom limiter, and audio-only streaming.": "Студийный 32-битный параметрический эквалайзер Media3: 10 полос RBJ, ручной преамп, авто-лимитер и режим только аудио.",
      "31 Hz to 16 kHz parametric control": "Параметрическое управление 31 Гц – 16 кГц",
      "8 presets plus custom curves": "8 пресетов и свои кривые",
      "Drops video segments in background": "Отключает загрузку видео в фоне",
      "XiTrue Offline Stats": "Офлайн-статистика XiTrue",
      "Private watch-time analytics, 34×7 heatmap, and 8 achievement ranks from Wood to Crimson — stored strictly on your phone.": "Приватная аналитика просмотра, тепловая карта 34×7 и 8 рангов от Wood до Crimson — хранятся только на устройстве.",
      "PNG & expiring offline HTML cards": "PNG-карточки и офлайн HTML-карты со сроком",
      "Incognito toggle pauses tracking": "Режим инкогнито ставит запись на паузу",
      "No cloud profile required": "Облачный профиль не нужен",
      "Home Hub": "Главный экран",
      "One calm OLED canvas uniting Continue Watching, XiTrue streaks, YouTube, and TWINS rooms — zero ads, zero nested clutter.": "Спокойное OLED-пространство с Продолжить просмотр, серией XiTrue, YouTube и комнатами TWINS — без рекламы и лишних меню.",
      "Zero ads": "Без рекламы",
      "Single-tap resume": "Старт в 1 тап",
      "Universal Stream": "Универсальный поток",
      "Paste any link and resolve locally via Native, Piped, Invidious, Cobalt, or custom instances with seamless audio fallback.": "Вставьте любую ссылку и откройте её локально через Native, Piped, Invidious, Cobalt или свой сервер с резервом аудио.",
      "Multi-engine": "Мульти-движок",
      "Sign in to browse Home, Shorts, Subscriptions, and History cleanly with inline top-bar search and zero download clutter.": "Смотрите Главную, Shorts, Подписки и Историю со встроенным поиском и чистым интерфейсом без кнопок загрузки.",
      "Inline search": "Быстрый поиск",
      "Clean feed": "Чистая лента",
      "Player HUD & 10-Band EQ": "Плеер HUD и 10-полосный EQ",
      "Gesture seek, brightness/volume zones, hold-for-2x, 32-bit float parametric EQ, and live TWINS chat drawer.": "Жесты перемотки, яркости и громкости, удержание для 2x, 32-битный EQ и выдвижной чат TWINS.",
      "32-bit float EQ": "32-бит EQ",
      "Hold-for-2x": "Удержание 2x",
      "TWINS Watch Parties": "Совместный просмотр TWINS",
      "Host-authoritative sync with 5-sample NTP clock offset, 80–599 ms rate nudging, and zero-server Wi-Fi LAN mode.": "Синхронизация по хосту: 5-точечный NTP, подстройка скорости при расхождении 80–599 мс и режим Wi-Fi LAN без сервера.",
      "NTP clock sync": "NTP-синхронизация",
      // Core capabilities
      "Core capabilities": "Ключевые возможности",
      "Read technical FAQ": "Технический FAQ",
      "Downloads": "Загрузки",
      "Sequential offline muxing": "Надёжное офлайн-слияние",
      "Video, audio, and FFmpeg/MediaMuxer merge reliably into local storage.": "Видео и аудио объединяются через FFmpeg/MediaMuxer прямо в память устройства.",
      "Audio": "Аудио",
      "10-band parametric EQ": "10-полосный параметрический EQ",
      "31 Hz to 16 kHz RBJ bands, manual preamp, and auto-headroom limiter.": "Полосы RBJ 31 Гц – 16 кГц, ручной преамп и автоматический лимитер.",
      "Privacy": "Приватность",
      "Custom DoH DNS": "Пользовательский DoH DNS",
      "AdGuard DNS default with Cloudflare, Quad9, or custom resolvers.": "AdGuard DNS по умолчанию, а также Cloudflare, Quad9 и свои серверы.",
      "Local": "Локально",
      "Fast offline library": "Быстрая офлайн-медиатека",
      "Browse folders, playlists, and saved files with zero cloud dependency.": "Просматривайте папки, плейлисты и сохранённые файлы без облака.",
      // TWINS Strip
      "Host-authoritative sync": "Синхронизация от хоста",
      "Host online rooms over Supabase Realtime with room chat and roles, or switch to Wi-Fi LAN with zero external server.": "Создавайте онлайн-комнаты через Supabase Realtime с чатом и ролями или используйте Wi-Fi LAN без внешних серверов.",
      "How TWINS sync works": "Как работает TWINS",
      "5-sample": "5 замеров",
      "NTP clock offset": "Смещение часов NTP",
      "Rate nudge window": "Окно плавной подстройки",
      "Host stall pause": "Пауза при потере хоста",
      // Gallery
      "Mockups & live builds": "Макеты и живые сборки",
      "Live captures": "Живые снимки",
      "Upcoming mockups": "Новые макеты",
      "All": "Все",
      "Core UI": "Основной UI",
      "Player & Stats": "Плеер и статистика",
      "TWINS & Themes": "TWINS и темы",
      "Settings": "Настройки",
      "Clear": "Сбросить",
      "Preview site & app appearance": "Предпросмотр темы сайта и приложения",
      "Library": "Медиатека",
      "Player HUD": "Плеер HUD",
      "Light Hero": "Светлая тема",
      "Network & DNS": "Сеть и DNS",
      "Live build · Dark OLED": "Текущая сборка · Dark OLED",
      "Native & proxy engines": "Native и прокси-движки",
      "Offline files & folders": "Офлайн-файлы и папки",
      "Muxed MP4/MP3/Opus": "Готовые MP4/MP3/Opus",
      "Portrait controls & sheets": "Вертикальное управление",
      "10-band float equalizer": "10-полосный эквалайзер",
      "Watch heatmap & ranks": "Тепловая карта и ранги",
      "Watch rooms & sync": "Комнаты и синхронизация",
      "Crisp daylight theme": "Чёткая дневная тема",
      "Grouped OLED preferences": "Сгруппированные настройки",
      "DoH AdGuard filtering": "Фильтрация DoH AdGuard",
      "Home (Mockup)": "Главная (макет)",
      "Upcoming editorial hub": "Новый главный экран",
      "YouTube (Mockup)": "YouTube (макет)",
      "Inline search & clean feed": "Встроенный поиск и чистая лента",
      "Player HUD (Mockup)": "Плеер HUD (макет)",
      "Hold-for-2x & quick grid": "Удержание 2x и быстрая сетка",
      "Live Audio (Mockup)": "Живое аудио (макет)",
      "Focused listening stage": "Сфокусированный аудиоплеер",
      "TWINS Lobby (Mockup)": "Лобби TWINS (макет)",
      "Drift readout & Sync now": "Показатель сдвига и Sync Now",
      "Light Hero (Mockup)": "Светлая тема (макет)",
      "Daylight high contrast": "Высокий контраст днём",
      "Appearance (Mockup)": "Оформление (макет)",
      "Theme & accent list": "Выбор тем и акцентов",
      // Download section
      "Download AUNIX for Android": "Скачать AUNIX для Android",
      "Full release archive": "Весь архив релизов",
      "Recommended": "Рекомендуется",
      "All CPU architectures": "Все архитектуры CPU",
      "Download arm64-v8a": "Скачать arm64-v8a",
      "Download Universal": "Скачать Universal",
      "Copy SHA-256": "Копировать SHA-256",
      "Copy": "Копир.",
      "Copied": "Скопировано",
      "Copy failed": "Ошибка копирования",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "Для большинства современных 64-битных ARM-смартфонов Android. Обновляется поверх старых версий.",
      "Android build only · iOS coming soon": "Только сборка Android · iOS скоро",
      "iOS Coming Soon": "iOS скоро",
      "iOS (Coming Soon)": "iOS (скоро)",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "Другие сборки CPU (armeabi-v7a, x86_64, x86)",
      "Verify SHA-256 checksum": "Проверить SHA-256",
      "Recent releases": "Последние релизы",
      "43-screen architecture map": "Карта архитектуры (43 экрана)",
      "Send feedback or report a bug": "Отправить отзыв или сообщить об ошибке",
      "Compare the output hash against the published digest before installing.": "Перед установкой сравните вычисленный хэш с опубликованным значением.",
      "Launch & Auth": "Запуск и вход",
      "Media & Audio": "Медиа и аудио",
      "Social & Settings": "Общение и настройки",
      "Onboarding": "Онбординг",
      "Auth & OTP": "Вход и OTP",
      "YouTube": "YouTube",
      "DoH DNS": "DoH DNS",
      "Review": "Отзыв",
      "Bug": "Ошибка",
      "Feature": "Идея",
      "Optional: device model & Android version.": "Необязательно: модель и версия Android.",
      "Write at least 10 characters.": "Напишите не менее 10 символов.",
      "Submit on GitHub": "Отправить на GitHub",
      "Copy draft": "Скопировать черновик",
      "Hold to clear": "Удерживайте для очистки",
      "Build": "Сборка",
      "Size": "Размер",
      "Full SHA-256": "Полный SHA-256",
      "Action": "Действие",
      "ABI": "ABI",
      "SHA-256": "SHA-256",
      // News & Closing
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
      "Release notes": "Описание релиза",
      "Get started with AUNIX": "Начните работу с AUNIX",
      "Read FAQ": "Открыть FAQ",
      // Footer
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
      "Troubleshooting": "Решение проблем",
      "TWINS Help": "Помощь по TWINS",
      "DoH DNS Help": "Помощь по DoH DNS",
      "43-screen map": "Карта 43 экранов",
      "GitHub Repo": "Репозиторий GitHub",
      "All Releases": "Все релизы",
      "Issues": "Задачи и баги",
      "OTA version.json": "OTA version.json",
      // iOS page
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
      // Releases page
      "Releases & checksums": "Релизы и контрольные суммы",
      "Latest APK checksums": "Контрольные суммы новых APK",
      "All published releases": "Все опубликованные релизы",
      "Verify locally": "Локальная проверка",
      "Fetching GitHub Releases…": "Загрузка релизов с GitHub…",
      "Release →": "Релиз →",
      // FAQ page chrome, categories, chips, and ALL 24 questions
      "Quick answers.": "Быстрые ответы.",
      "Search all 24 answers across General, Installation, Downloads, Playback, Streaming, TWINS, Privacy & Security, and Compatibility.": "Поиск по всем 24 ответам: Общие, Установка, Загрузки, Воспроизведение, Стриминг, TWINS, Приватность и Совместимость.",
      "Try:": "Запросы:",
      "Update": "Обновление",
      "General": "Общие",
      "Installation": "Установка",
      "Playback": "Плеер",
      "Playback & Audio": "Воспроизведение и аудио",
      "Streaming": "Стриминг",
      "TWINS Watch Party": "Совместный просмотр TWINS",
      "Privacy & Security": "Приватность и безопасность",
      "Compatibility": "Совместимость",
      "Compatibility & Support": "Совместимость и поддержка",
      "No matching answers found.": "Подходящие ответы не найдены.",
      "Reset Search & Filters": "Сбросить поиск и фильтры",
      "Still stuck on something?": "Остались вопросы?",
      "Open a GitHub Issue with your Android version and AUNIX build number, or jump to the Download Center.": "Создайте Issue на GitHub, указав версию Android и номер сборки AUNIX, или перейдите к загрузкам.",
      "Submit Feedback / Issue": "Отправить отзыв / баг",
      "Download Center →": "Центр загрузок →",
      "What is AUNIX?": "Что такое AUNIX?",
      "Is AUNIX free and ad-free?": "AUNIX бесплатен и без рекламы?",
      "Do I need an account to use AUNIX?": "Нужен ли аккаунт для использования AUNIX?",
      "Should I download Small (arm64-v8a) or Universal?": "Какую сборку выбрать: Small (arm64-v8a) или Universal?",
      "How do I update AUNIX in-app?": "Как обновить AUNIX внутри приложения?",
      "Why does Google Play Protect warn when installing?": "Почему Google Play Protect показывает предупреждение при установке?",
      "Will updating erase my Library, playlists, or XiTrue stats?": "Удалятся ли медиатека, плейлисты или статистика XiTrue при обновлении?",
      "What formats can AUNIX download?": "В каких форматах AUNIX скачивает медиа?",
      "Why are there no download buttons on the YouTube tab?": "Почему во вкладке YouTube нет кнопок загрузки?",
      "Where is YouTube search now?": "Где теперь поиск по YouTube?",
      "How does the 10-band equalizer work?": "Как работает 10-полосный эквалайзер?",
      "How does Background Audio Mode save mobile data?": "Как фоновый аудиорежим экономит мобильный трафик?",
      "What are XiTrue ranks and share cards?": "Что такое ранги и карточки XiTrue?",
      "Which streaming engines and links are supported?": "Какие движки стриминга и ссылки поддерживаются?",
      "A link fails to load or buffers — what should I try?": "Ссылка не загружается или буферизуется — что попробовать?",
      "How does TWINS watch-party sync stay accurate?": "Как TWINS обеспечивает точную синхронизацию?",
      "Can I use TWINS offline without an account or server?": "Можно ли использовать TWINS офлайн без аккаунта и сервера?",
      "What happens if the host leaves an active room?": "Что происходит, если хост покидает активную комнату?",
      "How does the Custom DoH DNS AdBlocker work?": "Как работает блокировщик рекламы Custom DoH DNS?",
      "What data stays strictly on my device?": "Какие данные остаются исключительно на устройстве?",
      "How do @usernames, 7-day cooldowns, and password resets work?": "Как работают @имена, задержка 7 дней и сброс пароля?",
      "How do I delete my TWINS account?": "Как удалить свой аккаунт TWINS?",
      "Which Android versions and phones are supported?": "Какие версии Android и смартфоны поддерживаются?",
      "How do I report a bug with diagnostic logs?": "Как сообщить об ошибке с диагностическими логами?",
      // Redesign Mockup Studio UI
      "Upcoming UI": "Скоро · UI",
      "Core": "Основное",
      "Discovery": "Поиск и лента",
      "Player": "Плеер",
      "Profile": "Профиль",
      "iOS Soon": "iOS скоро",
      "Android →": "Android →",
      "Refraction": "Преломление",
      "Chromatic": "Хроматика",
      "Liquid blur": "Жидкий блюр",
      "Motion blur": "Размытие",
      "Pinch": "Сжатие",
      "Touch glow": "Подсветка",
      "Interactive App (25)": "Интерактив (25)",
      "WebGL Shader": "WebGL-шейдер",
      "Auto Demo": "Авто-демо",
      "Expand": "Открыть",
      "Core Tabs": "Основные вкладки",
      "Discovery & Feeds": "Ленты и поиск",
      "Player & EQ": "Плеер и EQ",
      "Profile & XiTrue": "Профиль и XiTrue",
      "Settings & System": "Настройки и система",
      "Light mode": "Светлая тема",
      "Playlist Detail": "Детали плейлиста",
      "Downloads Manager": "Менеджер загрузок",
      "Onboarding (5-Page)": "Онбординг (5 стр.)",
      "Global Search": "Глобальный поиск",
      "Live Audio Stage": "Живой аудиоэкран",
      "Import Playlists": "Импорт плейлистов",
      "Player Portrait HUD": "Плеер (портрет)",
      "Player Landscape HUD": "Плеер (альбом)",
      "Subtitles & Lyrics": "Субтитры и текст",
      "10-Band EQ & Audio": "10-полос EQ и аудио",
      "Up Next & PiP": "Далее и PiP",
      "Account Info Only": "Данные аккаунта",
      "Sign In & Email OTP": "Вход и Email OTP",
      "XiTrue Hub & Rank": "Центр XiTrue и ранги",
      "QR Card Scanner": "Сканер QR-карт",
      "Settings Main": "Главные настройки",
      "Appearance & Themes": "Оформление и темы",
      "DNS & Performance": "DNS и скорость",
      "Backup & Storage": "Бэкап и память",
      "Updater & Support": "Обновления и помощь"
    },

    zh: {
      // Navigation & Chrome
      "Skip to content": "跳转到正文",
      "Skip to FAQ": "跳转到常见问题",
      "Skip to releases": "跳转到版本发布",
      "Overview": "概览",
      "Capabilities": "核心功能",
      "Screens": "界面预览",
      "Releases": "版本发布",
      "FAQ": "常见问题",
      "Redesign": "新设计",
      "iOS": "iOS",
      "Download": "下载",
      "Download AUNIX": "下载 AUNIX",
      "Android APK": "Android APK",
      "Download Android": "下载 Android 版",
      "Dark": "深色",
      "Light": "浅色",
      // Hero
      "Your media. Your way.": "你的媒体，由你掌控。",
      "Ad-free Android player, offline downloader, 10-band EQ, and synced watch parties.": "无广告 Android 播放器、离线下载、10 段 EQ 与同步观影。",
      "Other builds & SHA-256": "其他架构与 SHA-256",
      "Android only": "仅支持 Android",
      "iOS coming soon": "iOS 即将推出",
      "NEW Redesign UI Mockup (Upcoming) →": "全新 UI 重设计原型（即将推出）→",
      "NEW Redesign Mockup →": "全新 UI 原型 →",
      "NEW Redesign UI Mockup": "全新重设计 UI 原型",
      "NEW Redesign Mockup": "全新 UI 原型",
      "TWINS Sync": "TWINS 同步",
      "Offline Mux": "离线混流",
      "10-Band EQ": "10 段 EQ",
      "Landscape Player HUD": "横屏播放器 HUD",
      "Gestures, EQ & live chat": "手势、EQ 与实时聊天",
      "Live Audio": "纯粹音频",
      "Home & XiTrue Stats": "首页与 XiTrue 统计",
      "Pure OLED, offline-first": "纯粹 OLED，离线优先",
      // Showcase & Tour
      "Inside AUNIX": "探索 AUNIX",
      "Explore all screens": "浏览全部界面",
      "Home & Continue Watching": "首页与继续观看",
      "Resume where you stopped, glance at your XiTrue streak, and jump straight into YouTube, Library, or TWINS without nested menus.": "从上次中断处无缝续播，一眼查看 XiTrue 连续记录，无需层层菜单即可直达 YouTube、媒体库或 TWINS。",
      "Zero ads, popups, or sponsored feeds": "零广告、零弹窗、零赞助推荐",
      "Single-tap resume with local progress": "本地记录进度，一键继续播放",
      "Clean monochrome OLED styling": "克制纯粹的 OLED 黑白视觉",
      "Home": "首页",
      "Resume, YouTube & quick spaces": "续播、YouTube 与快捷入口",
      "Stream": "流媒体",
      "Native, Piped, Invidious & Cobalt": "Native、Piped、Invidious 与 Cobalt",
      "YouTube Feed": "YouTube 订阅流",
      "Subscriptions, Shorts & inline search": "订阅、Shorts 与顶部内联搜索",
      "Audio & EQ": "音频与 EQ",
      "10-band parametric float processor": "10 段参数浮点音频处理器",
      "XiTrue Stats": "XiTrue 统计",
      "Private offline heatmap & rank tiers": "私密离线热力图与段位系统",
      "Universal Stream & Resolve": "全能流媒体解析",
      "Paste any video or playlist link. Switch seamlessly between Native extraction, Piped, Invidious, Cobalt, or custom instances.": "粘贴任意视频或播放列表链接，即可在 Native、Piped、Invidious、Cobalt 或自建实例之间自由切换。",
      "MP4, HLS, M3U, and social URLs": "支持 MP4、HLS、M3U 及社交平台链接",
      "Local fallback & cookie import": "本地回退与 Cookie 导入",
      "Direct background audio handoff": "一键无缝切换至后台音频",
      "Focused YouTube Feed": "清爽的 YouTube 浏览体验",
      "Sign in to browse your own Home, Shorts, Subscriptions, and History cleanly inside AUNIX with inline top-bar search.": "登录后即可在 AUNIX 内清爽浏览个人首页、Shorts、订阅与历史记录，并使用顶部内联搜索。",
      "No download clutter on feed cards": "卡片界面简洁，无多余下载按钮",
      "Inline search toggle in top bar": "顶部栏内置一键搜索切换",
      "Separate from your TWINS account": "与 TWINS 账号完全独立",
      "Live Audio & 10-Band EQ": "纯粹音频与 10 段均衡器",
      "Studio-grade 32-bit float Media3 parametric equalizer with 10 RBJ bands, manual preamp, auto-headroom limiter, and audio-only streaming.": "专业级 32 位浮点 Media3 参数均衡器，具备 10 段 RBJ 频段、手动前级增益、自动余量限幅与纯音频流模式。",
      "31 Hz to 16 kHz parametric control": "31 Hz 至 16 kHz 精细参数调节",
      "8 presets plus custom curves": "内置 8 组预设并支持自定义曲线",
      "Drops video segments in background": "后台播放自动停止拉取视频流",
      "XiTrue Offline Stats": "XiTrue 离线观看统计",
      "Private watch-time analytics, 34×7 heatmap, and 8 achievement ranks from Wood to Crimson — stored strictly on your phone.": "私密观看时长分析、34×7 活跃热力图与 Wood 至 Crimson 共 8 大段位，数据严格保存在本机。",
      "PNG & expiring offline HTML cards": "支持 PNG 分享图与限时离线 HTML 卡片",
      "Incognito toggle pauses tracking": "无痕模式一键暂停记录",
      "No cloud profile required": "无需登录任何云端账号",
      "Home Hub": "首页中心",
      "One calm OLED canvas uniting Continue Watching, XiTrue streaks, YouTube, and TWINS rooms — zero ads, zero nested clutter.": "一个安静克制的 OLED 界面，将续播、XiTrue 连续记录、YouTube 与 TWINS 房间融为一体，零广告无干扰。",
      "Zero ads": "零广告",
      "Single-tap resume": "一键续播",
      "Universal Stream": "全能流媒体",
      "Paste any link and resolve locally via Native, Piped, Invidious, Cobalt, or custom instances with seamless audio fallback.": "粘贴任意链接，即可通过 Native、Piped、Invidious、Cobalt 或自建服务器本地解析，并支持平滑音频回退。",
      "Multi-engine": "多引擎切换",
      "Sign in to browse Home, Shorts, Subscriptions, and History cleanly with inline top-bar search and zero download clutter.": "登录浏览首页、Shorts、订阅与历史，配备顶部内联搜索与零干扰清爽排版。",
      "Inline search": "内联搜索",
      "Clean feed": "纯净信息流",
      "Player HUD & 10-Band EQ": "播放器 HUD 与 10 段 EQ",
      "Gesture seek, brightness/volume zones, hold-for-2x, 32-bit float parametric EQ, and live TWINS chat drawer.": "手势快进、分区亮度/音量、长按 2 倍速、32 位浮点参数均衡器以及实时 TWINS 聊天抽屉。",
      "32-bit float EQ": "32 位浮点 EQ",
      "Hold-for-2x": "长按 2 倍速",
      "TWINS Watch Parties": "TWINS 同步观影派对",
      "Host-authoritative sync with 5-sample NTP clock offset, 80–599 ms rate nudging, and zero-server Wi-Fi LAN mode.": "房主权威同步：5 次采样 NTP 时钟校准、80–599 ms 微调变速以及免服务器的 Wi-Fi 局域网模式。",
      "NTP clock sync": "NTP 时钟同步",
      // Core capabilities
      "Core capabilities": "核心能力",
      "Read technical FAQ": "查看技术 FAQ",
      "Downloads": "下载",
      "Sequential offline muxing": "稳定的离线顺序混流",
      "Video, audio, and FFmpeg/MediaMuxer merge reliably into local storage.": "视频流与音频流经由 FFmpeg/MediaMuxer 稳定封装至本地存储。",
      "Audio": "音频",
      "10-band parametric EQ": "10 段参数均衡器",
      "31 Hz to 16 kHz RBJ bands, manual preamp, and auto-headroom limiter.": "31 Hz–16 kHz RBJ 频段、手动前级与自动余量限幅。",
      "Privacy": "隐私",
      "Custom DoH DNS": "自定义 DoH DNS",
      "AdGuard DNS default with Cloudflare, Quad9, or custom resolvers.": "默认 AdGuard DNS，并支持 Cloudflare、Quad9 或自定义解析器。",
      "Local": "本地",
      "Fast offline library": "高速离线媒体库",
      "Browse folders, playlists, and saved files with zero cloud dependency.": "无需云端依赖，畅快浏览本地文件夹、播放列表与已保存文件。",
      // TWINS Strip
      "Host-authoritative sync": "房主权威同步",
      "Host online rooms over Supabase Realtime with room chat and roles, or switch to Wi-Fi LAN with zero external server.": "通过 Supabase Realtime 创建带聊天与权限的在线房间，或切换至无需外网服务器的 Wi-Fi 局域网。",
      "How TWINS sync works": "TWINS 同步原理",
      "5-sample": "5 次采样",
      "NTP clock offset": "NTP 时钟校准",
      "Rate nudge window": "平滑变速窗口",
      "Host stall pause": "房主掉线保护",
      // Gallery
      "Mockups & live builds": "设计原型与实机截图",
      "Live captures": "实机截图",
      "Upcoming mockups": "即将推出的原型",
      "All": "全部",
      "Core UI": "核心界面",
      "Player & Stats": "播放器与统计",
      "TWINS & Themes": "TWINS 与主题",
      "Settings": "设置",
      "Clear": "清除",
      "Preview site & app appearance": "预览网站与客户端外观主题",
      "Library": "媒体库",
      "Player HUD": "播放器 HUD",
      "Light Hero": "浅色主题",
      "Network & DNS": "网络与 DNS",
      "Live build · Dark OLED": "实机版本 · 深色 OLED",
      "Native & proxy engines": "原生与代理引擎",
      "Offline files & folders": "离线文件与文件夹",
      "Muxed MP4/MP3/Opus": "封装 MP4/MP3/Opus",
      "Portrait controls & sheets": "竖屏控制与底部面板",
      "10-band float equalizer": "10 段浮点均衡器",
      "Watch heatmap & ranks": "观看热力图与段位",
      "Watch rooms & sync": "观影房间与同步",
      "Crisp daylight theme": "通透日间浅色主题",
      "Grouped OLED preferences": "分组 OLED 偏好设置",
      "DoH AdGuard filtering": "DoH AdGuard 过滤",
      "Home (Mockup)": "首页（原型）",
      "Upcoming editorial hub": "新版极简信息首页",
      "YouTube (Mockup)": "YouTube（原型）",
      "Inline search & clean feed": "内联搜索与纯净信息流",
      "Player HUD (Mockup)": "播放器 HUD（原型）",
      "Hold-for-2x & quick grid": "长按 2 倍速与快捷面板",
      "Live Audio (Mockup)": "纯粹音频（原型）",
      "Focused listening stage": "沉浸式纯音频界面",
      "TWINS Lobby (Mockup)": "TWINS 大厅（原型）",
      "Drift readout & Sync now": "实时延迟显示与一键同步",
      "Light Hero (Mockup)": "浅色主题（原型）",
      "Daylight high contrast": "高对比日间视觉",
      "Appearance (Mockup)": "外观（原型）",
      "Theme & accent list": "主题与强调色列表",
      // Download section
      "Download AUNIX for Android": "下载 Android 版 AUNIX",
      "Full release archive": "全部历史版本",
      "Recommended": "推荐",
      "All CPU architectures": "全 CPU 架构",
      "Download arm64-v8a": "下载 arm64-v8a",
      "Download Universal": "下载通用版",
      "Copy SHA-256": "复制 SHA-256",
      "Copy": "复制",
      "Copied": "已复制",
      "Copy failed": "复制失败",
      "Built for most modern 64-bit ARM Android phones. Same signing key updates cleanly over older builds.": "专为大多数现代 64 位 ARM Android 手机打造，使用相同签名密钥可直接覆盖升级。",
      "Android build only · iOS coming soon": "目前仅提供 Android 构建 · iOS 即将推出",
      "iOS Coming Soon": "iOS 即将推出",
      "iOS (Coming Soon)": "iOS（即将推出）",
      "Other CPU builds (armeabi-v7a, x86_64, x86)": "其他 CPU 版本（armeabi-v7a、x86_64、x86）",
      "Verify SHA-256 checksum": "校验 SHA-256 哈希",
      "Recent releases": "近期版本",
      "43-screen architecture map": "43 页应用架构地图",
      "Send feedback or report a bug": "提交反馈或报告问题",
      "Compare the output hash against the published digest before installing.": "安装前请将本地计算出的哈希值与官方公布的校验值进行核对。",
      "Launch & Auth": "启动与认证",
      "Media & Audio": "媒体与音频",
      "Social & Settings": "社交与设置",
      "Onboarding": "引导页",
      "Auth & OTP": "登录与验证码",
      "YouTube": "YouTube",
      "DoH DNS": "DoH DNS",
      "Review": "评价",
      "Bug": "缺陷",
      "Feature": "建议",
      "Optional: device model & Android version.": "可选：设备型号与 Android 版本。",
      "Write at least 10 characters.": "请至少输入 10 个字符。",
      "Submit on GitHub": "前往 GitHub 提交",
      "Copy draft": "复制草稿",
      "Hold to clear": "长按清空",
      "Build": "构建版本",
      "Size": "大小",
      "Full SHA-256": "完整 SHA-256",
      "Action": "操作",
      "ABI": "架构 ABI",
      "SHA-256": "SHA-256",
      // News & Closing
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
      "Release notes": "更新说明",
      "Get started with AUNIX": "立即体验 AUNIX",
      "Read FAQ": "查看 FAQ",
      // Footer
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
      "Troubleshooting": "故障排查",
      "TWINS Help": "TWINS 帮助",
      "DoH DNS Help": "DoH DNS 帮助",
      "43-screen map": "43 页架构图",
      "GitHub Repo": "GitHub 仓库",
      "All Releases": "全部版本",
      "Issues": "问题反馈",
      "OTA version.json": "OTA version.json",
      // iOS page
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
      // Releases page
      "Releases & checksums": "版本与校验值",
      "Latest APK checksums": "最新 APK 校验值",
      "All published releases": "全部已发布版本",
      "Verify locally": "本地校验",
      "Fetching GitHub Releases…": "正在拉取 GitHub Releases…",
      "Release →": "查看版本 →",
      // FAQ page chrome, categories, chips, and ALL 24 questions
      "Quick answers.": "常见解答。",
      "Search all 24 answers across General, Installation, Downloads, Playback, Streaming, TWINS, Privacy & Security, and Compatibility.": "检索全部 24 条解答，涵盖常规、安装、下载、播放、流媒体、TWINS、隐私安全与兼容性。",
      "Try:": "热门：",
      "Update": "更新",
      "General": "常规",
      "Installation": "安装与升级",
      "Playback": "播放",
      "Playback & Audio": "播放与音频",
      "Streaming": "流媒体",
      "TWINS Watch Party": "TWINS 观影派对",
      "Privacy & Security": "隐私与安全",
      "Compatibility": "兼容性",
      "Compatibility & Support": "兼容性与支持",
      "No matching answers found.": "未找到匹配的解答。",
      "Reset Search & Filters": "重置搜索与筛选",
      "Still stuck on something?": "还有其他疑问？",
      "Open a GitHub Issue with your Android version and AUNIX build number, or jump to the Download Center.": "请附上您的 Android 版本与 AUNIX 构建号提交 GitHub Issue，或返回下载中心。",
      "Submit Feedback / Issue": "提交反馈 / Issue",
      "Download Center →": "下载中心 →",
      "What is AUNIX?": "什么是 AUNIX？",
      "Is AUNIX free and ad-free?": "AUNIX 是免费且无广告的吗？",
      "Do I need an account to use AUNIX?": "使用 AUNIX 需要注册账号吗？",
      "Should I download Small (arm64-v8a) or Universal?": "应该下载 Small (arm64-v8a) 还是通用版 (Universal)？",
      "How do I update AUNIX in-app?": "如何在应用内更新 AUNIX？",
      "Why does Google Play Protect warn when installing?": "安装时为何会出现 Google Play Protect 警告？",
      "Will updating erase my Library, playlists, or XiTrue stats?": "覆盖更新会丢失我的媒体库、播放列表或 XiTrue 数据吗？",
      "What formats can AUNIX download?": "AUNIX 支持下载哪些音视频格式？",
      "Why are there no download buttons on the YouTube tab?": "为什么 YouTube 标签页没有下载按钮？",
      "Where is YouTube search now?": "现在在哪里搜索 YouTube 视频？",
      "How does the 10-band equalizer work?": "10 段均衡器是如何工作的？",
      "How does Background Audio Mode save mobile data?": "后台纯音频模式是如何节省流量的？",
      "What are XiTrue ranks and share cards?": "什么是 XiTrue 段位和分享卡片？",
      "Which streaming engines and links are supported?": "支持哪些流媒体引擎和视频链接？",
      "A link fails to load or buffers — what should I try?": "链接无法加载或持续缓冲时该怎么办？",
      "How does TWINS watch-party sync stay accurate?": "TWINS 观影派对是如何保持精准同步的？",
      "Can I use TWINS offline without an account or server?": "没有账号或服务器时可以离线使用 TWINS 吗？",
      "What happens if the host leaves an active room?": "如果房主离开正在进行的房间会怎样？",
      "How does the Custom DoH DNS AdBlocker work?": "自定义 DoH DNS 广告拦截是如何工作的？",
      "What data stays strictly on my device?": "哪些数据严格保存在我的本机上？",
      "How do @usernames, 7-day cooldowns, and password resets work?": "@用户名、7 天冷却期与密码重置规则是什么？",
      "How do I delete my TWINS account?": "如何注销并删除我的 TWINS 账号？",
      "Which Android versions and phones are supported?": "支持哪些 Android 版本和机型？",
      "How do I report a bug with diagnostic logs?": "如何附带诊断日志提交 Bug 报告？",
      // Redesign Mockup Studio UI
      "Upcoming UI": "即将推出 UI",
      "Core": "核心",
      "Discovery": "发现",
      "Player": "播放器",
      "Profile": "个人中心",
      "iOS Soon": "iOS 即将",
      "Android →": "Android →",
      "Refraction": "光学折射",
      "Chromatic": "色散边缘",
      "Liquid blur": "液态模糊",
      "Motion blur": "动态模糊",
      "Pinch": "沙漏挤压",
      "Touch glow": "触控高光",
      "Interactive App (25)": "交互式应用 (25)",
      "WebGL Shader": "WebGL 着色器",
      "Auto Demo": "自动演示",
      "Expand": "放大预览",
      "Core Tabs": "核心标签页",
      "Discovery & Feeds": "发现与信息流",
      "Player & EQ": "播放器与均衡器",
      "Profile & XiTrue": "个人中心与 XiTrue",
      "Settings & System": "设置与系统",
      "Light mode": "浅色模式",
      "Playlist Detail": "播放列表详情",
      "Downloads Manager": "下载管理器",
      "Onboarding (5-Page)": "引导页（5 页）",
      "Global Search": "全局搜索",
      "Live Audio Stage": "纯粹音频舞台",
      "Import Playlists": "导入播放列表",
      "Player Portrait HUD": "竖屏播放器 HUD",
      "Player Landscape HUD": "横屏播放器 HUD",
      "Subtitles & Lyrics": "字幕与歌词",
      "10-Band EQ & Audio": "10 段 EQ 与音频",
      "Up Next & PiP": "接下来播放与画中画",
      "Account Info Only": "仅账号信息",
      "Sign In & Email OTP": "登录与邮箱 OTP",
      "XiTrue Hub & Rank": "XiTrue 中心与段位",
      "QR Card Scanner": "二维码卡片扫描",
      "Settings Main": "设置主界面",
      "Appearance & Themes": "外观与主题",
      "DNS & Performance": "DNS 与性能",
      "Backup & Storage": "备份与存储",
      "Updater & Support": "更新器与支持"
    }
  };

  // Rich HTML translations preserving inline <strong>, <code>, <a>, <em>, <ul><li>
  const BY_SELECTOR_HTML = {
    // --- All 24 FAQ Answers ---
    "#what-is-yplay .faq-body": {
      hi: `<p>AUNIX एक नेटिव Android 10&ndash;16 वीडियो और ऑडियो प्लेयर है जिसे Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code> और इनबिल्ट FFmpeg के साथ बनाया गया है। इसमें तेज़ स्ट्रीमिंग, ऑफ़लाइन मक्स्ड डाउनलोड, 32-बिट फ़्लोट 10-बैंड इक्वलाइज़र, Custom DoH DNS फ़िल्टरिंग, ऑन-डिवाइस XiTrue आंकड़े और TWINS वॉच पार्टीज़ सब एक ही ऐप में मिलते हैं।</p>`,
      ru: `<p>AUNIX — это нативный видео- и аудиоплеер для Android 10&ndash;16 на базе Kotlin, Jetpack Compose, Media3 (ExoPlayer), NewPipeExtractor, <code>yt-dlp</code> и встроенного FFmpeg. Он объединяет быстрый стриминг, офлайн-загрузку со слиянием дорожек, 32-битный 10-полосный эквалайзер, Custom DoH DNS, локальную статистику XiTrue и совместный просмотр TWINS.</p>`,
      zh: `<p>AUNIX 是一款原生 Android 10&ndash;16 音视频播放器，基于 Kotlin、Jetpack Compose、Media3 (ExoPlayer)、NewPipeExtractor、<code>yt-dlp</code> 与内置 FFmpeg 构建，将流畅流媒体、离线混流下载、32 位浮点 10 段均衡器、自定义 DoH DNS 过滤、本地 XiTrue 统计与 TWINS 观影派对融为一体。</p>`
    },
    "#free-and-adfree .faq-body": {
      hi: `<p>हाँ। AUNIX पूरी तरह विज्ञापन-रहित है — कोई विज्ञापन, पॉपअप, सब्सक्रिप्शन या पेड प्लान नहीं है। सभी फ़ीचर्स शुरुआत से ही अनलॉक रहते हैं।</p>`,
      ru: `<p>Да. В AUNIX полностью отсутствуют реклама, всплывающие окна, подписки и платные тарифы — все функции доступны сразу.</p>`,
      zh: `<p>是的。AUNIX 零广告、零弹窗、无订阅也无任何付费等级，所有功能开箱即用。</p>`
    },
    "#account-needed .faq-body": {
      hi: `<p>नहीं। स्ट्रीमिंग, ऑफ़लाइन डाउनलोड, YouTube फ़ीड, लोकल Library, 10-बैंड EQ और XiTrue आंकड़े <strong>बिना लॉगिन के</strong> काम करते हैं। TWINS अकाउंट केवल तभी चाहिए जब आप ऑनलाइन सिंक रूम बनाना चाहते हों, फ्रेंड स्ट्रीक रखना चाहते हों या <code>@username</code> से दोस्त जोड़ना चाहते हों।</p>`,
      ru: `<p>Нет. Стриминг, офлайн-загрузки, лента YouTube, локальная медиатека, 10-полосный EQ и статистика XiTrue работают <strong>без входа в аккаунт</strong>. Аккаунт TWINS нужен только для онлайн-комнат, серий с друзьями и добавления по <code>@username</code>.</p>`,
      zh: `<p>不需要。流媒体播放、离线下载、YouTube 订阅流、本地媒体库、10 段 EQ 与 XiTrue 统计全部<strong>无需登录</strong>。只有在创建在线同步房间、记录好友连续互动或通过 <code>@username</code> 添加好友时才需要 TWINS 账号。</p>`
    },
    "#small-vs-universal .faq-body": {
      hi: `<p>ज़्यादातर आधुनिक 64-बिट ARM फ़ोनों के लिए <strong><code>arm64-v8a</code> (~63.4 MB)</strong> चुनें — यह Universal से 135 MB से ज़्यादा छोटा है और जल्दी इंस्टॉल होता है। अगर आपको अपने CPU आर्किटेक्चर का पक्का पता नहीं है या पुराने 32-बिट फ़ोन / x86 एमुलेटर के लिए एक ही फ़ाइल चाहिए, तो <strong>Universal (~202.1 MB)</strong> चुनें।</p><p><a href="index.html#download">डाउनलोड सेंटर पर जाएं &rarr;</a></p>`,
      ru: `<p>Для большинства современных 64-битных ARM-смартфонов выбирайте <strong><code>arm64-v8a</code> (~63.4 MB)</strong> — он на 135 МБ меньше Universal и быстрее устанавливается. Если вы не уверены в архитектуре процессора или нужен один установщик для старых 32-битных устройств и эмуляторов x86/x86_64, берите <strong>Universal (~202.1 MB)</strong>.</p><p><a href="index.html#download">Перейти в центр загрузок &rarr;</a></p>`,
      zh: `<p>大多数现代 64 位 ARM 手机推荐选择 <strong><code>arm64-v8a</code>（约 63.4 MB）</strong>，相比通用版节省超过 135 MB 空间且安装更快。如果不确定设备 CPU 架构，或需要兼容老款 32 位设备及 x86/x86_64 模拟器，请选择 <strong>Universal 通用版（约 202.1 MB）</strong>。</p><p><a href="index.html#download">前往下载中心 &rarr;</a></p>`
    },
    "#ota-updates .faq-body": {
      hi: `<p><strong>Settings &rarr; Check for updates</strong> खोलें। AUNIX <a href="version.json"><code>version.json</code></a> पढ़ता है, आपकी चुनी हुई बिल्ड (Small या Universal) डाउनलोड करता है, SHA-256 चेकसम और साइनिंग सर्टिफ़िकेट दोनों की पुष्टि करता है, और Android इंस्टॉलर खोल देता है। आप कभी भी <strong>Settings &rarr; Switch APK package</strong> से बिल्ड बदल सकते हैं।</p>`,
      ru: `<p>Откройте <strong>Settings &rarr; Check for updates</strong>. AUNIX читает <a href="version.json"><code>version.json</code></a>, скачивает выбранную сборку (Small или Universal), проверяет SHA-256 и подпись сертификата, а затем запускает установщик Android. Переключить пакет можно в любой момент в <strong>Settings &rarr; Switch APK package</strong>.</p>`,
      zh: `<p>打开 <strong>Settings &rarr; Check for updates</strong>。AUNIX 会读取 <a href="version.json"><code>version.json</code></a>，下载所选版本（精简版或通用版），自动校验 SHA-256 哈希与签名证书，然后唤起 Android 安装器。您也可以随时在 <strong>Settings &rarr; Switch APK package</strong> 中切换安装包类型。</p>`
    },
    "#play-protect .faq-body": {
      hi: `<p>Play Store के बाहर से डाउनलोड किए गए किसी भी APK पर Android एक सामान्य चेतावनी दिखाता है। आप <a href="index.html#download">डाउनलोड सेंटर</a> या <a href="https://github.com/yuan-desu-ultea/Y-Play/releases">GitHub Releases</a> पर दिए गए SHA-256 चेकसम से फ़ाइल की प्रामाणिकता जांच सकते हैं। अपेक्षित साइनर प्रमाणपत्र SHA-256: <code>b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b</code>।</p>`,
      ru: `<p>Android показывает стандартное уведомление для любых APK, установленных вне Google Play. Вы можете проверить подлинность файла, сверив SHA-256 с <a href="index.html#download">центром загрузок</a> или <a href="https://github.com/yuan-desu-ultea/Y-Play/releases">GitHub Releases</a>. Ожидаемый SHA-256 сертификата подписи: <code>b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b</code>.</p>`,
      zh: `<p>对于从 Google Play 商店以外下载的 APK，Android 会显示常规安全提示。安装前请前往<a href="index.html#download">下载中心</a>或 <a href="https://github.com/yuan-desu-ultea/Y-Play/releases">GitHub Releases</a> 核对 SHA-256 校验值。官方签名证书 SHA-256：<code>b2e3577912185891b625ac09dc24ac7d02121d853cb76511c35da0fba09a624b</code>。</p>`
    },
    "#keep-data-update .faq-body": {
      hi: `<p>नहीं। हर आधिकारिक AUNIX रिलीज़ एक ही साइनिंग सर्टिफ़िकेट का उपयोग करती है, इसलिए अपडेट सीधे आपके पुराने वर्ज़न के ऊपर इंस्टॉल हो जाता है और आपका लोकल डेटाबेस, प्लेलिस्ट, सेटिंग्स व XiTrue प्रगति सुरक्षित रहती है। जब तक आप <strong>Settings &rarr; Backup &amp; Restore</strong> से बैकअप न लें, पहले अनइंस्टॉल न करें।</p>`,
      ru: `<p>Нет. Все официальные релизы AUNIX подписаны одним сертификатом, поэтому обновление устанавливается поверх текущей версии, полностью сохраняя локальную базу, плейлисты, настройки и прогресс XiTrue. Не удаляйте приложение заранее без резервной копии в <strong>Settings &rarr; Backup &amp; Restore</strong>.</p>`,
      zh: `<p>不会。所有官方 AUNIX 版本均使用相同的签名证书，更新会直接覆盖安装并完整保留本地数据库、播放列表、偏好设置与 XiTrue 进度。除非已通过 <strong>Settings &rarr; Backup &amp; Restore</strong> 完成备份，否则请勿先卸载旧版。</p>`
    },
    "#download-formats .faq-body": {
      hi: `<p>वीडियो डाउनलोड <strong>MP4</strong> में सेव होते हैं और ऑडियो डाउनलोड <strong>MP3, Opus और M4A</strong> को सपोर्ट करते हैं (Video &rarr; Audio &rarr; FFmpeg/MediaMuxer मक्सिंग)। आप <strong>Settings &rarr; Downloads Settings</strong> में Wi-Fi ओनली, फ़ॉर्मेट और एक साथ चलने वाले डाउनलोड की सीमा बदल सकते हैं।</p>`,
      ru: `<p>Видео сохраняется в <strong>MP4</strong>, а аудио поддерживает <strong>MP3, Opus и M4A</strong> через последовательное слияние Video &rarr; Audio &rarr; FFmpeg/MediaMuxer. В <strong>Settings &rarr; Downloads Settings</strong> можно задать загрузку только по Wi-Fi, формат и лимит параллельных задач.</p>`,
      zh: `<p>视频下载保存为 <strong>MP4</strong>，音频支持 <strong>MP3、Opus 与 M4A</strong>，采用 Video &rarr; Audio &rarr; FFmpeg/MediaMuxer 顺序混流。可在 <strong>Settings &rarr; Downloads Settings</strong> 中设置仅 Wi-Fi 下载、默认格式与并发数量。</p>`
    },
    "#youtube-no-dl .faq-body": {
      hi: `<p>डिज़ाइन के अनुसार, YouTube फ़ीड टैब में टॉप-बार डाउनलोड बटन छिपा रहता है और फ़ीड कार्ड पर डाउनलोड आइकन नहीं दिखाए जाते। आप <code>+</code> बटन से वीडियो प्लेलिस्ट में सेव कर सकते हैं या ऑफ़लाइन कार्यों के लिए Stream टैब उपयोग कर सकते हैं।</p>`,
      ru: `<p>По задумке дизайна на вкладке YouTube Feed кнопка загрузок в верхней панели скрыта, а на карточках нет иконок скачивания. Вы можете сохранять видео в плейлисты кнопкой <code>+</code> или использовать вкладку Stream для офлайн-задач.</p>`,
      zh: `<p>出于界面克制与设计规范，YouTube 订阅流页面隐藏了顶部下载按钮，也不在视频卡片上显示下载图标。您可以使用 <code>+</code> 按钮将其加入播放列表，或在 Stream 页面处理离线媒体任务。</p>`
    },
    "#youtube-search .faq-body": {
      hi: `<p><strong>Home &rarr; YouTube</strong> खोलें और टॉप बार में <strong>Search</strong> (लेंस) आइकन पर टैप करें — यह हेडर के ठीक नीचे एक पिन की गई <em>Search YouTube videos</em> बार खोल देता है (<code>v1.7.5-Stable</code> से उपलब्ध)।</p>`,
      ru: `<p>Откройте <strong>Home &rarr; YouTube</strong> и нажмите значок <strong>Search</strong> (лупа) в верхней панели — прямо под заголовком закрепится строка <em>Search YouTube videos</em> (доступно с <code>v1.7.5-Stable</code>).</p>`,
      zh: `<p>打开 <strong>Home &rarr; YouTube</strong>，点击顶部栏的<strong>搜索（放大镜）</strong>图标，标题下方就会固定展开内联的 <em>Search YouTube videos</em> 搜索栏（自 <code>v1.7.5-Stable</code> 起提供）。</p>`
    },
    "#equalizer .faq-body": {
      hi: `<p>AUNIX 10 RBJ पैरामीट्रिक बैंड (31 Hz&ndash;16 kHz), मैनुअल प्रीऐम्प, ऑटो-हेडरूम लिमिटर और 8 प्रीसेट के साथ लगातार चलने वाला 32-बिट फ़्लोट Media3 <code>BaseAudioProcessor</code> इस्तेमाल करता है। इसे <strong>Settings &rarr; Audio &amp; EQ</strong> में या सीधे प्लेयर HUD से ट्यून करें।</p>`,
      ru: `<p>AUNIX использует постоянный 32-битный процессор Media3 <code>BaseAudioProcessor</code> с 10 параметрическими полосами RBJ (31 Гц&ndash;16 кГц), ручным преампом, авто-лимитером и 8 пресетами. Настройка доступна в <strong>Settings &rarr; Audio &amp; EQ</strong> или прямо в плеере HUD.</p>`,
      zh: `<p>AUNIX 内置常驻 32 位浮点 Media3 <code>BaseAudioProcessor</code>，提供 10 段 RBJ 参数均衡（31 Hz&ndash;16 kHz）、手动前级增益、自动余量限幅与 8 组预设。可在 <strong>Settings &rarr; Audio &amp; EQ</strong> 或播放器 HUD 中实时调节。</p>`
    },
    "#bg-audio-data .faq-body": {
      hi: `<p>जब आप Audio Mode में स्विच करते हैं या ऐप को बैकग्राउंड में ले जाते हैं (Picture-in-Picture के बाहर), तो AUNIX Media3 में वीडियो ट्रैक सेलेक्शन बंद कर देता है — जिससे वीडियो डिकोडिंग और वीडियो डेटा डाउनलोड दोनों पूरी तरह रुक जाते हैं।</p>`,
      ru: `<p>При переключении в аудиорежим или сворачивании приложения в фон (вне режима «Картинка в картинке») AUNIX отключает видеодорожку в Media3, полностью останавливая декодирование и загрузку видеосегментов.</p>`,
      zh: `<p>当您切换至纯音频模式或将应用切到后台（非画中画状态）时，AUNIX 会关闭 Media3 中的视频轨道选择，彻底停止视频解码与视频分片下载，从而大幅节省移动流量。</p>`
    },
    "#xitrue-ranks .faq-body": {
      hi: `<p>XiTrue आपके ऑडियो/वीडियो देखने के समय और टास्क को 8 ऑफ़लाइन रैंकों में बदलता है: <strong>Wood &rarr; Silver &rarr; Platinum &rarr; Gold &rarr; Emerald &rarr; Diamond &rarr; Ruby &rarr; Crimson</strong>। दोस्तों के साथ PNG कार्ड या समय-सीमा वाला ऑफ़लाइन <code>.html</code> XT कार्ड शेयर करें; पब्लिक QR कोड में केवल ऐप डाउनलोड लिंक होता है, कोई निजी कुंजी नहीं।</p>`,
      ru: `<p>XiTrue превращает время прослушивания и выполненные задачи в офлайн-очки по 8 рангам: <strong>Wood &rarr; Silver &rarr; Platinum &rarr; Gold &rarr; Emerald &rarr; Diamond &rarr; Ruby &rarr; Crimson</strong>. Делитесь PNG-карточкой или временной офлайн-картой <code>.html</code> XT; публичный QR содержит только ссылку на скачивание, без приватных ключей.</p>`,
      zh: `<p>XiTrue 会将您的有效观看时长与任务离线转化为积分，共设 8 大段位：<strong>Wood &rarr; Silver &rarr; Platinum &rarr; Gold &rarr; Emerald &rarr; Diamond &rarr; Ruby &rarr; Crimson</strong>。您可以生成 PNG 分享图或限时离线 <code>.html</code> XT 卡片；公开二维码仅包含应用下载链接，绝不含私钥。</p>`
    },
    "#streaming-engines .faq-body": {
      hi: `<p>डिफ़ॉल्ट <strong>Native</strong> मोड NewPipeExtractor, <code>yt-dlp</code> और MediaSniffer की मदद से सीधे आपके डिवाइस पर लिंक रिज़ॉल्व करता है। आप <strong>Stream</strong> कार्ड पर हर लिंक के लिए Piped, Invidious, Cobalt या Custom Server चुन सकते हैं, साथ ही सीधे MP4/HLS/M3U और प्रमुख सोशल वीडियो लिंक (X, TikTok, Instagram, Reddit) भी चलते हैं।</p>`,
      ru: `<p>Режим <strong>Native</strong> по умолчанию разбирает ссылки прямо на устройстве через NewPipeExtractor, <code>yt-dlp</code> и MediaSniffer. На карточке <strong>Stream</strong> также можно выбрать Piped, Invidious, Cobalt или собственный сервер; поддерживаются прямые MP4/HLS/M3U и популярные соцсети (X, TikTok, Instagram, Reddit).</p>`,
      zh: `<p>默认 <strong>Native</strong> 模式直接在设备上通过 NewPipeExtractor、<code>yt-dlp</code> 与 MediaSniffer 解析链接。您也可在 <strong>Stream</strong> 卡片中按需切换 Piped、Invidious、Cobalt 或自建服务器，同时支持直链 MP4/HLS/M3U 及主流社交平台视频（X、TikTok、Instagram、Reddit）。</p>`
    },
    "#link-fails .faq-body": {
      hi: `<ul><li><strong>Stream</strong> कार्ड पर बैकएंड बदलकर देखें (<code>Native</code>, <code>Piped</code>, <code>Invidious</code>, <code>Cobalt</code> या <code>Web</code>)।</li><li><strong>Settings &rarr; Sources &amp; Extractors</strong> में जांचें कि संबंधित एक्सट्रैक्टर चालू है या नहीं।</li><li>यदि कोई डोमेन आपके ISP द्वारा ब्लॉक है, तो <strong>Settings &rarr; Network &amp; DNS</strong> में DNS प्रीसेट बदलें।</li><li>आयु-प्रतिबंधित या मेंबर लिंक के लिए <strong>Settings &rarr; Cookies</strong> में Netscape कुकी इम्पोर्ट करें।</li></ul>`,
      ru: `<ul><li>Переключите движок на карточке <strong>Stream</strong> (<code>Native</code>, <code>Piped</code>, <code>Invidious</code>, <code>Cobalt</code> или <code>Web</code>).</li><li>Проверьте, что нужный экстрактор включён в <strong>Settings &rarr; Sources &amp; Extractors</strong>.</li><li>Если домен заблокирован провайдером, смените DNS в <strong>Settings &rarr; Network &amp; DNS</strong>.</li><li>Для видео с возрастным ограничением импортируйте cookies формата Netscape в <strong>Settings &rarr; Cookies</strong>.</li></ul>`,
      zh: `<ul><li>在 <strong>Stream</strong> 卡片中切换解析后端（<code>Native</code>、<code>Piped</code>、<code>Invidious</code>、<code>Cobalt</code> 或 <code>Web</code>）。</li><li>检查 <strong>Settings &rarr; Sources &amp; Extractors</strong> 中对应的解析器是否已开启。</li><li>若域名被运营商拦截，可在 <strong>Settings &rarr; Network &amp; DNS</strong> 中更换 DNS 预设。</li><li>如遇年龄限制或会员专属链接，可在 <strong>Settings &rarr; Cookies</strong> 中导入 Netscape 格式 Cookie。</li></ul>`
    },
    "#twins-drift .faq-body": {
      hi: `<p>TWINS निजी Realtime चैनलों और <code>twins_server_time</code> NTP क्लॉक RPC (5 सैंपल, सबसे कम RTT वाले 3 का मीडियन) पर आधारित होस्ट-सिंक इंजन उपयोग करता है:</p><ul><li><strong>&lt; 80 ms ड्रिफ्ट:</strong> सहजता से अनदेखा (ऑडियो में कोई झटका नहीं)।</li><li><strong>80&ndash;599 ms ड्रिफ्ट:</strong> हल्का स्पीड नज (<code>0.96&times;</code> / <code>1.04&times;</code>) जब तक अंतर 40 ms से कम न हो जाए।</li><li><strong>&ge; 600 ms ड्रिफ्ट या मैनुअल Resync:</strong> लक्ष्य समय पर तुरंत हार्ड सीक।</li><li><strong>5-सेकंड काउंटडाउन:</strong> सबके Ready होने पर एक साथ शुरुआत।</li><li><strong>8-सेकंड होस्ट-साइलेंट पॉज़:</strong> यदि होस्ट डिस्कनेक्ट हो जाए तो सभी दर्शक अपने आप पॉज़ हो जाते हैं।</li></ul>`,
      ru: `<p>TWINS использует синхронизацию с приоритетом хоста поверх приватных каналов Realtime и NTP RPC <code>twins_server_time</code> (5 замеров, медиана 3 самых быстрых RTT):</p><ul><li><strong>&lt; 80 мс:</strong> игнорируется плавно (без заикания звука).</li><li><strong>80&ndash;599 мс:</strong> мягкая коррекция скорости (<code>0.96&times;</code> / <code>1.04&times;</code>) до расхождения ниже 40 мс.</li><li><strong>&ge; 600 мс или ручной Resync:</strong> мгновенная перемотка к точной позиции.</li><li><strong>Отсчёт 5 секунд:</strong> одновременный старт после готовности всех участников.</li><li><strong>Пауза через 8 с без хоста:</strong> если хост пропал, воспроизведение автоматически ставится на паузу у всех.</li></ul>`,
      zh: `<p>TWINS 基于私有 Realtime 频道与 <code>twins_server_time</code> NTP 时钟校准（5 次采样，取延迟最低 3 次的中位数）实现房主权威同步：</p><ul><li><strong>误差 &lt; 80 ms：</strong>平滑忽略，避免音频卡顿。</li><li><strong>误差 80&ndash;599 ms：</strong>轻柔微调倍速（<code>0.96&times;</code> / <code>1.04&times;</code>）直至偏差低于 40 ms。</li><li><strong>误差 &ge; 600 ms 或手动重新同步：</strong>立即精确跳转至目标时间点。</li><li><strong>5 秒倒计时：</strong>所有成员就绪后同步开播。</li><li><strong>8 秒房主失联自动暂停：</strong>若房主断开连接，所有观众将自动暂停等待。</li></ul>`
    },
    "#twins-lan .faq-body": {
      hi: `<p>हाँ। रूम बनाते समय <strong>Wi-Fi LAN</strong> चुनें — यह बिना किसी क्लाउड अकाउंट या बाहरी सर्वर के सीधे आपके लोकल Wi-Fi नेटवर्क पर एन्क्रिप्टेड कनेक्शन से रूम होस्ट करता है।</p>`,
      ru: `<p>Да. При создании комнаты выберите <strong>Wi-Fi LAN</strong>, чтобы хостить напрямую в локальной сети Wi-Fi с шифрованием и без облачных аккаунтов.</p>`,
      zh: `<p>可以。创建房间时选择 <strong>Wi-Fi LAN</strong>，即可直接在本地局域网内进行加密同步，无需云端账号或任何外部服务器。</p>`
    },
    "#twins-host-leave .faq-body": {
      hi: `<p>रूम को अचानक बंद करने के बजाय, होस्ट को <strong>Pass Host &amp; Leave</strong>, <strong>Stay</strong> या <strong>End Room for All</strong> के विकल्पों वाली शीट दिखती है। पहले से होस्ट होते हुए नया रूम बनाने पर भी ऐप पूछता है कि रुकें या छोड़कर नया बनाएं।</p>`,
      ru: `<p>Вместо внезапного закрытия комнаты хост видит меню: <strong>Pass Host &amp; Leave</strong>, <strong>Stay</strong> или <strong>End Room for All</strong>. При попытке создать вторую комнату приложение также уточняет действие.</p>`,
      zh: `<p>房间不会悄悄中断，房主退出时会看到包含 <strong>Pass Host &amp; Leave（移交房主并离开）</strong>、<strong>Stay（继续停留）</strong> 与 <strong>End Room for All（为所有人结束房间）</strong> 的确认面板。若在主持期间创建新房间，也会先提示确认。</p>`
    },
    "#doh-dns .faq-body": {
      hi: `<p><strong>Settings &rarr; Network &amp; DNS</strong> खोलकर <strong>AdGuard DNS</strong> (डिफ़ॉल्ट), Cloudflare 1.1.1.1, Quad9, System DNS या कोई Custom DoH होस्ट चुनें। इन-ऐप एक्सट्रैक्टर और मीडिया रिक्वेस्ट लोकल <code>127.0.0.1</code> लूपबैक प्रॉक्सी से गुज़रती हैं जो विज्ञापन/पॉपअप रीडायरेक्ट रोकती है। ध्यान दें कि WebView प्लेबैक आपके फ़ोन के सिस्टम DNS का उपयोग करता है।</p>`,
      ru: `<p>В <strong>Settings &rarr; Network &amp; DNS</strong> можно выбрать <strong>AdGuard DNS</strong> (по умолчанию), Cloudflare 1.1.1.1, Quad9, System DNS или собственный DoH-сервер. Встроенные запросы идут через локальный прокси <code>127.0.0.1</code> с блокировкой рекламных редиректов. Воспроизведение через WebView использует системный DNS устройства.</p>`,
      zh: `<p>在 <strong>Settings &rarr; Network &amp; DNS</strong> 中可选择 <strong>AdGuard DNS</strong>（默认）、Cloudflare 1.1.1.1、Quad9、系统 DNS 或自定义 DoH 主机。应用内解析与媒体请求均经过本地 <code>127.0.0.1</code> 回环代理以拦截广告与弹窗跳转；注意 WebView 播放内核使用系统 DNS。</p>`
    },
    "#local-data .faq-body": {
      hi: `<p>वॉच हिस्ट्री, प्लेलिस्ट, XiTrue आंकड़े, 34&times;7 हीटमैप, इम्पोर्ट की गई कुकीज़ और रूम सेशन लॉग पूरी तरह निजी ऑन-डिवाइस स्टोरेज में रहते हैं (<code>allowBackup="false"</code>)। सभी हिस्ट्री और स्टैट रिकॉर्डिंग रोकने के लिए Settings &rarr; Privacy में <strong>Incognito mode</strong> चालू कर सकते हैं।</p>`,
      ru: `<p>История просмотров, плейлисты, статистика XiTrue, карты 34&times;7, cookies и журналы комнат хранятся исключительно в закрытом локальном хранилище с <code>allowBackup="false"</code>. В Settings &rarr; Privacy можно включить <strong>Incognito mode</strong>, чтобы приостановить запись истории и статистики.</p>`,
      zh: `<p>观看历史、播放列表、XiTrue 统计、34&times;7 热力图、导入的 Cookie 与房间日志均严格保存在设备私有存储中，且禁用系统备份（<code>allowBackup="false"</code>）。您也可在 Settings &rarr; Privacy 中开启<strong>无痕模式（Incognito mode）</strong>暂停所有记录。</p>`
    },
    "#username-cooldown .faq-body": {
      hi: `<p>TWINS अकाउंट Supabase Auth और <strong>6-अंकीय ईमेल OTP</strong> साइन-इन / पासवर्ड रीसेट इस्तेमाल करते हैं। यूज़रनेम यूनीक होते हैं, सेव करने से पहले लाइव जांचे जाते हैं, आरक्षित नामों पर रोक होती है और बदलाव के बीच डेटाबेस-आधारित <strong>7-दिन का कूलडाउन</strong> लागू रहता है। डिस्प्ले नाम या अवतार बदलने पर कूलडाउन लागू नहीं होता।</p>`,
      ru: `<p>Аккаунты TWINS используют Supabase Auth с входом и сбросом пароля по <strong>6-значному email OTP</strong>. Имена пользователей уникальны без учёта регистра, проверяются в реальном времени, защищены от зарезервированных слов и имеют <strong>7-дневный интервал</strong> между сменами. Изменение отображаемого имени или аватара задержку не вызывает.</p>`,
      zh: `<p>TWINS 账号基于 Supabase Auth，支持 <strong>6 位邮箱 OTP 验证码</strong>登录与重置密码。用户名区分大小写唯一、保存前实时校验并拦截保留词，且数据库强制执行 <strong>7 天修改冷却期</strong>；修改显示昵称或头像不会触发冷却。</p>`
    },
    "#delete-account .faq-body": {
      hi: `<p>अपनी TWINS Profile / Account स्क्रीन खोलें, नीचे स्क्रॉल करें और अपना सटीक यूज़रनेम टाइप करके डिलीट कन्फ़र्म करें। यह ऑथेंटिकेटेड <code>delete-account</code> Edge Function को कॉल करके आपका अकाउंट और अवतार स्टोरेज स्थायी रूप से हटा देता है।</p>`,
      ru: `<p>Откройте экран Profile / Account в TWINS, прокрутите вниз и подтвердите удаление, введя своё точное имя пользователя. Удаление вызывает защищённую функцию <code>delete-account</code>, полностью стирая учётную запись и аватар.</p>`,
      zh: `<p>打开 TWINS 个人资料 / 账号页面，滑至底部并输入准确用户名确认删除。此操作会调用经认证的 <code>delete-account</code> Edge Function，彻底移除您的账号与头像存储对象。</p>`
    },
    "#android-versions .faq-body": {
      hi: `<p>AUNIX <strong>Android 10 से Android 16 (API 29&ndash;36)</strong> तक चलता है। कम RAM वाले फ़ोन या &le;256 MB हीप वाले डिवाइस पर यह अपने आप ओपेक <code>liteSurface</code> रेंडरिंग चालू कर देता है ताकि स्क्रॉलिंग बिल्कुल स्मूद रहे।</p>`,
      ru: `<p>AUNIX работает на <strong>Android 10&ndash;16 (API 29&ndash;36)</strong>. На бюджетных смартфонах с малым объёмом ОЗУ (&le;256 МБ кучи) автоматически включается лёгкая отрисовка <code>liteSurface</code> для плавной прокрутки.</p>`,
      zh: `<p>AUNIX 支持 <strong>Android 10 至 Android 16（API 29&ndash;36）</strong>。在低内存机型或堆上限 &le;256 MB 的设备上，应用会自动切换至轻量化 <code>liteSurface</code> 渲染模式以保证流畅滑动。</p>`
    },
    "#report-bug .faq-body": {
      hi: `<p><strong>Settings &rarr; Help &amp; Reports</strong> खोलें और <strong>Submit Issue Report</strong> पर टैप करके अपने वर्ज़न, DNS स्थिति और हाल के लॉग का सुरक्षित सारांश कॉपी करें। इसे समस्या के चरणों के साथ <a href="https://github.com/yuan-desu-ultea/Y-Play/issues">GitHub Issue</a> में पेस्ट कर दें।</p>`,
      ru: `<p>Откройте <strong>Settings &rarr; Help &amp; Reports</strong> и нажмите <strong>Submit Issue Report</strong>, чтобы скопировать очищенную сводку с версией, статусом DNS и последними логами. Вставьте её в новый <a href="https://github.com/yuan-desu-ultea/Y-Play/issues">GitHub Issue</a> с шагами воспроизведения.</p>`,
      zh: `<p>打开 <strong>Settings &rarr; Help &amp; Reports</strong> 并点击 <strong>Submit Issue Report</strong>，即可复制包含版本号、DNS 状态及脱敏日志的诊断摘要，随后粘贴至 <a href="https://github.com/yuan-desu-ultea/Y-Play/issues">GitHub Issue</a> 并附上复现步骤。</p>`
    },
    "#faqEmpty p": {
      hi: `कोई अन्य कीवर्ड आज़माएं जैसे <code>arm64</code>, <code>DNS</code>, <code>OTP</code>, <code>MP3</code> या <code>TWINS</code>।`,
      ru: `Попробуйте другой запрос, например <code>arm64</code>, <code>DNS</code>, <code>OTP</code>, <code>MP3</code> или <code>TWINS</code>.`,
      zh: `请尝试其他关键词，例如 <code>arm64</code>、<code>DNS</code>、<code>OTP</code>、<code>MP3</code> 或 <code>TWINS</code>。`
    },
    "[data-abi-card='universal'] .dl-desc": {
      hi: `एमुलेटर या शेयरिंग के लिए एक ही साइंड APK में <code>arm64-v8a</code>, <code>armeabi-v7a</code>, <code>x86_64</code> और <code>x86</code> शामिल हैं।`,
      ru: `Объединяет <code>arm64-v8a</code>, <code>armeabi-v7a</code>, <code>x86_64</code> и <code>x86</code> в одном подписанном APK для эмуляторов и передачи.`,
      zh: `在单个已签名 APK 中打包 <code>arm64-v8a</code>、<code>armeabi-v7a</code>、<code>x86_64</code> 与 <code>x86</code>，适合模拟器或分享安装。`
    },
    // --- Releases page rich copy ---
    ".subpage-hero p.lead code": null,
    // --- Redesign mockup rich hero copy & tips ---
    ".lab-copy h1": {
      hi: `नया <span>रीडिज़ाइन UI</span> मॉकअप<br>आगामी`,
      ru: `НОВЫЙ <span>макет редизайна UI</span><br>Скоро`,
      zh: `全新 <span>重设计 UI</span> 原型<br>即将推出`
    },
    ".lab-copy > p": {
      hi: `<b>Glass_nav_pill (2).html</b> से पोर्ट किया गया इंटरैक्टिव WebGL इंजन: रे रिफ़्रैक्शन, RGB क्रोमैटिक फ्रिंज, वेलोसिटी मोशन ब्लर, पिंच डिस्टॉर्शन, गुई मेटाबॉल मेन्यू, सुपरएलिप्स पॉप, G3 ब्लर-मॉर्फ़ आइकन, स्प्रिंग स्विच और टच स्पॉटलाइट।`,
      ru: `Интерактивный WebGL-движок, перенесённый из <b>Glass_nav_pill (2).html</b>: преломление лучей, хроматическая кромка RGB, размытие в движении, эффект сжатия, метаболл-меню, суперэллипс, G3-морфинг иконок, пружинные переключатели и подсветка касаний.`,
      zh: `由 <b>Glass_nav_pill (2).html</b> 完整移植的交互式 WebGL 引擎：光线折射、RGB 色散边缘、速度动态模糊、沙漏挤压畸变、黏性融球菜单、超椭圆弹出、G3 模糊变形图标、弹性开关与触控聚光。`
    },
    ".lab-tips": {
      hi: `<span class="tip">नीचे ग्लास पिल को <b>दबाकर खींचें</b></span><span class="tip">फ़्लोटिंग प्ले बटन को <b>रोककर खींचें</b></span><span class="tip">गुई मेटाबॉल मेन्यू के लिए <b>&#8942; टैप करें</b></span><span class="tip">फ़ुल प्रीव्यू के लिए <b>कोई भी मॉकअप क्लिक करें</b></span>`,
      ru: `<span class="tip"><b>Нажмите и потяните</b> нижнюю пилюлю</span><span class="tip"><b>Удерживайте</b> плавающую кнопку</span><span class="tip"><b>Нажмите &#8942;</b> для метаболл-меню</span><span class="tip"><b>Кликните макет</b> для полного просмотра</span>`,
      zh: `<span class="tip"><b>按住并拖动</b>底部液态玻璃药丸</span><span class="tip"><b>长按拉动</b>悬浮播放按钮</span><span class="tip"><b>点击 &#8942;</b> 体验融球菜单</span><span class="tip"><b>点击任意原型</b>查看大图</span>`
    },
    // --- iOS hero lead & Android card ---
    "main section.subpage-hero .wrap > p.lead": null // handled safely below by page check
  };

  // Per-page rich selector overrides so identical CSS selectors never collide
  const PAGE_HTML = {
    "ios.html": {
      ".subpage-hero p.lead": {
        hi: `वर्तमान डाउनलोड बिल्ड केवल <strong>Android</strong> (Android 10&ndash;16, साइंड APK) के लिए उपलब्ध हैं। आगामी Liquid Glass UI रीडिज़ाइन के साथ iOS बिल्ड की योजना है।`,
        ru: `Текущие сборки доступны только для <strong>Android</strong> (Android 10&ndash;16, подписанные APK). Версия для iOS запланирована вместе с обновлением Liquid Glass.`,
        zh: `当前可下载构建仅限 <strong>Android</strong>（Android 10&ndash;16 已签名 APK）。iOS 版本已规划配合即将推出的 Liquid Glass 界面重设计同步推进。`
      },
      ".ed-grid-3 .ed-card:first-child p.meta-line": {
        hi: `SHA-256 चेकसम और OTA अपडेट के साथ साइंड <code>arm64-v8a</code>, <code>armeabi-v7a</code>, <code>x86_64</code>, <code>x86</code> और Universal APK।`,
        ru: `Подписанные APK <code>arm64-v8a</code>, <code>armeabi-v7a</code>, <code>x86_64</code>, <code>x86</code> и Universal с проверкой SHA-256 и OTA-обновлениями.`,
        zh: `提供已签名的 <code>arm64-v8a</code>、<code>armeabi-v7a</code>、<code>x86_64</code>、<code>x86</code> 及通用版 APK，支持 SHA-256 校验与 OTA 更新。`
      }
    },
    "releases.html": {
      ".subpage-hero p.lead": {
        hi: `SHA-256 सत्यापन डाइजेस्ट के साथ <code>version.json</code> और GitHub Releases से लाइव लोड की गई साइंड Android बिल्ड।`,
        ru: `Подписанные сборки Android с проверкой SHA-256, загружаемые напрямую из <code>version.json</code> и GitHub Releases.`,
        zh: `从 <code>version.json</code> 与 GitHub Releases 实时同步的已签名 Android 安装包及 SHA-256 校验值。`
      }
    }
  };

  // Attribute translations
  const ATTR_DICT = {
    placeholder: {
      "Search FAQs (arm64, DNS, MP3)...": {
        hi: "FAQ खोजें (arm64, DNS, MP3)...",
        ru: "Поиск по FAQ (arm64, DNS, MP3)...",
        zh: "搜索常见问题（arm64、DNS、MP3）..."
      },
      "Device & Android version (e.g., Pixel 8 · Android 15)": {
        hi: "डिवाइस और Android वर्ज़न (जैसे Pixel 8 · Android 15)",
        ru: "Устройство и версия Android (напр., Pixel 8 · Android 15)",
        zh: "设备与 Android 版本（例如 Pixel 8 · Android 15）"
      },
      "Share what worked well or describe steps to reproduce...": {
        hi: "अपना अनुभव साझा करें या बग के चरण लिखें...",
        ru: "Расскажите о впечатлениях или опишите шаги воспроизведения...",
        zh: "分享使用体验，或描述问题复现步骤..."
      }
    },
    "aria-label": {
      "Search frequently asked questions": {
        hi: "अक्सर पूछे जाने वाले सवाल खोजें",
        ru: "Поиск по частым вопросам",
        zh: "搜索常见问题"
      },
      "Clear search": {
        hi: "खोज साफ़ करें",
        ru: "Очистить поиск",
        zh: "清除搜索"
      },
      "Jump to screen": {
        hi: "स्क्रीन चुनें",
        ru: "Перейти к экрану",
        zh: "跳转至界面"
      }
    },
    title: {
      "Inspect full screen": {
        hi: "फ़ुल स्क्रीन देखें",
        ru: "Открыть во весь экран",
        zh: "全屏查看"
      },
      "Back": { hi: "पिछला", ru: "Назад", zh: "上一个" },
      "Next": { hi: "अगला", ru: "Далее", zh: "下一个" }
    }
  };

  // Dynamic text pattern translators (runs on live counters, buttons, dynamic labels)
  function translateDynamic(str, lang) {
    if (lang === "en" || !str) return str;
    const s = str.replace(/\s+/g, " ").trim();
    if (!s) return str;

    // Direct dict hit first
    if (DICT[lang] && DICT[lang][s]) return DICT[lang][s];

    let m;
    // "24 answers"
    if ((m = s.match(/^(\d+)\s+answers?$/i))) {
      const n = m[1];
      if (lang === "hi") return `${n} जवाब`;
      if (lang === "ru") return `${n} отв.`;
      if (lang === "zh") return `共 ${n} 条解答`;
    }
    // "3 matches (2 topics)" / "1 match"
    if ((m = s.match(/^(\d+)\s+match(?:es)?(?:\s+\((\d+)\s+topics?\))?$/i))) {
      const n = m[1], t = m[2];
      if (lang === "hi") return t ? `${n} परिणाम (${t} विषय)` : `${n} परिणाम`;
      if (lang === "ru") return t ? `Найдено: ${n} (${t} тем.)` : `Найдено: ${n}`;
      if (lang === "zh") return t ? `${n} 条匹配（${t} 个分类）` : `${n} 条匹配`;
    }
    // "Showing 11 of 11 screens"
    if ((m = s.match(/^Showing\s+(\d+)\s+of\s+(\d+)\s+screens?$/i))) {
      if (lang === "hi") return `${m[2]} में से ${m[1]} स्क्रीन दिख रही हैं`;
      if (lang === "ru") return `Показано ${m[1]} из ${m[2]} экранов`;
      if (lang === "zh") return `显示 ${m[1]} / ${m[2]} 个界面`;
    }
    // "5 screens"
    if ((m = s.match(/^(\d+)\s+screens?$/i))) {
      if (lang === "hi") return `${m[1]} स्क्रीन`;
      if (lang === "ru") return `${m[1]} экр.`;
      if (lang === "zh") return `${m[1]} 个界面`;
    }
    // "Build 22"
    if ((m = s.match(/^Build\s+(\d+)$/i))) {
      if (lang === "hi") return `बिल्ड ${m[1]}`;
      if (lang === "ru") return `Сборка ${m[1]}`;
      if (lang === "zh") return `构建 ${m[1]}`;
    }
    // "Download arm64 (" prefix split around span
    if (s === "Download arm64 (") {
      if (lang === "hi") return "arm64 डाउनलोड (";
      if (lang === "ru") return "Скачать arm64 (";
      if (lang === "zh") return "下载 arm64 (";
    }
    if ((m = s.match(/^Get\s+(v[\w.\-]+)\s*→$/))) {
      if (lang === "hi") return `${m[1]} डाउनलोड करें →`;
      if (lang === "ru") return `Скачать ${m[1]} →`;
      if (lang === "zh") return `获取 ${m[1]} →`;
    }
    if ((m = s.match(/^Release notes —\s*(v[\w.\-]+)$/))) {
      if (lang === "hi") return `रिलीज़ नोट्स — ${m[1]}`;
      if (lang === "ru") return `Описание релиза — ${m[1]}`;
      if (lang === "zh") return `更新说明 — ${m[1]}`;
    }
    if (s === "Current Stable:") {
      if (lang === "hi") return "वर्तमान स्थिर संस्करण:";
      if (lang === "ru") return "Текущая стабильная:";
      if (lang === "zh") return "当前稳定版：";
    }
    if (s === "Current Android Stable:") {
      if (lang === "hi") return "वर्तमान Android स्थिर:";
      if (lang === "ru") return "Текущая Android:";
      if (lang === "zh") return "当前 Android 稳定版：";
    }
    if (s === "Help Center ·") {
      if (lang === "hi") return "सहायता केंद्र ·";
      if (lang === "ru") return "Центр помощи ·";
      if (lang === "zh") return "帮助中心 ·";
    }
    if (s === "Starting download...") {
      if (lang === "hi") return "डाउनलोड शुरू हो रहा है...";
      if (lang === "ru") return "Начинаем загрузку...";
      if (lang === "zh") return "正在开始下载...";
    }
    if (s === "One video.") {
      if (lang === "hi") return "एक वीडियो।";
      if (lang === "ru") return "Одно видео.";
      if (lang === "zh") return "一部视频。";
    }
    if (s === "Preview the interactive 25-page") {
      if (lang === "hi") return "लाइव Liquid Glass इफ़ेक्ट के साथ इंटरैक्टिव 25-पेज";
      if (lang === "ru") return "Изучите интерактивный 25-страничный";
      if (lang === "zh") return "立即体验带有实时 Liquid Glass 效果的 25 页";
    }
    if (s === "with live Liquid Glass effects.") {
      if (lang === "hi") return "प्रीव्यू करें।";
      if (lang === "ru") return "с живыми эффектами Liquid Glass.";
      if (lang === "zh") return "。";
    }
    if (s === "Release notes —") {
      if (lang === "hi") return "रिलीज़ नोट्स —";
      if (lang === "ru") return "Описание релиза —";
      if (lang === "zh") return "更新说明 —";
    }
    if (s === "© 2026 AUNIX · Kotlin & Jetpack Compose · Zero ads") {
      if (lang === "hi") return "© 2026 AUNIX · Kotlin और Jetpack Compose · शून्य विज्ञापन";
      if (lang === "ru") return "© 2026 AUNIX · Kotlin и Jetpack Compose · Без рекламы";
      if (lang === "zh") return "© 2026 AUNIX · Kotlin 与 Jetpack Compose · 零广告";
    }
    if (s === "© 2026 AUNIX · Zero ads") {
      if (lang === "hi") return "© 2026 AUNIX · शून्य विज्ञापन";
      if (lang === "ru") return "© 2026 AUNIX · Без рекламы";
      if (lang === "zh") return "© 2026 AUNIX · 零广告";
    }
    if (s === "Android 10–16 ·") {
      if (lang === "hi") return "Android 10–16 ·";
      if (lang === "ru") return "Android 10–16 ·";
      if (lang === "zh") return "Android 10–16 ·";
    }
    if (s === "Everyone in lockstep.") {
      if (lang === "hi") return "सब साथ, बिल्कुल सिंक।";
      if (lang === "ru") return "Все идеально в такт.";
      if (lang === "zh") return "所有人毫秒同步。";
    }
    return null;
  }

  function pageName() {
    const p = (location.pathname || "").split("/").pop().toLowerCase();
    return p || "index.html";
  }

  const origDocTitle = document.title;
  const origHtmlMap = new Map(); // Element -> original innerHTML
  const origTextNodes = []; // { node, orig, lead, trail, key }
  const origAttrs = []; // { el, attr, orig }
  let currentLang = "en";
  let isApplying = false;

  const norm = (s) => (s || "").replace(/\s+/g, " ").trim();
  const SKIP_TAGS = new Set(["SCRIPT", "STYLE", "CODE", "PRE", "SVG", "PATH", "CIRCLE", "RECT", "POLYGON", "G", "TEXTAREA", "INPUT", "NOSCRIPT", "OPTION"]);

  function collectRichSelectors() {
    const map = {};
    Object.entries(BY_SELECTOR_HTML).forEach(([sel, val]) => {
      if (val && typeof val === "object") map[sel] = val;
    });
    const pg = PAGE_HTML[pageName()];
    if (pg) {
      Object.entries(pg).forEach(([sel, val]) => {
        if (val && typeof val === "object") map[sel] = val;
      });
    }
    Object.entries(map).forEach(([sel, tr]) => {
      document.querySelectorAll(sel).forEach((el) => {
        if (!origHtmlMap.has(el)) origHtmlMap.set(el, { html: el.innerHTML, tr });
      });
    });
  }

  function insideRichTranslated(node) {
    let p = node.parentElement;
    while (p) {
      if (origHtmlMap.has(p)) return true;
      p = p.parentElement;
    }
    return false;
  }

  function indexTextAndAttrs() {
    const allKeys = new Set();
    Object.values(DICT).forEach((m) => Object.keys(m).forEach((k) => allKeys.add(k)));

    const walker = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT, {
      acceptNode(node) {
        const p = node.parentElement;
        if (!p || SKIP_TAGS.has(p.tagName) || p.closest(".lang-wrap, .footer-wordmark, .iphone-screen, .proto-wrap, .faq-group .faq-item summary > span:first-child")) return NodeFilter.FILTER_REJECT;
        if (insideRichTranslated(node)) return NodeFilter.FILTER_REJECT;
        const txt = norm(node.nodeValue);
        if (!txt) return NodeFilter.FILTER_REJECT;
        if (allKeys.has(txt) || translateDynamic(txt, "hi") !== null) return NodeFilter.FILTER_ACCEPT;
        return NodeFilter.FILTER_REJECT;
      }
    });
    let n;
    while ((n = walker.nextNode())) {
      const orig = n.nodeValue;
      const key = norm(orig);
      const lead = orig.match(/^\s*/)[0];
      const trail = orig.match(/\s*$/)[0];
      origTextNodes.push({ node: n, key, orig, lead, trail });
    }

    // Index translatable attributes
    Object.entries(ATTR_DICT).forEach(([attr, table]) => {
      document.querySelectorAll(`[${attr}]`).forEach((el) => {
        const val = norm(el.getAttribute(attr));
        if (table[val]) origAttrs.push({ el, attr, orig: val });
      });
    });
  }

  function syncFaqQuestionDatasets(lang) {
    document.querySelectorAll(".faq-group .faq-item summary > span:first-child").forEach((sp) => {
      if (!sp.dataset.enOrig) sp.dataset.enOrig = norm(sp.textContent);
      const en = sp.dataset.enOrig;
      const tr = lang === "en" ? en : ((DICT[lang] && DICT[lang][en]) || en);
      sp.dataset.i18nText = tr;
      sp.textContent = tr;
    });
  }

  function applyAbiAdvice(lang) {
    const el = document.getElementById("abiAdvice");
    if (!el) return;
    const active = document.querySelector(".abi-pick.active");
    const key = active ? active.getAttribute("data-abi-pick") : "arm64-v8a";
    const msgs = {
      "arm64-v8a": {
        hi: `अधिकांश आधुनिक 64-बिट ARM फ़ोनों के लिए सबसे छोटा डाउनलोड <strong>arm64-v8a</strong> है।`,
        ru: `Для большинства современных 64-битных ARM-смартфонов лучше всего подходит <strong>arm64-v8a</strong>.`,
        zh: `绝大多数现代 64 位 ARM 手机推荐使用体积最小的 <strong>arm64-v8a</strong>。`
      },
      "universal": {
        hi: `<strong>Universal</strong> एक ही APK में सभी 4 Android CPU आर्किटेक्चर शामिल करता है।`,
        ru: `<strong>Universal</strong> объединяет все 4 архитектуры CPU Android в одном APK.`,
        zh: `<strong>Universal 通用版</strong>在单个 APK 中打包全部 4 种 Android CPU 架构。`
      },
      "armeabi-v7a": {
        hi: `पुराने 32-बिट ARM फ़ोनों के लिए <strong>armeabi-v7a</strong> उपयोग करें (नीचे अन्य CPU बिल्ड देखें)।`,
        ru: `Для старых 32-битных ARM-устройств используйте <strong>armeabi-v7a</strong> (см. раздел ниже).`,
        zh: `较老的 32 位 ARM 手机请选择 <strong>armeabi-v7a</strong>（见下方其他架构）。`
      },
      "x86_64": {
        hi: `Chromebook और अधिकांश Android एमुलेटर के लिए <strong>x86_64</strong> चुनें।`,
        ru: `Для Chromebook и большинства эмуляторов Android подходит <strong>x86_64</strong>.`,
        zh: `Chromebook 与大多数 Android 模拟器推荐 <strong>x86_64</strong>。`
      }
    };
    if (lang === "en") return;
    if (msgs[key] && msgs[key][lang]) el.innerHTML = msgs[key][lang];
  }

  function applyDynamicElement(el, lang) {
    if (!el || lang === "en") return;
    if (el.id === "abiAdvice") { applyAbiAdvice(lang); return; }
    if (el.id === "scPoints" || el.id === "tourChips") {
      el.querySelectorAll("li, span").forEach((c) => {
        const t = norm(c.textContent);
        const tr = (DICT[lang] && DICT[lang][t]) || translateDynamic(t, lang);
        if (tr) c.textContent = tr;
      });
      return;
    }
    const raw = norm(el.textContent);
    if (!raw) return;
    const tr = (DICT[lang] && DICT[lang][raw]) || translateDynamic(raw, lang);
    if (tr && el.children.length === 0) {
      el.textContent = tr;
    }
  }

  function applyLang(lang) {
    if (!SUPPORTED.includes(lang)) lang = "en";
    currentLang = lang;
    isApplying = true;
    try {
      document.documentElement.lang = lang;
      try { localStorage.setItem(STORE_KEY, lang); } catch (e) {}

      // Document title
      const pTitle = PAGE_TITLES[pageName()];
      document.title = (lang === "en" || !pTitle || !pTitle[lang]) ? origDocTitle : pTitle[lang];

      // Rich HTML blocks (all 24 FAQ answers + page leads + mockup studio copy)
      origHtmlMap.forEach((entry, el) => {
        if (lang === "en") {
          el.innerHTML = entry.html;
        } else if (entry.tr[lang]) {
          el.innerHTML = entry.tr[lang];
        } else {
          el.innerHTML = entry.html;
        }
      });

      // Exact leaf text nodes
      origTextNodes.forEach((item) => {
        if (!item.node.isConnected) return;
        if (lang === "en") {
          item.node.nodeValue = item.orig;
        } else {
          const tr = (DICT[lang] && DICT[lang][item.key]) || translateDynamic(item.key, lang);
          item.node.nodeValue = tr ? (item.lead + tr + item.trail) : item.orig;
        }
      });

      // Attributes
      origAttrs.forEach(({ el, attr, orig }) => {
        if (lang === "en") {
          el.setAttribute(attr, orig);
        } else {
          const tr = ATTR_DICT[attr][orig] && ATTR_DICT[attr][orig][lang];
          el.setAttribute(attr, tr || orig);
        }
      });

      // Sync FAQ questions dataset + refresh search/count cleanly
      syncFaqQuestionDatasets(lang);
      if (typeof window.AUNIX_FAQ_REFRESH === "function") {
        window.AUNIX_FAQ_REFRESH();
      }
      // Translate live dynamic counters/elements
      ["faqCount", "shotMatchCount", "scTitle", "scDesc", "scPoints", "tourTitle", "tourDesc", "tourChips", "abiAdvice"].forEach((id) => {
        const el = document.getElementById(id);
        if (el) applyDynamicElement(el, lang);
      });

      // Switcher chrome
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

      window.dispatchEvent(new CustomEvent("aunix:langchange", { detail: { lang } }));
      window.dispatchEvent(new Event("resize"));
      requestAnimationFrame(() => window.dispatchEvent(new Event("resize")));
    } finally {
      isApplying = false;
    }
  }

  function injectFallbackStyles() {
    if (document.querySelector('link[href*="site.css"]') || document.getElementById("i18nFallbackCss")) return;
    const st = document.createElement("style");
    st.id = "i18nFallbackCss";
    st.textContent = `
      .lang-wrap{position:relative;display:inline-flex;align-items:center}
      .lang-btn{display:inline-flex;align-items:center;gap:6px;height:34px;padding:0 10px;border-radius:99px;border:1px solid var(--line);background:var(--fill);color:var(--fg);font-size:12px;font-weight:700;cursor:pointer}
      .lang-flag{width:18px;height:12px;border-radius:2px;box-shadow:0 0 0 1px rgba(128,128,128,.25);flex:none}
      .lang-chev{width:12px;height:12px;opacity:.7;flex:none}
      .lang-menu{position:absolute;top:calc(100% + 8px);right:0;min-width:154px;padding:6px;border-radius:16px;border:1px solid var(--line);background:var(--panel2,#1c1c1e);box-shadow:0 16px 40px rgba(0,0,0,.45);z-index:300;display:flex;flex-direction:column;gap:2px}
      .lang-menu[hidden]{display:none!important}
      .lang-opt{display:flex;align-items:center;gap:9px;width:100%;padding:8px 10px;border:0;border-radius:10px;background:transparent;color:var(--fg);font-size:13px;font-weight:500;text-align:left;cursor:pointer}
      .lang-opt span{flex:1}
      .lang-opt small{font-size:10.5px;font-weight:700;opacity:.55}
      .lang-opt:hover{background:rgba(128,128,128,.16)}
      .lang-opt.is-active{background:rgba(229,9,36,.16);font-weight:700}
    `;
    document.head.appendChild(st);
  }

  function mountSwitcher() {
    if (document.getElementById("langWrap")) return;
    injectFallbackStyles();

    const actions = document.querySelector(".nav-actions");
    const studioHead = document.querySelector(".st-head-in");
    const host = actions || studioHead;
    if (!host) return;

    const wrap = document.createElement("div");
    wrap.className = "lang-wrap";
    wrap.id = "langWrap";
    wrap.innerHTML = `
      <button type="button" class="lang-btn" id="langToggleBtn" aria-haspopup="listbox" aria-expanded="false" aria-label="Change language"></button>
      <div class="lang-menu" id="langMenu" role="listbox" aria-label="Languages" hidden>
        ${SUPPORTED.map((k) => `<button type="button" class="lang-opt" role="option" data-lang="${k}" aria-selected="false">${FLAGS[k]}<span>${LANGS[k].name}</span><small>${LANGS[k].code}</small></button>`).join("")}
      </div>`;

    const beforeEl = actions ? (document.getElementById("themeToggle") || actions.firstChild) : document.getElementById("studioMode");
    host.insertBefore(wrap, beforeEl || null);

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

  function observeDynamicText() {
    const ids = ["faqCount", "shotMatchCount", "scTitle", "scDesc", "scPoints", "tourTitle", "tourDesc", "tourChips", "abiAdvice"];
    const obs = new MutationObserver((muts) => {
      if (isApplying || currentLang === "en") return;
      isApplying = true;
      try {
        const touched = new Set();
        muts.forEach((m) => {
          const el = m.target.nodeType === 1 ? m.target : m.target.parentElement;
          const hit = el && el.closest("#" + ids.join(",#"));
          if (hit) touched.add(hit);
        });
        touched.forEach((el) => applyDynamicElement(el, currentLang));
      } finally {
        isApplying = false;
      }
    });
    ids.forEach((id) => {
      const el = document.getElementById(id);
      if (el) obs.observe(el, { childList: true, characterData: true, subtree: true });
    });
  }

  function init() {
    // Index original English FAQ questions BEFORE any translation runs
    document.querySelectorAll(".faq-group .faq-item summary > span:first-child").forEach((sp) => {
      if (!sp.dataset.enOrig) sp.dataset.enOrig = norm(sp.textContent);
    });
    // Also index index.html iOS banner line cleanly
    const iosBanner = Array.from(document.querySelectorAll("p.meta-line")).find((p) => (p.textContent || "").includes("with live Liquid Glass effects."));
    if (iosBanner && !origHtmlMap.has(iosBanner)) {
      origHtmlMap.set(iosBanner, {
        html: iosBanner.innerHTML,
        tr: {
          hi: `लाइव Liquid Glass इफ़ेक्ट के साथ इंटरैक्टिव 25-पेज <strong>नया रीडिज़ाइन UI मॉकअप (आगामी)</strong> प्रीव्यू करें।`,
          ru: `Изучите интерактивный 25-страничный <strong>НОВЫЙ макет UI (скоро)</strong> с живыми эффектами Liquid Glass.`,
          zh: `立即体验配备实时 Liquid Glass 效果的 25 页 <strong>全新重设计 UI 原型（即将推出）</strong>。`
        }
      });
    }
    collectRichSelectors();
    indexTextAndAttrs();
    mountSwitcher();
    let initial = "en";
    try {
      const saved = localStorage.getItem(STORE_KEY);
      if (saved && SUPPORTED.includes(saved)) initial = saved;
    } catch (e) {}
    applyLang(initial);
    observeDynamicText();
  }

  window.AUNIX_I18N = {
    getLang: () => currentLang,
    applyLang,
    t: (str) => (currentLang === "en" ? str : ((DICT[currentLang] && DICT[currentLang][str]) || translateDynamic(str, currentLang) || str))
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
