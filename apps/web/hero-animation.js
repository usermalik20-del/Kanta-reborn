/* KANTA Hero — Aurora Borealis Canvas Animation */
(function () {
  "use strict";
  var reduced = window.matchMedia("(prefers-reduced-motion: reduce)").matches;

  function initGradientCanvas() {
    var canvas = document.getElementById("hero-gradient");
    if (!canvas) return;
    var ctx = canvas.getContext("2d");
    var dpr = Math.min(2, window.devicePixelRatio || 1);
    var w, h, t = 0;

    function resize() {
      var rect = canvas.parentElement.getBoundingClientRect();
      w = rect.width; h = rect.height;
      canvas.width = w * dpr; canvas.height = h * dpr;
      canvas.style.width = w + "px"; canvas.style.height = h + "px";
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    }
    resize(); window.addEventListener("resize", resize);

    // Aurora bands — soft, flowing curtains of light
    var bands = new Array(6).fill(0);
    var bandColors = [
      { r: 95, g: 209, b: 217 },   // cyan-teal
      { r: 123, g: 143, b: 214 },  // soft blue
      { r: 184, g: 102, b: 215 },  // purple
      { r: 247, g: 201, b: 104 },  // gold
      { r: 95, g: 209, b: 217 },   // cyan (repeated for depth)
      { r: 123, g: 143, b: 214 }   // blue (repeated)
    ];

    function updateBands() {
      t += 0.008;
      for (var i = 0; i < bands.length; i++) {
        var speed = 0.3 + i * 0.15;
        var offset = i * 0.8;
        bands[i] = Math.sin(t * speed + offset) * 0.4 + 
                   Math.sin(t * speed * 1.7 + offset * 2) * 0.3 +
                   Math.random() * 0.05;
        bands[i] = Math.max(0.1, Math.min(1, bands[i]));
      }
    }

    function draw() {
      updateBands();
      ctx.clearRect(0, 0, w, h);

      // Draw aurora bands as soft, flowing gradients
      for (var i = 0; i < bands.length; i++) {
        var band = bands[i];
        var color = bandColors[i];
        var yBase = h * (0.2 + i * 0.12);
        var amplitude = 80 + band * 60;
        
        // Create a flowing wave path
        ctx.beginPath();
        ctx.moveTo(0, h);
        
        for (var x = 0; x <= w; x += 4) {
          var wave = Math.sin(x * 0.003 + t * (0.5 + i * 0.2)) * amplitude;
          var y = yBase + wave - (i * 30);
          ctx.lineTo(x, y);
        }
        
        ctx.lineTo(w, h);
        ctx.closePath();
        
        // Soft gradient fill for the band
        var grad = ctx.createLinearGradient(0, yBase - amplitude, 0, yBase + amplitude);
        grad.addColorStop(0, "rgba(" + color.r + "," + color.g + "," + color.b + "," + (band * 0.08) + ")");
        grad.addColorStop(0.5, "rgba(" + color.r + "," + color.g + "," + color.b + "," + (band * 0.15) + ")");
        grad.addColorStop(1, "rgba(" + color.r + "," + color.g + "," + color.b + ",0)");
        
        ctx.fillStyle = grad;
        ctx.fill();
      }

      // Subtle star field
      ctx.fillStyle = "rgba(255, 255, 255, 0.3)";
      for (var s = 0; s < 30; s++) {
        var sx = (Math.sin(s * 123.456 + t * 0.01) * 0.5 + 0.5) * w;
        var sy = (Math.cos(s * 789.012 + t * 0.005) * 0.5 + 0.5) * h * 0.6;
        var size = 0.5 + Math.sin(t + s) * 0.3;
        ctx.beginPath();
        ctx.arc(sx, sy, size, 0, Math.PI * 2);
        ctx.fill();
      }

      if (!reduced) requestAnimationFrame(draw);
      else { updateBands(); draw(); }
    }

    if (!reduced) requestAnimationFrame(draw);
    else { updateBands(); draw(); }
  }

  // Stage mockup animations (kept mostly the same)
  var LYRICS = ["When the morning light breaks through…", "I will sing together with you…", "Starlight echo, carry me home…", "Every voice a flame, never alone…"];
  var SINGERS = [["Morning Light", "You"], ["Starlight Echo", "Alex"], ["Sing Together", "Sam"], ["Morning Light", "Ria"]];

  function initStageMockup() {
    var stage = document.querySelector("[data-mockup-stage]");
    if (!stage || reduced) return;
    var lineEl = stage.querySelector("[data-mockup-line]");
    var chipEl = stage.querySelector("[data-mockup-chip]");
    var queueEl = stage.querySelector("[data-mockup-queue]");
    var meterEl = stage.querySelector("[data-mockup-meter]");
    var idx = 0;

    function typeLine(text, done) {
      var i = 0; lineEl.textContent = "";
      (function tick() {
        if (i <= text.length) { lineEl.textContent = text.slice(0, i) + (i < text.length ? "▍" : ""); i++; setTimeout(tick, 45); }
        else { lineEl.textContent = text; setTimeout(done, 2600); }
      })();
    }

    function renderQueue(active) {
      if (!queueEl) return;
      queueEl.innerHTML = SINGERS.map(function (s, i) {
        var on = i === active;
        return '<div class="mq-row' + (on ? " on" : "") + '">' +
          '<span class="mq-n">' + (i + 1) + '</span>' +
          '<span class="mq-t">' + s[0] + '</span>' +
          '<span class="mq-s">' + s[1] + '</span>' +
          (on ? '<span class="mq-live">● LIVE</span>' : "") + "</div>";
      }).join("");
    }

    function meterTick() {
      if (!meterEl) return;
      var v = 0.35 + 0.5 * Math.abs(Math.sin(Date.now() / 700)) + Math.random() * 0.12;
      meterEl.style.setProperty("--level", Math.min(1, v).toFixed(2));
    }
    setInterval(meterTick, 120);

    function cycle() {
      renderQueue(idx % SINGERS.length);
      if (chipEl) chipEl.textContent = "Character-level timed lyrics active";
      typeLine(LYRICS[idx % LYRICS.length], function () { idx++; cycle(); });
    }
    cycle();
  }

  if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", function () { initGradientCanvas(); initStageMockup(); });
  else { initGradientCanvas(); initStageMockup(); }
})();