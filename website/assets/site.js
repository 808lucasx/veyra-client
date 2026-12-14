(function () {
  "use strict";

  var $$ = function (sel, root) { return Array.prototype.slice.call((root || document).querySelectorAll(sel)); };
  var reduced = window.matchMedia && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  var finePointer = window.matchMedia && window.matchMedia("(hover: hover) and (pointer: fine)").matches;

  // ---------------------------------------------------------------
  // Downloads: point buttons at the newest installer for this OS.
  // downloads.json is refreshed on the server from the latest GitHub
  // release; without it the links keep pointing at the releases page.
  // ---------------------------------------------------------------
  var ua = navigator.userAgent || "";
  var os = /Windows/i.test(ua) ? "windows"
    : /Linux|X11/i.test(ua) && !/Android/i.test(ua) ? "linux"
    : /Mac OS X|Macintosh/i.test(ua) ? "mac" : "other";

  var label = os === "windows" ? "Download for Windows" : os === "linux" ? "Download for Linux" : null;
  if (label) $$('[data-dl="main"]').forEach(function (a) { a.textContent = label; });

  fetch("/downloads.json", { cache: "no-cache" })
    .then(function (r) { return r.ok ? r.json() : null; })
    .then(function (d) {
      if (!d) return;
      $$("[data-dl]").forEach(function (a) {
        var key = a.getAttribute("data-dl");
        var url = key === "main"
          ? (os === "windows" ? d.windows : os === "linux" ? d.linux_appimage : d.page)
          : d[key];
        if (url) a.href = url;
      });
      if (d.version) {
        $$("[data-dl-version]").forEach(function (p) {
          p.textContent = "Version " + d.version + " · Windows and Linux. macOS is coming later.";
        });
      }
    })
    .catch(function () {});

  // ---------------------------------------------------------------
  // Mod marquee: duplicate each row so the scroll loops without a gap.
  // ---------------------------------------------------------------
  $$("[data-marquee]").forEach(function (row) {
    Array.prototype.slice.call(row.children).forEach(function (li) {
      var copy = li.cloneNode(true);
      copy.setAttribute("aria-hidden", "true");
      row.appendChild(copy);
    });
  });

  // ---------------------------------------------------------------
  // Code block: one span per line so lines can type in.
  // ---------------------------------------------------------------
  $$(".code code").forEach(function (code) {
    code.innerHTML = code.innerHTML.split("\n").map(function (line, i) {
      return '<span class="line" data-i="' + i + '">' + (line || " ") + "</span>";
    }).join("");
    $$(".line", code).forEach(function (line, i) { line.style.setProperty("--d", (i * 0.045).toFixed(3) + "s"); });
  });

  // ---------------------------------------------------------------
  // Screenshot carousel. The progress bar's animation drives timing,
  // so pausing on hover pauses the bar and the slide change together.
  // ---------------------------------------------------------------
  var tabsBox = document.querySelector(".tabs");
  var tabs = $$(".tab");
  var slides = $$(".slide");
  var slideBox = document.querySelector(".slides");
  var current = 0;

  function show(i) {
    current = (i + slides.length) % slides.length;
    tabs.forEach(function (t, n) {
      t.classList.toggle("active", n === current);
      t.setAttribute("aria-selected", n === current ? "true" : "false");
    });
    slides.forEach(function (s, n) { s.classList.toggle("active", n === current); });
  }

  if (tabsBox && slides.length > 1) {
    tabs.forEach(function (t, n) {
      t.addEventListener("click", function () {
        tabsBox.classList.remove("autoplay");
        show(n);
      });
    });
    if (!reduced) {
      tabsBox.addEventListener("animationend", function (e) {
        if (e.animationName === "progress" && tabsBox.classList.contains("autoplay")) show(current + 1);
      });
      if (slideBox) {
        slideBox.addEventListener("mouseenter", function () { tabsBox.classList.add("paused"); });
        slideBox.addEventListener("mouseleave", function () { tabsBox.classList.remove("paused"); });
      }
    }
  }

  if (reduced) return;

  // Everything below is motion only.
  document.documentElement.classList.add("motion");

  // ---------------------------------------------------------------
  // Scroll reveal with a stagger inside each group.
  // ---------------------------------------------------------------
  var groups = [
    { sel: ".section h2, .section .sub, .section > .wrap > .fine", kind: "" },
    { sel: ".tabs", kind: "" },
    { sel: ".slides", kind: "zoom" },
    { sel: ".trio article", kind: "", stagger: 0.09 },
    { sel: ".stat", kind: "zoom", stagger: 0.09 },
    { sel: ".duo article", kind: "", stagger: 0.1 },
    { sel: ".checks", kind: "" },
    { sel: ".checks li", kind: "from-left", stagger: 0.07 },
    { sel: "#launcher .cta, #source .cta, #source .fine", kind: "" },
    { sel: ".versions", kind: "from-right" },
    { sel: ".chips li", kind: "zoom", stagger: 0.04 },
    { sel: ".versions-title", kind: "" },
    { sel: ".shot-col", kind: "from-left" },
    { sel: ".code", kind: "from-right" },
    { sel: ".footer-grid > div", kind: "", stagger: 0.06 },
  ];

  var revealables = [];
  groups.forEach(function (g) {
    var byParent = new Map();
    $$(g.sel).forEach(function (el) {
      if (el.classList.contains("reveal")) return;
      el.classList.add("reveal");
      if (g.kind) el.classList.add(g.kind);
      var siblings = byParent.get(el.parentNode) || 0;
      byParent.set(el.parentNode, siblings + 1);
      if (g.stagger) el.style.setProperty("--d", (siblings * g.stagger).toFixed(3) + "s");
      revealables.push(el);
    });
  });

  function countUp(el) {
    var target = parseInt(el.textContent, 10);
    if (!(target > 0)) return;
    var start = null;
    var duration = 1100;
    el.textContent = "0";
    function step(t) {
      if (start === null) start = t;
      var p = Math.min(1, (t - start) / duration);
      var eased = 1 - Math.pow(1 - p, 3);
      el.textContent = String(Math.round(eased * target));
      if (p < 1) requestAnimationFrame(step);
    }
    requestAnimationFrame(step);
  }

  if ("IntersectionObserver" in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (e) {
        if (!e.isIntersecting) return;
        var el = e.target;
        el.classList.add("in");
        if (el.classList.contains("stat")) countUp(el.querySelector("strong"));
        if (el.classList.contains("tabs") && el.querySelector(".tab.active")) el.classList.add("autoplay");
        io.unobserve(el);
      });
    }, { rootMargin: "0px 0px -10% 0px", threshold: 0.12 });
    revealables.forEach(function (el) { io.observe(el); });
  } else {
    revealables.forEach(function (el) { el.classList.add("in"); });
    if (tabsBox) tabsBox.classList.add("autoplay");
  }

  // ---------------------------------------------------------------
  // Hero screenshot leans back and flattens as it scrolls into view.
  // ---------------------------------------------------------------
  var heroShot = document.querySelector(".hero-shot");
  var nav = document.querySelector(".nav");
  var ticking = false;

  function onScroll() {
    if (ticking) return;
    ticking = true;
    requestAnimationFrame(function () {
      ticking = false;
      var y = window.scrollY || window.pageYOffset;
      if (nav) nav.classList.toggle("scrolled", y > 8);
      if (heroShot) {
        var rect = heroShot.getBoundingClientRect();
        var vh = window.innerHeight || 800;
        // 0 when the shot's top sits at the bottom of the viewport, 1 when it reaches 25% from the top.
        var p = Math.min(1, Math.max(0, (vh - rect.top) / (vh * 0.75)));
        var lean = (1 - p) * 18;
        heroShot.style.setProperty("--lean", lean.toFixed(2) + "deg");
        heroShot.style.setProperty("--lean-scale", (0.94 + p * 0.06).toFixed(4));
      }
    });
  }

  if (heroShot) heroShot.classList.add("leaning");
  window.addEventListener("scroll", onScroll, { passive: true });
  window.addEventListener("resize", onScroll, { passive: true });
  onScroll();

  if (!finePointer) return;

  // ---------------------------------------------------------------
  // Screenshot frames tilt toward the cursor, with a moving glare.
  // ---------------------------------------------------------------
  $$(".frame").forEach(function (frame) {
    if (frame.classList.contains("hero-shot")) return;
    frame.classList.add("tiltable");
    var glare = document.createElement("span");
    glare.className = "glare";
    glare.setAttribute("aria-hidden", "true");
    frame.appendChild(glare);

    var pending = null;
    frame.addEventListener("pointermove", function (e) {
      var r = frame.getBoundingClientRect();
      pending = { x: (e.clientX - r.left) / r.width, y: (e.clientY - r.top) / r.height };
      if (frame._raf) return;
      frame._raf = requestAnimationFrame(function () {
        frame._raf = 0;
        if (!pending) return;
        frame.classList.add("tracking");
        frame.style.setProperty("--ry", ((pending.x - 0.5) * 9).toFixed(2) + "deg");
        frame.style.setProperty("--rx", ((0.5 - pending.y) * 7).toFixed(2) + "deg");
        frame.style.setProperty("--gx", (pending.x * 100).toFixed(1) + "%");
        frame.style.setProperty("--gy", (pending.y * 100).toFixed(1) + "%");
      });
    });
    frame.addEventListener("pointerleave", function () {
      pending = null;
      frame.classList.remove("tracking");
      frame.style.setProperty("--rx", "0deg");
      frame.style.setProperty("--ry", "0deg");
    });
  });

  // ---------------------------------------------------------------
  // Cards: a spotlight and glowing edge that follow the cursor.
  // ---------------------------------------------------------------
  $$(".trio article, .duo article, .stat, .versions").forEach(function (card) {
    card.classList.add("spot");
    card.addEventListener("pointermove", function (e) {
      var r = card.getBoundingClientRect();
      card.style.setProperty("--mx", (e.clientX - r.left).toFixed(0) + "px");
      card.style.setProperty("--my", (e.clientY - r.top).toFixed(0) + "px");
    });
  });
})();
