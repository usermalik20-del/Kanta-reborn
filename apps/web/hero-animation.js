/* KANTA Hero — aurora night-sky canvas + live stage card
   The stage is always night, in both themes. */
(function () {
  "use strict";
  var reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  /* ---------- Aurora canvas: stars + ribbons + mountain ridges ---------- */
  function initAurora() {
    var canvas = document.getElementById("hero-aurora");
    if (!canvas) return;
    var ctx = canvas.getContext("2d");
    var w = 0, h = 0, t = Math.random() * 100;
    var stars = [];
    var ridgeBack = [];
    var ridgeFront = [];
    var running = false;
    var raf = 0;

    function seededRidge(segments, seed) {
      var pts = [];
      var s = seed;
      function rnd() { s = (s * 16807) % 2147483647; return s / 2147483647; }
      for (var i = 0; i <= segments; i++) {
        pts.push(rnd());
      }
      return pts;
    }

    function resize() {
      var rect = canvas.parentElement.getBoundingClientRect();
      var dpr = Math.min(2, window.devicePixelRatio || 1);
      w = Math.max(1, Math.round(rect.width));
      h = Math.max(1, Math.round(rect.height));
      canvas.width = w * dpr;
      canvas.height = h * dpr;
      canvas.style.width = w + "px";
      canvas.style.height = h + "px";
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

      var count = Math.min(140, Math.floor(w / 9));
      stars = [];
      for (var i = 0; i < count; i++) {
        stars.push({
          x: Math.random() * w,
          y: Math.random() * h * 0.62,
          r: 0.4 + Math.random() * 1.1,
          ph: Math.random() * Math.PI * 2,
          sp: 0.4 + Math.random() * 1.2
        });
      }
      ridgeBack = seededRidge(14, 987654321);
      ridgeFront = seededRidge(10, 424242);
      if (reduced) draw();
    }

    function ridgeY(pts, i, base, amp, xStep) {
      var idx = Math.min(pts.length - 1, Math.floor(i / xStep));
      var next = Math.min(pts.length - 1, idx + 1);
      var f = (i - idx * xStep) / xStep;
      var v = pts[idx] * (1 - f) + pts[next] * f;
      return base + (v - 0.5) * amp;
    }

    function drawRidge(base, amp, color, xStep) {
      var pts = base > h * 0.8 ? ridgeFront : ridgeBack;
      ctx.beginPath();
      ctx.moveTo(0, h);
      var step = Math.max(6, Math.floor(w / 160));
      for (var x = 0; x <= w; x += step) {
        ctx.lineTo(x, ridgeY(pts, x, base, amp, xStep));
      }
      ctx.lineTo(w, h);
      ctx.closePath();
      ctx.fillStyle = color;
      ctx.fill();
    }

    function drawRibbon(rgba, baseFrac, amp, speed, phase, band) {
      var step = Math.max(8, Math.floor(w / 140));
      ctx.beginPath();
      var top = h * baseFrac - band;
      for (var x = 0; x <= w; x += step) {
        var y = h * baseFrac +
          Math.sin(x * 0.0045 + t * speed + phase) * h * amp +
          Math.sin(x * 0.012 - t * speed * 0.6 + phase * 2) * h * amp * 0.4;
        if (x === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y);
      }
      for (var x2 = w; x2 >= 0; x2 -= step) {
        var y2 = h * baseFrac + band * 0.9 +
          Math.sin(x2 * 0.0045 + t * speed + phase) * h * amp +
          Math.sin(x2 * 0.012 - t * speed * 0.6 + phase * 2) * h * amp * 0.4;
        ctx.lineTo(x2, y2);
      }
      ctx.closePath();
      var g = ctx.createLinearGradient(0, top, 0, h * baseFrac + band);
      g.addColorStop(0, "rgba(0,0,0,0)");
      g.addColorStop(0.55, rgba);
      g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = g;
      ctx.fill();
    }

    function draw() {
      ctx.clearRect(0, 0, w, h);

      var sky = ctx.createLinearGradient(0, 0, 0, h);
      sky.addColorStop(0, "#05060f");
      sky.addColorStop(0.75, "#0b0e1d");
      sky.addColorStop(1, "#0d1026");
      ctx.fillStyle = sky;
      ctx.fillRect(0, 0, w, h);

      /* stars */
      for (var i = 0; i < stars.length; i++) {
        var s = stars[i];
        var a = 0.18 + 0.5 * Math.abs(Math.sin(t * s.sp * 0.6 + s.ph));
        ctx.fillStyle = "rgba(255,255,255," + a.toFixed(3) + ")";
        ctx.fillRect(s.x, s.y, s.r, s.r);
      }

      /* aurora ribbons */
      ctx.globalCompositeOperation = "lighter";
      drawRibbon("rgba(95,209,217,0.16)", 0.30, 0.075, 0.22, 0.0, 0.13);
      drawRibbon("rgba(184,102,215,0.14)", 0.40, 0.09, 0.16, 2.1, 0.15);
      drawRibbon("rgba(247,201,102,0.07)", 0.52, 0.06, 0.12, 4.2, 0.10);
      ctx.globalCompositeOperation = "source-over";

      /* mountain ridges */
      drawRidge(h * 0.80, h * 0.16, "rgba(18,22,43,0.85)", 90);
      drawRidge(h * 0.90, h * 0.14, "rgba(7,9,18,0.92)", 140);
    }

    function tick() {
      if (!running) return;
      t += 0.016;
      draw();
      raf = requestAnimationFrame(tick);
    }
    function start() {
      if (running || reduced) return;
      running = true;
      raf = requestAnimationFrame(tick);
    }
    function stop() {
      running = false;
      cancelAnimationFrame(raf);
    }

    window.addEventListener("resize", resize);
    document.addEventListener("visibilitychange", function () {
      if (document.hidden) stop(); else start();
    });
    if ("IntersectionObserver" in window) {
      new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          if (e.isIntersecting) start(); else stop();
        });
      }, { threshold: 0 }).observe(canvas);
    }
    resize();
    start();
  }

  /* ---------- Live stage card ---------- */
  var LYRICS = [
    "When the morning light breaks through…",
    "I will sing together with you…",
    "Starlight echo, carry me home…",
    "Every voice a flame, never alone…"
  ];
  var SONGS = ["Morning Light", "Starlight Echo", "Sing Together", "Morning Light"];

  function initStage() {
    var stage = document.querySelector("[data-mockup-stage]");
    if (!stage) return;
    var lineEl = stage.querySelector("[data-mockup-line]");
    var meterEl = stage.querySelector("[data-mockup-meter] i");
    var upEl = stage.querySelector("[data-mockup-upnext]");
    var idx = 0;

    function renderUpnext(active) {
      if (!upEl) return;
      var next = [];
      for (var i = 1; i <= 2; i++) {
        next.push(i + ". " + SONGS[(active + i) % SONGS.length]);
      }
      upEl.textContent = "Up next · " + next.join("  ·  ");
    }

    if (reduced || !lineEl) {
      if (lineEl) lineEl.textContent = LYRICS[0];
      if (meterEl) meterEl.style.width = "42%";
      renderUpnext(0);
      return;
    }

    function typeLine(text, done) {
      var i = 0;
      lineEl.textContent = "";
      (function tickType() {
        if (i <= text.length) {
          lineEl.textContent = text.slice(0, i) + (i < text.length ? "▍" : "");
          if (meterEl) meterEl.style.width = Math.round((i / text.length) * 100) + "%";
          i++;
          setTimeout(tickType, 42);
        } else {
          lineEl.textContent = text;
          setTimeout(done, 2600);
        }
      })();
    }

    function cycle() {
      renderUpnext(idx % SONGS.length);
      typeLine(LYRICS[idx % LYRICS.length], function () { idx++; cycle(); });
    }
    cycle();
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () { initAurora(); initStage(); });
  } else { initAurora(); initStage(); }
})();
