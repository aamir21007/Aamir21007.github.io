// Level generator for PARALLAX.  Run:  node tools/gen.js
// Builds a big pool of random structures, keeps only the ones the solver can
// clear, scores them by real difficulty, sorts them and writes 1000 levels
// (easiest first) to levels.js.
'use strict';
const path = require('path');
const fs = require('fs');
const PX = require('../engine.js');
const { DIRS, VIEWS, key: K } = PX;

function mulberry32(a) {
  return function () {
    a |= 0; a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

var FAIL={N:0,place:0,eval:0,g0:0,g1:0};
function generate(seed, P) {
  const R = mulberry32(seed);
  const ri = (a, b) => a + Math.floor(R() * (b - a + 1));
  const pick = (arr) => arr[Math.floor(R() * arr.length)];
  const occ = new Map();
  const reserved = new Set();
  const noTile = new Set(); // cells that must not become a tile (would create a stray illusion)
  const BX = P.bx, YLO = 0, YHI = P.yhi;
  const inB = (x, y, z) => Math.abs(x) <= BX && Math.abs(z) <= BX && y >= YLO && y <= YHI;
  let recent = [];
  const put = (x, y, z, t) => { occ.set(K(x, y, z), t); recent.push(K(x, y, z)); if (recent.length > 8) recent.shift(); };
  const free = (x, y, z) => inB(x, y, z) && !occ.has(K(x, y, z)) && !reserved.has(K(x, y, z));
  const emptyOk = (x, y, z) => inB(x, y, z) && !occ.has(K(x, y, z)); // may stay reserved: it only has to stay empty
  const near = (x, y, z) => {
    for (let dx = -1; dx <= 1; dx++) for (let dy = -1; dy <= 1; dy++) for (let dz = -1; dz <= 1; dz++) {
      const k = K(x + dx, y + dy, z + dz);
      if (occ.has(k) && !recent.includes(k)) return true;
    }
    return false;
  };
  const canTile = (x, y, z) => free(x, y, z) && !noTile.has(K(x, y, z)) && emptyOk(x, y + 1, z) && emptyOk(x, y + 2, z) && !near(x, y, z) && !near(x, y + 1, z);
  const columnFree = (x, y, z) => { for (let yy = y; yy >= 0; yy--) if (occ.has(K(x, yy, z))) return false; return true; };
  const reserveColumn = (x, y, z) => { for (let yy = y; yy >= 0; yy--) reserved.add(K(x, yy, z)); };
  const reserveRay = (x, y, z, v) => {
    const d = VIEWS[v]; const l = Math.hypot(d[0], d[1], d[2]);
    for (let t = 0.3; t < 9; t += 0.1) {
      reserved.add(K(Math.floor(x + 0.5 + d[0] / l * t), Math.floor(y + 1 + d[1] / l * t), Math.floor(z + 0.5 + d[2] / l * t)));
    }
  };

  // keep the rays from the ball's route to the camera empty, so later pieces can't block the view
  const reserveSeam = (A, hIdx, Bc, v) => {
    const d = VIEWS[v], l = Math.hypot(d[0], d[1], d[2]), hh = DIRS[hIdx], ww = DIRS[(hIdx + 1) & 3];
    for (const [T, sg] of [[A, 1], [Bc, -1]]) {
      for (let s = 0; s <= 0.48; s += 0.12) for (const lat of [-0.18, 0, 0.18]) for (const hg of [0.03, 0.23, 0.43]) {
        const px = T[0] + 0.5 + hh[0] * s * sg + ww[0] * lat, py = T[1] + 1 + hg, pz = T[2] + 0.5 + hh[2] * s * sg + ww[2] * lat;
        for (let t = 0.02; t < 10; t += 0.1) reserved.add(K(Math.floor(px + d[0] / l * t), Math.floor(py + d[1] / l * t), Math.floor(pz + d[2] / l * t)));
      }
    }
  };
  const KS = (v) => v === 0 ? [2, 3, 4] : [-3, -2, -1, 1, 2, 3];
  const reserveGap = (gx, gy, gz, exV) => {
    for (let v = 0; v < VIEWS.length; v++) {
      if (v === exV) continue;
      for (const k of KS(v)) {
        const d = VIEWS[v];
        noTile.add(K(gx + k * d[0], gy + k * d[1], gz + k * d[2]));
      }
    }
  };
  let pos = [0, ri(2, 5), 0];
  let h = ri(0, 3);
  const startH = h;
  put(pos[0], pos[1], pos[2], 1);
  const start = pos.slice();
  { const bd = DIRS[(h + 2) & 3]; const bk = [pos[0] + bd[0], pos[1], pos[2] + bd[2]];
    reserved.add(K(...bk)); reserved.add(K(bk[0], bk[1] + 1, bk[2])); reserveColumn(...bk); reserveGap(...bk, -1); }
  const pathTiles = [pos.slice()];
  let ramps = 0, turns = 0;
  let run = 1;

  function straight() {
    const d = DIRS[h];
    const c = [pos[0] + d[0], pos[1], pos[2] + d[2]];
    if (!canTile(c[0], c[1], c[2])) return false;
    put(c[0], c[1], c[2], 1); pos = c; run++; pathTiles.push(c.slice());
    return true;
  }
  function turn() {
    if (run < 2) return false;
    const a = (h + 1) & 3, b = (h + 3) & 3;
    const toC = (i) => -(DIRS[i][0] * pos[0] + DIRS[i][2] * pos[2]);
    const better = toC(a) >= toC(b) ? a : b, worse = better === a ? b : a;
    const nh = R() < 0.8 ? better : worse;
    const d = DIRS[h], nd = DIRS[nh];
    const f = [pos[0] + d[0], pos[1], pos[2] + d[2]];
    if (!emptyOk(f[0], f[1], f[2]) || !emptyOk(f[0], f[1] + 1, f[2]) || !columnFree(f[0], f[1], f[2])) return false;
    const c = [pos[0] + nd[0], pos[1], pos[2] + nd[2]];
    if (!canTile(c[0], c[1], c[2])) return false;
    reserved.add(K(f[0], f[1], f[2])); reserved.add(K(f[0], f[1] + 1, f[2]));
    reserveColumn(f[0], f[1], f[2]);
    put(c[0], c[1], c[2], 1); pos = c; h = nh; run = 2; turns++; pathTiles.push(c.slice());
    return true;
  }
  function rampUp() {
    const d = DIRS[h];
    const [x, y, z] = pos;
    const S = [x + d[0], y, z + d[2]], Rp = [x + d[0], y + 1, z + d[2]];
    const U = [x + 2 * d[0], y + 1, z + 2 * d[2]], S2 = [x + 2 * d[0], y, z + 2 * d[2]];
    if (y + 3 > YHI) return false;
    if (!free(...S) || !free(...Rp) || !emptyOk(Rp[0], Rp[1] + 1, Rp[2]) || !free(...S2)) return false;
    if (near(...Rp) || !canTile(...U)) return false;
    put(...S, 1); put(...Rp, 2 + h); put(...S2, 1); put(...U, 1);
    pos = U; run = 1; ramps++; pathTiles.push(U.slice());
    return true;
  }
  function rampDown() {
    const d = DIRS[h];
    const [x, y, z] = pos;
    if (y < 2) return false;
    const Rp = [x + d[0], y, z + d[2]], S = [x + d[0], y - 1, z + d[2]], L = [x + 2 * d[0], y - 1, z + 2 * d[2]];
    if (!free(...Rp) || !emptyOk(Rp[0], y + 1, Rp[2]) || !free(...S) || near(...Rp)) return false;
    if (!canTile(...L)) return false;
    put(...S, 1); put(...Rp, 2 + ((h + 2) & 3)); put(...L, 1);
    pos = L; run = 1; ramps++; pathTiles.push(L.slice());
    return true;
  }
  function grow(n, forceFirstStraight) {
    let made = 0;
    for (let i = 0; i < n; i++) {
      let ok = false;
      if (!(forceFirstStraight && i === 0)) {
        const dh = DIRS[h];
        const far = Math.abs(pos[0] + 2 * dh[0]) > BX - 1 || Math.abs(pos[2] + 2 * dh[2]) > BX - 1;
        const r = far ? 0 : R();
        if (r < P.turnProb) ok = turn();
        else if (r < P.turnProb + P.rampProb) ok = (R() < 0.55 ? rampUp() : rampDown()) || false;
      }
      if (!ok) ok = straight();
      if (!ok) break;
      made++;
    }
    return made;
  }

  let made = grow(ri(P.seg[0], P.seg[1]), false);
  if (made < 1) { FAIL.g0++; return null; }
  const linkViews = [];
  let prevView = -1;
  for (let l = 0; l < P.links; l++) {
    const frontOk = () => { const d = DIRS[h]; const N = [pos[0] + d[0], pos[1], pos[2] + d[2]]; return emptyOk(...N) && emptyOk(N[0], N[1] + 1, N[2]) && columnFree(...N); };
    for (let t = 0; t < 4 && !frontOk(); t++) { run = 2; if (!turn()) straight(); }
    if (!frontOk()) { FAIL.N++; return null; }
    const d = DIRS[h];
    const N = [pos[0] + d[0], pos[1], pos[2] + d[2]];
    let placed = false;
    const cands = [];
    for (let tries = 0; tries < 40; tries++) {
      let v = pick(P.views);
      if (v === prevView && R() < 0.9) continue;
      const kk = v === 0 ? pick([2, 3, 4]) : pick([-3, -2, -1, 1, 2, 3]);
      const V = VIEWS[v];
      const Bc = [N[0] + kk * V[0], N[1] + kk * V[1], N[2] + kk * V[2]];
      cands.push([Math.hypot(Bc[0], Bc[2]) + R() * 4, v, kk]);
    }
    cands.sort((a, b) => a[0] - b[0]);
    for (let ci = 0; ci < cands.length && !placed; ci++) {
      const v = cands[ci][1], kk = cands[ci][2];
      const V = VIEWS[v];
      const Bc = [N[0] + kk * V[0], N[1] + kk * V[1], N[2] + kk * V[2]];
      const savedRecent = recent; recent = [];
      if (!canTile(...Bc)) { recent = savedRecent; continue; }
      // the continuation after B must also be possible
      const nb = [Bc[0] + d[0], Bc[1], Bc[2] + d[2]];
      if (!canTile(...nb)) { recent = savedRecent; continue; }
      // the crossing must look clean on screen: no wall in front of the ball's route
      {
        const cells = [];
        for (const [kk2, t2] of occ) cells.push([(kk2 & 127) - 64, ((kk2 >> 7) & 127) - 64, ((kk2 >> 14) & 127) - 64, t2]);
        cells.push([Bc[0], Bc[1], Bc[2], 1], [nb[0], nb[1], nb[2], 1]);
        const TW = new PX.World(cells);
        if (!TW.seamClear(pos[0], pos[1], pos[2], h, Bc[0], Bc[1], Bc[2], v)) { recent = savedRecent; continue; }
      }
      reserveSeam(pos, h, Bc, v);
      reserved.add(K(...N)); reserved.add(K(N[0], N[1] + 1, N[2])); reserveColumn(...N);
      reserveRay(Bc[0], Bc[1], Bc[2], v);
      reserveRay(N[0], N[1], N[2], v);
      reserveGap(...N, v);
      const NB = [Bc[0] - d[0], Bc[1], Bc[2] - d[2]];
      reserved.add(K(...NB)); reserved.add(K(NB[0], NB[1] + 1, NB[2]));
      reserveGap(...NB, v);
      put(...Bc, 1); pos = Bc; run = 1; pathTiles.push(Bc.slice());
      linkViews.push(v); prevView = v; placed = true;
    }
    if (!placed) { FAIL.place++; return null; }
    made = grow(ri(P.seg[0], P.seg[1]), true);
    if (made < 1) { FAIL.g1++; return null; }
  }
  const goal = pos.slice();
  // the goal must be a dead end: reserve the cell in front so decoys don't extend it
  const gd = DIRS[h];
  reserved.add(K(goal[0] + gd[0], goal[1], goal[2] + gd[2]));
  reserved.add(K(goal[0], goal[1] + 1, goal[2])); reserved.add(K(goal[0], goal[1] + 2, goal[2]));

  function buildWorld() {
    const cells = [];
    for (const [k, t] of occ) {
      cells.push([(k & 127) - 64, ((k >> 7) & 127) - 64, ((k >> 14) & 127) - 64, t]);
    }
    return new PX.World(cells);
  }
  function evaluate() {
    const W = buildWorld();
    const si = W.tileIndex(...start), gi = W.tileIndex(...goal);
    if (si < 0 || gi < 0) return null;
    const sol = W.solve(si * 4 + startH, gi);
    if (!sol) return null;
    return { W, sol };
  }
  let ev = evaluate();
  if (!ev) { FAIL.eval++; return null; }
  const baseCost = ev.sol.cost;

  // ---- decoys and supports ----
  let decoys = 0, pillars = 0;
  const tryFeature = (fn) => {
    const snapO = new Map(occ), snapR = new Set(reserved), snapN = new Set(noTile);
    const ok = fn();
    if (!ok) { occ.clear(); for (const [a, b] of snapO) occ.set(a, b); reserved.clear(); for (const a of snapR) reserved.add(a); noTile.clear(); for (const a of snapN) noTile.add(a); return false; }
    const e2 = evaluate();
    if (!e2 || e2.sol.cost < baseCost) {
      occ.clear(); for (const [a, b] of snapO) occ.set(a, b); reserved.clear(); for (const a of snapR) reserved.add(a); noTile.clear(); for (const a of snapN) noTile.add(a); return false;
    }
    ev = e2; return true;
  };
  for (let i = 0; i < P.decoys * 4 && decoys < P.decoys; i++) {
    const kind = R();
    const ok = tryFeature(() => {
      if (kind < 0.5) {
        // side branch from a path tile
        const T = pick(pathTiles.slice(1, -1).length ? pathTiles.slice(1, -1) : pathTiles);
        const dd = ri(0, 3), d = DIRS[dd];
        recent = [K(...T)];
        let c = T.slice(), n = ri(1, 3), m = 0;
        for (let j = 0; j < n; j++) {
          const nc = [c[0] + d[0], c[1], c[2] + d[2]];
          if (!canTile(...nc)) break;
          put(...nc, 1); c = nc; m++;
        }
        return m > 0;
      } else {
        // floating beam somewhere nearby
        recent = [];
        const c0 = [ri(-BX + 1, BX - 1), ri(1, YHI - 3), ri(-BX + 1, BX - 1)];
        const dd = ri(0, 3), d = DIRS[dd];
        let n = ri(2, 4), m = 0, c = c0;
        if (!canTile(...c)) return false;
        put(...c, 1); m++;
        for (let j = 1; j < n; j++) {
          const nc = [c[0] + d[0], c[1], c[2] + d[2]];
          if (!canTile(...nc)) break;
          put(...nc, 1); c = nc; m++;
        }
        return m >= 2;
      }
    });
    if (ok) decoys++;
  }
  for (let i = 0; i < P.pillars * 3 && pillars < P.pillars; i++) {
    const ok = tryFeature(() => {
      const T = R() < 0.7 ? pick(pathTiles) : (() => { const ks = [...occ.keys()].filter(k => occ.get(k) === 1); const k = pick(ks); return [(k & 127) - 64, ((k >> 7) & 127) - 64, ((k >> 14) & 127) - 64]; })();
      if (occ.has(K(T[0], T[1] - 1, T[2]))) return false;
      let n = 0;
      for (let y = T[1] - 1; y >= 0; y--) {
        const k = K(T[0], y, T[2]);
        if (occ.has(k)) break;
        if (reserved.has(k)) return false;
        occ.set(k, 1); n++;
      }
      return n > 0;
    });
    if (ok) pillars++;
  }

  const W = ev.W, sol = ev.sol;
  const tiles = W.tiles().length;
  const score = sol.cost * 1000 + sol.distinctViews * 18 + ramps * 6 + decoys * 7 + turns * 3 + tiles * 0.4 + Math.min(sol.reach, 200) * 0.1;
  // normalise coordinates
  let mx = 1e9, my = 1e9, mz = 1e9, Mx = -1e9, My = -1e9, Mz = -1e9;
  for (const c of W.cells) { mx = Math.min(mx, c[0]); my = Math.min(my, c[1]); mz = Math.min(mz, c[2]); Mx = Math.max(Mx, c[0]); My = Math.max(My, c[1]); Mz = Math.max(Mz, c[2]); }
  if (Mx - mx > 34 || My - my > 34 || Mz - mz > 34) return null;
  const cells = W.cells.map(c => [c[0] - mx, c[1] - my, c[2] - mz, c[3]]);
  cells.sort((a, b) => a[1] - b[1] || a[0] - b[0] || a[2] - b[2]);
  const L = {
    start: [start[0] - mx, start[1] - my, start[2] - mz, startH],
    goal: [goal[0] - mx, goal[1] - my, goal[2] - mz],
    cells
  };
  return { level: L, score, cost: sol.cost, rolls: sol.rolls, views: sol.distinctViews, ramps, decoys, tiles, links: P.links };
}

function paramsFor(links, R) {
  return {
    links,
    seg: links <= 2 ? [2, 4] : links <= 5 ? [2, 3] : [1, 3],
    turnProb: 0.16 + 0.02 * links,
    rampProb: links === 0 ? 0.1 : 0.14 + 0.015 * links,
    decoys: links === 0 ? 0 : Math.round(links * 1.2 + R() * 2),
    pillars: 2 + Math.floor(R() * 4),
    views: links <= 1 ? [0, 1, 2, 3, 4] : [0, 1, 2, 3, 4, 5, 6, 7, 8],
    bx: links <= 3 ? 6 : 7,
    yhi: links <= 3 ? 10 : 12
  };
}

function main() {
  const want = { 0: 4, 1: 40, 2: 80, 3: 110, 4: 130, 5: 140, 6: 140, 7: 130, 8: 110, 9: 80, 10: 36 };
  const pool = [];
  const seen = new Set();
  const master = mulberry32(20261213);
  let seed = 1000;
  for (const L of Object.keys(want).map(Number)) {
    const target = Math.ceil(want[L] * 1.35);
    let got = 0, attempts = 0;
    while (got < target && attempts < target * 4000) {
      attempts++;
      seed++;
      const P = paramsFor(L, master);
      const g = generate(seed, P);
      if (!g) continue;
      if (L > 0 && g.cost < 2 * L) continue; // every illusion must actually be needed
      const enc = PX.encodeLevel(g.level);
      if (seen.has(enc)) continue;
      seen.add(enc);
      g.enc = enc;
      pool.push(g); got++;
    }
    process.stderr.write(`links ${L}: ${got}/${target} (attempts ${attempts})\n`);
  }
  pool.sort((a, b) => a.score - b.score);
  // keep 1000, spread evenly over the sorted pool
  const out = [];
  const M = pool.length;
  for (let i = 0; i < 1000; i++) out.push(pool[Math.round(i * (M - 1) / 999)]);
  // the very first level: the simplest no-illusion one
  const stats = out.map(g => g.cost);
  process.stderr.write(`pool ${M}; cost lvl1=${stats[0]} lvl100=${stats[99]} lvl500=${stats[499]} lvl1000=${stats[999]}\n`);
  const js = '/* 1000 generated, solver-verified levels, easiest first. */\nvar PX_LEVELS=' +
    JSON.stringify(out.map(g => g.enc)) + ';\nvar PX_LEVEL_INFO=' +
    JSON.stringify(out.map(g => [g.cost, g.rolls, g.views])) + ';\n';
  fs.writeFileSync(path.join(__dirname, '..', 'levels.js'), js);
  process.stderr.write(`wrote levels.js (${js.length} bytes)\n`);
}

if (require.main === module) main();
module.exports = { generate, paramsFor, FAIL };
