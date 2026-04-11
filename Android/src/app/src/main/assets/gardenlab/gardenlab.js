// Copyright 2025 Google LLC — Apache 2.0
//
// Rendering-only WebView glue for Garden Lab. The Kotlin side drives everything via
// `gardenlab.applyDiff(json)` — this file contains no game rules.

(function () {
  const GRID = 8;
  const canvas = document.getElementById('grid');
  const ctx = canvas.getContext('2d');

  // Keep a local snapshot of the last seen tiles + drone so we can redraw on each diff.
  const state = {
    tick: 0,
    score: 0,
    tiles: Array.from({ length: GRID }, () =>
      Array.from({ length: GRID }, () => ({ type: 'grass', plant: null }))
    ),
    drone: { x: 0, y: 0, facing: 'east', energy: 100, energyCap: 100, coins: 0 },
  };

  // --- colors & sprite palette ------------------------------------------------
  const tileColors = {
    grass: '#3a6b42',
    soil: '#8a5a2b',
    rich_soil: '#5c3a1a',
    water: '#2d6aa6',
  };

  const speciesColors = {
    sunflower: '#f1c40f',
    daisy: '#f2f2f2',
    rose: '#c0392b',
    special: '#9b59b6',
  };

  function tileSize() {
    const w = Math.min(canvas.width, canvas.height);
    return Math.floor(w / GRID);
  }

  function drawTile(x, y, tile) {
    const ts = tileSize();
    ctx.fillStyle = tileColors[tile.type] || '#222';
    ctx.fillRect(x * ts, y * ts, ts, ts);
    if (tile.plant) {
      const cx = x * ts + ts / 2;
      const cy = y * ts + ts / 2;
      const baseColor = speciesColors[tile.plant.species] || '#fff';
      // Stage influences size.
      const stageSize = {
        seed: 0.15,
        sprout: 0.25,
        growing: 0.4,
        blooming: 0.55,
        mature: 0.7,
      }[tile.plant.stage] || 0.3;
      ctx.beginPath();
      ctx.arc(cx, cy, (ts / 2) * stageSize, 0, Math.PI * 2);
      ctx.fillStyle = baseColor;
      ctx.fill();
      ctx.strokeStyle = 'rgba(0,0,0,0.25)';
      ctx.lineWidth = 1;
      ctx.stroke();
    }
  }

  function drawDrone() {
    const ts = tileSize();
    const d = state.drone;
    const cx = d.x * ts + ts / 2;
    const cy = d.y * ts + ts / 2;
    // Body.
    ctx.fillStyle = '#ffffff';
    ctx.beginPath();
    ctx.arc(cx, cy, ts * 0.32, 0, Math.PI * 2);
    ctx.fill();
    ctx.strokeStyle = '#111';
    ctx.lineWidth = 2;
    ctx.stroke();
    // Heading indicator.
    const facings = {
      north: [0, -1],
      east: [1, 0],
      south: [0, 1],
      west: [-1, 0],
    };
    const f = facings[d.facing] || [1, 0];
    ctx.beginPath();
    ctx.moveTo(cx, cy);
    ctx.lineTo(cx + f[0] * ts * 0.38, cy + f[1] * ts * 0.38);
    ctx.strokeStyle = '#222';
    ctx.lineWidth = 3;
    ctx.stroke();
  }

  function drawAll() {
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    for (let y = 0; y < GRID; y++) {
      for (let x = 0; x < GRID; x++) {
        drawTile(x, y, state.tiles[y][x]);
      }
    }
    drawDrone();
  }

  function applyDiff(diff) {
    if (!diff) return;
    if (typeof diff.tick === 'number') state.tick = diff.tick;
    if (typeof diff.score === 'number') state.score = diff.score;
    if (diff.drone) state.drone = Object.assign(state.drone, diff.drone);
    if (Array.isArray(diff.tiles)) {
      for (const t of diff.tiles) {
        if (t.x >= 0 && t.x < GRID && t.y >= 0 && t.y < GRID) {
          state.tiles[t.y][t.x] = { type: t.type, plant: t.plant || null };
        }
      }
    }
    const errEl = document.getElementById('errors');
    if (errEl) {
      errEl.textContent = Array.isArray(diff.errors)
        ? diff.errors.join(' | ')
        : '';
    }

    const hudTick = document.getElementById('hud-tick');
    const hudScore = document.getElementById('hud-score');
    const hudEnergy = document.getElementById('hud-energy');
    const hudCoins = document.getElementById('hud-coins');
    if (hudTick) hudTick.textContent = 'tick ' + state.tick;
    if (hudScore) hudScore.textContent = 'score ' + state.score;
    if (hudEnergy)
      hudEnergy.textContent = '⚡ ' + state.drone.energy + '/' + (state.drone.energyCap || 100);
    if (hudCoins) hudCoins.textContent = '🪙 ' + state.drone.coins;
    drawAll();
  }

  function reset(initial) {
    if (!initial) return;
    state.tick = 0;
    state.score = 0;
    state.drone = Object.assign(state.drone, initial.drone || {});
    if (Array.isArray(initial.tiles)) {
      for (let y = 0; y < GRID; y++) {
        for (let x = 0; x < GRID; x++) {
          state.tiles[y][x] = initial.tiles[y][x];
        }
      }
    }
    drawAll();
  }

  // Resize canvas to match its displayed size so pixel drawing stays crisp.
  function resizeCanvas() {
    const size = Math.min(window.innerWidth, window.innerHeight) - 24;
    canvas.width = size;
    canvas.height = size;
    drawAll();
  }
  window.addEventListener('resize', resizeCanvas);
  resizeCanvas();

  // Public API bound to `gardenlab.*` — Kotlin calls these via evaluateJavascript.
  window.gardenlab = {
    applyDiff: applyDiff,
    reset: reset,
  };
})();
