/* ==========================================================================
   CLros Phone Landing Page — Configuration & Interactive Preview
   Update githubOwner & githubRepo below before pushing to GitHub Pages.
   ========================================================================== */

const CLROS_CONFIG = {
  // Set your GitHub username and the repository hosting CLros Phone APK releases:
  githubOwner: "YOUR_GITHUB_USERNAME",
  githubRepo: "clros-phone",
  fallbackVersion: "1.1.5.6",
  androidMin: "Android 10+",
  telegramUrl: "https://t.me/Fahim_Dev",
  subdomain: "clrosphone.msf.pro.bd"
};

(function initSite() {
  initThemeToggle();
  initReleaseLinks();
  initPhonePreview();
  initFaqAccordion();
  initScrollReveal();
})();

/* --------------------------------------------------------------------------
   1. Auto Light / Dark Theme Toggle
   -------------------------------------------------------------------------- */
function initThemeToggle() {
  const root = document.documentElement;
  const toggleBtn = document.getElementById("theme-toggle");
  if (!toggleBtn) return;

  const prefersDark = () =>
    window.matchMedia && window.matchMedia("(prefers-color-scheme: dark)").matches;

  function resolveCurrentTheme() {
    const explicit = root.getAttribute("data-theme");
    if (explicit === "dark" || explicit === "light") return explicit;
    return prefersDark() ? "dark" : "light";
  }

  function updateToggleIcon() {
    const isDark = resolveCurrentTheme() === "dark";
    toggleBtn.setAttribute("aria-label", isDark ? "Switch to light mode" : "Switch to dark mode");
    toggleBtn.setAttribute("title", isDark ? "Switch to light mode" : "Switch to dark mode");
    const sun = toggleBtn.querySelector(".icon-sun");
    const moon = toggleBtn.querySelector(".icon-moon");
    if (sun && moon) {
      sun.style.display = isDark ? "block" : "none";
      moon.style.display = isDark ? "none" : "block";
    }
  }

  toggleBtn.addEventListener("click", () => {
    const next = resolveCurrentTheme() === "dark" ? "light" : "dark";
    root.setAttribute("data-theme", next);
    try {
      localStorage.setItem("clros-theme", next);
    } catch (_) {
      // Ignore storage failures in private browsing
    }
    updateToggleIcon();
  });

  if (window.matchMedia) {
    window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => {
      if (!root.getAttribute("data-theme")) {
        updateToggleIcon();
      }
    });
  }

  updateToggleIcon();
}

/* --------------------------------------------------------------------------
   2. GitHub Releases Direct APK Hydration (Safe HTTPS Validation)
   -------------------------------------------------------------------------- */
function initReleaseLinks() {
  const versionNodes = document.querySelectorAll("[data-app-version]");
  const sizeNode = document.getElementById("apk-size-label");
  const downloadBtns = document.querySelectorAll("[data-download-apk]");
  const releasesLinks = document.querySelectorAll("[data-releases-link]");

  versionNodes.forEach((el) => {
    el.textContent = "v" + CLROS_CONFIG.fallbackVersion;
  });

  const isConfigured =
    CLROS_CONFIG.githubOwner &&
    CLROS_CONFIG.githubOwner !== "YOUR_GITHUB_USERNAME" &&
    CLROS_CONFIG.githubRepo;

  const fallbackReleasesUrl = isConfigured
    ? "https://github.com/" +
      encodeURIComponent(CLROS_CONFIG.githubOwner) +
      "/" +
      encodeURIComponent(CLROS_CONFIG.githubRepo) +
      "/releases/latest"
    : "#download";

  downloadBtns.forEach((btn) => {
    btn.setAttribute("href", fallbackReleasesUrl);
    if (isConfigured) {
      btn.setAttribute("target", "_blank");
      btn.setAttribute("rel", "noopener noreferrer");
    }
  });

  releasesLinks.forEach((link) => {
    link.setAttribute("href", fallbackReleasesUrl);
    if (isConfigured) {
      link.setAttribute("target", "_blank");
      link.setAttribute("rel", "noopener noreferrer");
    }
  });

  if (!isConfigured) return;

  const apiUrl =
    "https://api.github.com/repos/" +
    encodeURIComponent(CLROS_CONFIG.githubOwner) +
    "/" +
    encodeURIComponent(CLROS_CONFIG.githubRepo) +
    "/releases/latest";

  fetch(apiUrl, { headers: { Accept: "application/vnd.github+json" } })
    .then((res) => (res.ok ? res.json() : null))
    .then((data) => {
      if (!data || typeof data !== "object") return;
      if (typeof data.tag_name === "string" && data.tag_name.trim()) {
        const cleanTag = data.tag_name.trim().replace(/^v/i, "");
        versionNodes.forEach((el) => {
          el.textContent = "v" + cleanTag;
        });
      }
      if (Array.isArray(data.assets)) {
        const apkAsset = data.assets.find(
          (a) =>
            a &&
            typeof a.name === "string" &&
            a.name.toLowerCase().endsWith(".apk") &&
            typeof a.browser_download_url === "string" &&
            a.browser_download_url.startsWith("https://github.com/")
        );
        if (apkAsset) {
          downloadBtns.forEach((btn) => {
            btn.setAttribute("href", apkAsset.browser_download_url);
          });
          if (sizeNode && typeof apkAsset.size === "number" && apkAsset.size > 0) {
            const mb = (apkAsset.size / (1024 * 1024)).toFixed(1);
            sizeNode.textContent = mb + " MB APK";
          }
        }
      }
    })
    .catch(() => {
      // Keep clean fallback release URL silently
    });
}

/* --------------------------------------------------------------------------
   3. Interactive 3-Tab CLros Phone Preview (T9 Dialer / Multi-SIP / Usage)
   -------------------------------------------------------------------------- */
function initPhonePreview() {
  const tabBtns = document.querySelectorAll(".phone-tab-btn");
  const panels = document.querySelectorAll(".phone-panel");
  if (!tabBtns.length) return;

  tabBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      const target = btn.getAttribute("data-panel");
      tabBtns.forEach((b) => b.setAttribute("aria-selected", String(b === btn)));
      panels.forEach((panel) => {
        panel.classList.toggle("active", panel.getAttribute("data-panel-content") === target);
      });
    });
  });

  // Interactive T9 Dialer inside preview
  const dialedEl = document.getElementById("mock-dialed-text");
  const clearBtn = document.getElementById("mock-clear-btn");
  const matchList = document.getElementById("mock-match-list");
  const keyBtns = document.querySelectorAll(".mock-key");

  const sampleContacts = [
    { name: "Fahim Office", number: "09649644260", operator: "Bangla Call • BD", initials: "FO" },
    { name: "Tanvir Support", number: "09647112233", operator: "WEBLINK • BD", initials: "TS" },
    { name: "Nadia Home", number: "01712345678", operator: "GP • BD", initials: "NH" }
  ];

  let dialed = "0964";

  function renderT9Preview() {
    if (!dialedEl || !matchList) return;
    dialedEl.textContent = dialed || "Type number or T9…";
    if (clearBtn) {
      clearBtn.style.visibility = dialed ? "visible" : "hidden";
    }

    const q = dialed.replace(/\D/g, "");
    const filtered = q
      ? sampleContacts.filter((c) => c.number.includes(q))
      : sampleContacts.slice(0, 2);
    const toShow = filtered.length ? filtered.slice(0, 2) : sampleContacts.slice(0, 1);

    matchList.textContent = "";
    toShow.forEach((c) => {
      const row = document.createElement("div");
      row.className = "mock-contact-row";

      const av = document.createElement("div");
      av.className = "mock-avatar";
      av.textContent = c.initials;

      const meta = document.createElement("div");
      meta.className = "mock-contact-meta";

      const name = document.createElement("div");
      name.className = "mock-contact-name";
      name.textContent = c.name;

      const sub = document.createElement("div");
      sub.className = "mock-contact-sub mono";
      sub.textContent = c.number;

      const op = document.createElement("span");
      op.className = "mock-op-pill";
      op.textContent = c.operator;

      meta.appendChild(name);
      meta.appendChild(sub);
      row.appendChild(av);
      row.appendChild(meta);
      row.appendChild(op);
      matchList.appendChild(row);
    });
  }

  keyBtns.forEach((btn) => {
    btn.addEventListener("click", () => {
      const digit = btn.getAttribute("data-digit") || "";
      if (dialed.length < 13) {
        dialed += digit;
        renderT9Preview();
      }
    });
  });

  if (clearBtn) {
    clearBtn.addEventListener("click", () => {
      dialed = dialed.length > 1 ? dialed.slice(0, -1) : "";
      renderT9Preview();
    });
  }
  renderT9Preview();

  // Interactive 7-Day Usage Chart inside preview
  const usageData = {
    all: {
      total: "2h 18m",
      avg: "19m 42s",
      days: [
        { d: "Tue", pct: 42, dur: "16m", calls: "5 calls · SIP 11m · SIM 5m" },
        { d: "Wed", pct: 68, dur: "26m", calls: "8 calls · SIP 18m · SIM 8m" },
        { d: "Thu", pct: 32, dur: "12m", calls: "4 calls · SIP 9m · SIM 3m" },
        { d: "Fri", pct: 86, dur: "34m", calls: "11 calls · SIP 25m · SIM 9m" },
        { d: "Sat", pct: 50, dur: "19m", calls: "6 calls · SIP 14m · SIM 5m" },
        { d: "Sun", pct: 24, dur: "9m", calls: "3 calls · SIP 6m · SIM 3m" },
        { d: "Mon", pct: 62, dur: "22m", calls: "7 calls · SIP 16m · SIM 6m" }
      ]
    },
    sip: {
      total: "1h 39m",
      avg: "14m 08s",
      days: [
        { d: "Tue", pct: 44, dur: "11m", calls: "3 SIP calls" },
        { d: "Wed", pct: 72, dur: "18m", calls: "6 SIP calls" },
        { d: "Thu", pct: 36, dur: "9m", calls: "3 SIP calls" },
        { d: "Fri", pct: 95, dur: "25m", calls: "8 SIP calls" },
        { d: "Sat", pct: 56, dur: "14m", calls: "4 SIP calls" },
        { d: "Sun", pct: 24, dur: "6m", calls: "2 SIP calls" },
        { d: "Mon", pct: 64, dur: "16m", calls: "5 SIP calls" }
      ]
    },
    sim: {
      total: "39m",
      avg: "5m 34s",
      days: [
        { d: "Tue", pct: 55, dur: "5m", calls: "2 SIM calls" },
        { d: "Wed", pct: 88, dur: "8m", calls: "2 SIM calls" },
        { d: "Thu", pct: 33, dur: "3m", calls: "1 SIM call" },
        { d: "Fri", pct: 95, dur: "9m", calls: "3 SIM calls" },
        { d: "Sat", pct: 55, dur: "5m", calls: "2 SIM calls" },
        { d: "Sun", pct: 33, dur: "3m", calls: "1 SIM call" },
        { d: "Mon", pct: 66, dur: "6m", calls: "2 SIM calls" }
      ]
    }
  };

  let activeFilter = "all";
  let selectedDay = 6;

  const filterChips = document.querySelectorAll(".mock-filter-chip");
  const barCols = document.querySelectorAll(".mock-bar-col");
  const kpiTotal = document.getElementById("mock-kpi-total");
  const kpiAvg = document.getElementById("mock-kpi-avg");
  const detailDay = document.getElementById("mock-detail-day");
  const detailVal = document.getElementById("mock-detail-val");

  function renderUsagePreview() {
    const dataset = usageData[activeFilter];
    if (!dataset) return;
    if (kpiTotal) kpiTotal.textContent = dataset.total;
    if (kpiAvg) kpiAvg.textContent = dataset.avg;

    barCols.forEach((col, i) => {
      const entry = dataset.days[i];
      if (!entry) return;
      col.classList.toggle("selected", i === selectedDay);
      const fill = col.querySelector(".mock-bar-fill");
      if (fill) {
        fill.style.height = Math.max(14, Math.round(entry.pct * 0.88)) + "px";
      }
    });

    const chosen = dataset.days[selectedDay] || dataset.days[6];
    if (detailDay) detailDay.textContent = (selectedDay === 6 ? "Today · " : "") + chosen.d + " — " + chosen.calls;
    if (detailVal) detailVal.textContent = chosen.dur;
  }

  filterChips.forEach((chip) => {
    chip.addEventListener("click", () => {
      activeFilter = chip.getAttribute("data-usage-filter") || "all";
      filterChips.forEach((c) => c.classList.toggle("active", c === chip));
      renderUsagePreview();
    });
  });

  barCols.forEach((col, i) => {
    col.addEventListener("click", () => {
      selectedDay = i;
      renderUsagePreview();
    });
  });

  renderUsagePreview();
}

/* --------------------------------------------------------------------------
   4. Accessible FAQ Accordion
   -------------------------------------------------------------------------- */
function initFaqAccordion() {
  const triggers = document.querySelectorAll(".faq-trigger");
  triggers.forEach((trigger) => {
    trigger.addEventListener("click", () => {
      const item = trigger.closest(".faq-item");
      if (!item) return;
      const isOpen = item.classList.toggle("open");
      trigger.setAttribute("aria-expanded", String(isOpen));
    });
  });
}

/* --------------------------------------------------------------------------
   5. Subtle Scroll Reveal
   -------------------------------------------------------------------------- */
function initScrollReveal() {
  const nodes = document.querySelectorAll(".reveal");
  if (!nodes.length) return;
  if (!("IntersectionObserver" in window)) {
    nodes.forEach((n) => n.classList.add("visible"));
    return;
  }
  const io = new IntersectionObserver(
    (entries) => {
      entries.forEach((entry) => {
        if (entry.isIntersecting) {
          entry.target.classList.add("visible");
          io.unobserve(entry.target);
        }
      });
    },
    { threshold: 0.12 }
  );
  nodes.forEach((node) => io.observe(node));
}
