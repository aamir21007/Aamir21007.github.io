// Level generator for PARALLAX.
//
//   node tools/gen.js pool <firstBlock> <lastBlock> <out.json> [perBlock]
//   node tools/gen.js select <pool.json> [more pools...]
//
// A level is built as one route from the start to the pin: straight runs,
// turns and ramps, joined by "links" (an illusion seen from a magic view, a
// turning platform, a button that opens a gate or raises a bridge, a drop).
// Decoys, wrong alignments, gems and supports are added around it. Every
// candidate is checked by the solver, scored by how hard it really is, and
// the final 1000 are chosen so that every level scores higher than the one
// before it and looks different from its neighbour.
'use strict';
const path = require('path');
const fs = require('fs');
const PX = require('../engine.js');
const { DIRS, VIEWS, VIEW_K, VIEW_FAMILY, SHAPES, NV, key: K, unkey: UNK } = PX;

function mulberry32(a) {
  return function () {
    a |= 0; a = (a + 0x6D2B79F5) | 0;
    let t = Math.imul(a ^ (a >>> 15), 1 | a);
    t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
  };
}

// Structure styles, so neighbouring levels look different.
const STYLES = {
  plain: { bx: 6, yhi: 9, turn: 0.20, ramp: 0.16, seg: [2, 4], near: 1 },
  flat: { bx: 7, yhi: 5, turn: 0.26, ramp: 0.05, seg: [2, 4], near: 1 },
  tower: { bx: 4, yhi: 15, turn: 0.24, ramp: 0.36, seg: [1, 3], near: 1 },
  zigzag: { bx: 7, yhi: 8, turn: 0.46, ramp: 0.10, seg: [2, 3], near: 1 },
  stairs: { bx: 6, yhi: 13, turn: 0.14, ramp: 0.46, seg: [1, 3], near: 1 },
  long: { bx: 7, yhi: 8, turn: 0.08, ramp: 0.12, seg: [3, 5], near: 1 },
  islands: { bx: 7, yhi: 10, turn: 0.20, ramp: 0.15, seg: [1, 3], near: 0.3 },
  dense: { bx: 5, yhi: 8, turn: 0.25, ramp: 0.18, seg: [1, 3], near: 1 }
};
const STYLE_NAMES = Object.keys(STYLES);

const REACH = { I3: 1, L: 1, T: 1, I5: 2 };
const ARMDIR = (ax, az) => ax > 0 ? 0 : az > 0 ? 1 : ax < 0 ? 2 : 3;
// directions of the ports a platform connects in orientation a
function portDirs(shape, a) {
  const s = new Set(), r = REACH[shape];
  for (const arm of SHAPES[shape]) if (Math.abs(arm[0]) + Math.abs(arm[1]) === r) s.add((ARMDIR(arm[0], arm[1]) + a) & 3);
  return s;
}
// where the ball leaves a platform it entered from port eIn (it goes straight, else right, else left)
function through(ds, eIn) {
  if (!ds.has(eIn)) return -1;
  const hh = (eIn + 2) & 3;
  if (ds.has(hh)) return hh;
  if (ds.has((hh + 1) & 3)) return (hh + 1) & 3;
  if (ds.has((hh + 3) & 3)) return (hh + 3) & 3;
  return -1;
}
const sameSet = (a, b) => a.size === b.size && [...a].every(x => b.has(x));

const FAIL = {};
const fail = (w) => { FAIL[w] = (FAIL[w] || 0) + 1; return null; };

function generate(seed, spec) {
  const R = mulberry32(seed);
  const ri = (a, b) => a + Math.floor(R() * (b - a + 1));
  const pick = (arr) => arr[Math.floor(R() * arr.length)];
  const ST = STYLES[spec.style];
  const nL = spec.links.length;
  const BX = Math.min(8, Math.max(ST.bx, 3 + Math.ceil(nL * 0.6)));
  const YHI = Math.min(18, Math.max(ST.yhi, 6 + Math.ceil(nL * 0.4)));
  const inB = (x, y, z) => Math.abs(x) <= BX && Math.abs(z) <= BX && y >= 0 && y <= YHI;

  let S = {
    occ: new Map(), dyn: new Map(), reserved: new Set(), rays: new Set(), noTile: new Set(),
    rotors: [], groups: [], switches: [], path: [], pos: null, h: 0, run: 1, recent: [],
    gaps: [], decoyTiles: [], cnt: { ramps: 0, turns: 0, ill: 0, rot: 0, gate: 0, bridge: 0, ride: 0, drop: 0 }, cost: 0
  };
  const cloneS = (x) => ({
    occ: new Map(x.occ), dyn: new Map(x.dyn), reserved: new Set(x.reserved), rays: new Set(x.rays), noTile: new Set(x.noTile),
    rotors: x.rotors.map(r => Object.assign({}, r)),
    groups: x.groups.map(g => ({ bridge: g.bridge.slice(), gate: g.gate.slice(), kind: g.kind })),
    switches: x.switches.map(w => Object.assign({}, w)), path: x.path.slice(), pos: x.pos.slice(), h: x.h, run: x.run,
    recent: x.recent.slice(), gaps: x.gaps.slice(), decoyTiles: x.decoyTiles.slice(), cnt: Object.assign({}, x.cnt), cost: x.cost
  });

  const isOcc = (k) => S.occ.has(k) || S.dyn.has(k);
  const free = (x, y, z) => inB(x, y, z) && !isOcc(K(x, y, z)) && !S.reserved.has(K(x, y, z));
  const emptyOk = (x, y, z) => inB(x, y, z) && !isOcc(K(x, y, z)); // may be reserved: it only has to stay empty
  const near = (x, y, z, allow) => {
    for (let dx = -1; dx <= 1; dx++) for (let dy = -1; dy <= 1; dy++) for (let dz = -1; dz <= 1; dz++) {
      const k = K(x + dx, y + dy, z + dz);
      if (isOcc(k) && !S.recent.includes(k) && !(allow && allow.has(k))) return true;
    }
    return false;
  };
  const canTile = (x, y, z, allow) => free(x, y, z) && !S.noTile.has(K(x, y, z)) && emptyOk(x, y + 1, z) && emptyOk(x, y + 2, z) &&
    !near(x, y, z, allow) && !near(x, y + 1, z, allow);
  const touch = (k) => { S.recent.push(k); if (S.recent.length > 8) S.recent.shift(); };
  const put = (x, y, z, t) => { const k = K(x, y, z); S.occ.set(k, t); touch(k); };
  const putDyn = (x, y, z, tag) => { const k = K(x, y, z); S.dyn.set(k, tag); touch(k); };
  const columnFree = (x, y, z) => { for (let yy = y; yy >= 0; yy--) if (isOcc(K(x, yy, z))) return false; return true; };
  const reserveColumn = (x, y, z) => { for (let yy = y; yy >= 0; yy--) S.reserved.add(K(x, yy, z)); };
  const resRay = (k) => { S.reserved.add(k); S.rays.add(k); };
  const reserveRay = (x, y, z, v) => {
    const d = VIEWS[v], l = Math.hypot(d[0], d[1], d[2]);
    for (let t = 0.3; t < 10; t += 0.1) resRay(K(Math.floor(x + 0.5 + d[0] / l * t), Math.floor(y + 1 + d[1] / l * t), Math.floor(z + 0.5 + d[2] / l * t)));
  };
  // keep the rays from the ball's route to the camera empty, so nothing built later can hide the crossing
  const reserveSeam = (A, hIdx, Bc, v) => {
    const d = VIEWS[v], l = Math.hypot(d[0], d[1], d[2]), hh = DIRS[hIdx], ww = DIRS[(hIdx + 1) & 3];
    for (const [T, sg] of [[A, 1], [Bc, -1]]) {
      for (let s = 0; s <= 0.48; s += 0.12) for (const lat of [-0.18, 0, 0.18]) for (const hg of [0.03, 0.23, 0.43]) {
        const px = T[0] + 0.5 + hh[0] * s * sg + ww[0] * lat, py = T[1] + 1 + hg, pz = T[2] + 0.5 + hh[2] * s * sg + ww[2] * lat;
        for (let t = 0.02; t < 11; t += 0.1) resRay(K(Math.floor(px + d[0] / l * t), Math.floor(py + d[1] / l * t), Math.floor(pz + d[2] / l * t)));
      }
    }
  };
  // no tile may appear where some magic view would join this gap to it (except view exV, which is meant to)
  const reserveGap = (gx, gy, gz, exV, exK) => {
    for (let v = 0; v < NV; v++) {
      for (const k of VIEW_K[v]) {
        if (v === exV && k === exK) continue;
        const d = VIEWS[v];
        S.noTile.add(K(gx + k * d[0], gy + k * d[1], gz + k * d[2]));
      }
    }
  };
  const tempWorld = (extra, skip) => {
    const cells = [];
    for (const [k, t] of S.occ) { const p = UNK(k); cells.push([p[0], p[1], p[2], t]); }
    for (const [k] of S.dyn) { if (skip && skip.has(k)) continue; const p = UNK(k); cells.push([p[0], p[1], p[2], 1]); }
    for (const c of extra) cells.push([c[0], c[1], c[2], 1]);
    return new PX.World(cells);
  };

  // ---------------------------------------------------------------- the route
  const start = [0, ri(2, Math.min(5, YHI - 3)), 0];
  const startH = ri(0, 3);
  S.pos = start.slice(); S.h = startH;
  put(start[0], start[1], start[2], 1);
  {
    const bd = DIRS[(startH + 2) & 3], bk = [start[0] + bd[0], start[1], start[2] + bd[2]];
    S.reserved.add(K(...bk)); S.reserved.add(K(bk[0], bk[1] + 1, bk[2])); reserveColumn(...bk); reserveGap(...bk, -1);
  }
  S.path.push(start.slice());

  function straight() {
    const d = DIRS[S.h], p = S.pos;
    const c = [p[0] + d[0], p[1], p[2] + d[2]];
    if (!canTile(...c)) return false;
    put(...c, 1); S.pos = c; S.run++; S.path.push(c.slice());
    return true;
  }
  function turn() {
    if (S.run < 2) return false;
    const p = S.pos, h = S.h;
    const a = (h + 1) & 3, b = (h + 3) & 3;
    const toC = (i) => -(DIRS[i][0] * p[0] + DIRS[i][2] * p[2]);
    const better = toC(a) >= toC(b) ? a : b, worse = better === a ? b : a;
    const nh = R() < 0.8 ? better : worse;
    const d = DIRS[h], nd = DIRS[nh];
    const f = [p[0] + d[0], p[1], p[2] + d[2]];
    if (!emptyOk(...f) || !emptyOk(f[0], f[1] + 1, f[2]) || !columnFree(...f)) return false;
    const c = [p[0] + nd[0], p[1], p[2] + nd[2]];
    if (!canTile(...c)) return false;
    S.reserved.add(K(...f)); S.reserved.add(K(f[0], f[1] + 1, f[2]));
    reserveColumn(...f);
    put(...c, 1); S.pos = c; S.h = nh; S.run = 2; S.cnt.turns++; S.path.push(c.slice());
    return true;
  }
  function rampUp() {
    const d = DIRS[S.h], [x, y, z] = S.pos, h = S.h;
    const Sp = [x + d[0], y, z + d[2]], Rp = [x + d[0], y + 1, z + d[2]];
    const U = [x + 2 * d[0], y + 1, z + 2 * d[2]], S2 = [x + 2 * d[0], y, z + 2 * d[2]];
    if (y + 3 > YHI) return false;
    if (!free(...Sp) || !free(...Rp) || !emptyOk(Rp[0], Rp[1] + 1, Rp[2]) || !free(...S2)) return false;
    if (near(...Rp) || !canTile(...U)) return false;
    put(...Sp, 1); put(...Rp, 2 + h); put(...S2, 1); put(...U, 1);
    S.pos = U; S.run = 1; S.cnt.ramps++; S.path.push(U.slice());
    return true;
  }
  function rampDown() {
    const d = DIRS[S.h], [x, y, z] = S.pos, h = S.h;
    if (y < 2) return false;
    const Rp = [x + d[0], y, z + d[2]], Sp = [x + d[0], y - 1, z + d[2]], L = [x + 2 * d[0], y - 1, z + 2 * d[2]];
    if (!free(...Rp) || !emptyOk(Rp[0], y + 1, Rp[2]) || !free(...Sp) || near(...Rp)) return false;
    if (!canTile(...L)) return false;
    put(...Sp, 1); put(...Rp, 2 + ((h + 2) & 3)); put(...L, 1);
    S.pos = L; S.run = 1; S.cnt.ramps++; S.path.push(L.slice());
    return true;
  }
  function grow(n, forceFirstStraight, rampBias) {
    let made = 0;
    for (let i = 0; i < n; i++) {
      let ok = false;
      if (!(forceFirstStraight && i === 0)) {
        const dh = DIRS[S.h];
        const far = Math.abs(S.pos[0] + 2 * dh[0]) > BX - 1 || Math.abs(S.pos[2] + 2 * dh[2]) > BX - 1;
        const r = far ? 0 : R();
        const rp = rampBias ? 0.6 : ST.ramp;
        if (r < ST.turn) ok = turn();
        else if (r < ST.turn + rp) ok = (R() < 0.55 ? rampUp() : rampDown()) || false;
      }
      if (!ok) ok = straight();
      if (!ok) break;
      made++;
    }
    return made;
  }
  const frontCell = () => { const d = DIRS[S.h]; return [S.pos[0] + d[0], S.pos[1], S.pos[2] + d[2]]; };
  const frontOk = () => { const N = frontCell(); return emptyOk(...N) && emptyOk(N[0], N[1] + 1, N[2]) && columnFree(...N); };
  function prepFront() {
    for (let t = 0; t < 4 && !frontOk(); t++) { S.run = 2; if (!turn()) straight(); }
    return frontOk();
  }

  // ---- link: illusion. Seen from magic view v, the gap in front of us lines up with tile B.
  function crossingOk(A, h, B, v, k, extra, skip) {
    const d = DIRS[h];
    const N = [A[0] + d[0], A[1], A[2] + d[2]];
    const TW = tempWorld(extra, skip);
    if (!TW.isTile(...B) || !TW.visible(...B, v) || !TW.visible(...A, v)) return false;
    if (!TW.seamClear(A[0], A[1], A[2], h, B[0], B[1], B[2], v)) return false;
    // no other tile on the same line of sight would take the ball instead
    const V = VIEWS[v];
    for (const k2 of VIEW_K[v]) {
      if (k2 === k) continue;
      if (TW.get(N[0] + k2 * V[0], N[1] + k2 * V[1], N[2] + k2 * V[2]) !== 0 && TW.isTile(N[0] + k2 * V[0], N[1] + k2 * V[1], N[2] + k2 * V[2])) return false;
    }
    return true;
  }
  function reserveCrossing(A, h, B, v, k) {
    const d = DIRS[h];
    const N = [A[0] + d[0], A[1], A[2] + d[2]];
    reserveSeam(A, h, B, v);
    S.reserved.add(K(...N)); S.reserved.add(K(N[0], N[1] + 1, N[2])); reserveColumn(...N);
    reserveRay(B[0], B[1], B[2], v); reserveRay(N[0], N[1], N[2], v);
    reserveGap(...N, v, k);
    const NB = [B[0] - d[0], B[1], B[2] - d[2]];
    S.reserved.add(K(...NB)); S.reserved.add(K(NB[0], NB[1] + 1, NB[2]));
    reserveGap(...NB, v, -k);
    S.gaps.push({ A: A.slice(), h, N, v });
  }
  function illusionCands(N, views, avoid) {
    const cands = [];
    for (const v of views) for (const k of VIEW_K[v]) {
      const V = VIEWS[v];
      const B = [N[0] + k * V[0], N[1] + k * V[1], N[2] + k * V[2]];
      let w = Math.hypot(B[0], B[2]) * ST.near + R() * 5 + Math.abs(B[1] - N[1]) * 0.3;
      if (avoid.includes(v)) w += 60;
      cands.push([w, v, k, B]);
    }
    cands.sort((a, b) => a[0] - b[0]);
    return cands.slice(0, 40);
  }
  function linkIll(avoid) {
    if (!prepFront()) return fail('ill.front');
    const h = S.h, d = DIRS[h], A = S.pos.slice();
    const N = frontCell();
    for (const [, v, k, B] of illusionCands(N, spec.views, avoid)) {
      const saved = S.recent; S.recent = [];
      const nb = [B[0] + d[0], B[1], B[2] + d[2]];
      if (!canTile(...B) || !canTile(...nb)) { S.recent = saved; continue; }
      if (!crossingOk(A, h, B, v, k, [B, nb])) { S.recent = saved; continue; }
      reserveCrossing(A, h, B, v, k);
      put(...B, 1); S.pos = B; S.run = 1; S.path.push(B.slice());
      S.cnt.ill++;
      return { v };
    }
    return fail('ill.place');
  }

  // ---- link: turning platform. kind 'bridge': tap it into place, then roll across.
  // kind 'ride': the ball must stop on it and ride it round to the exit.
  function linkRot(kind) {
    if (!prepFront()) return fail('rot.front');
    const h = S.h, d = DIRS[h], P = S.pos.slice();
    const eIn = (h + 2) & 3;
    let shapes = spec.shapes;
    if (kind === 'ride') shapes = shapes.filter(s => s !== 'T');
    const shape = pick(shapes);
    const reach = REACH[shape], arms = SHAPES[shape], rad = PX.rotorRadius(arms);
    const C = [P[0] + (reach + 1) * d[0], P[1], P[2] + (reach + 1) * d[2]];
    const opts = [];
    for (let a0 = 0; a0 < 4; a0++) {
      const d0 = portDirs(shape, a0);
      if (kind === 'bridge') {
        for (let t = 1; t <= 3; t++) {
          const dt = portDirs(shape, (a0 + t) & 3);
          const f = through(dt, eIn);
          if (f < 0) continue;
          let tmin = t;
          for (let t2 = 1; t2 < t; t2++) if (sameSet(portDirs(shape, (a0 + t2) & 3), dt)) { tmin = t2; break; }
          if (tmin !== t || through(d0, eIn) === f) continue;
          if (t < spec.taps[0] || t > spec.taps[1]) continue;
          opts.push({ a0, f, t });
        }
      } else {
        if (!d0.has(eIn)) continue;
        for (let f = 0; f < 4; f++) {
          if (f === eIn) continue;
          let direct = false;
          for (let a = 0; a < 4; a++) if (through(portDirs(shape, a), eIn) === f) direct = true;
          if (!direct) opts.push({ a0, f, t: 1 });
        }
      }
    }
    if (!opts.length) return fail('rot.opts');
    const o = pick(opts);
    // footprint: every cell the platform sweeps through, plus the space above (where the ball rides)
    const foot = [];
    for (let i = -reach - 1; i <= reach + 1; i++) for (let j = -reach - 1; j <= reach + 1; j++) {
      const nx = Math.max(0, Math.abs(i) - 0.5), nz = Math.max(0, Math.abs(j) - 0.5);
      if (nx * nx + nz * nz < rad * rad) foot.push([i, j]);
    }
    const rotSet = new Set();
    for (let a = 0; a < 4; a++) for (const arm of arms) { const q = PX.rot90(arm[0], arm[1], a); rotSet.add(q[0] + ',' + q[1]); }
    for (const [i, j] of foot) {
      const x = C[0] + i, z = C[2] + j;
      if (rotSet.has(i + ',' + j) ? !free(x, C[1], z) : !emptyOk(x, C[1], z)) return fail('rot.foot');
      if (!emptyOk(x, C[1] + 1, z) || !emptyOk(x, C[1] + 2, z)) return fail('rot.foot2');
      for (let yy = C[1] - 1; yy >= 0; yy--) if (isOcc(K(x, yy, z))) return fail('rot.col');
    }
    const ports = [0, 1, 2, 3].map(e => [C[0] + (reach + 1) * DIRS[e][0], C[1], C[2] + (reach + 1) * DIRS[e][2]]);
    const Q = ports[o.f];
    for (let e = 0; e < 4; e++) {
      if (e === eIn || e === o.f) continue;
      const pp = ports[e];
      if (!emptyOk(...pp) || !emptyOk(pp[0], pp[1] + 1, pp[2]) || !columnFree(...pp)) return fail('rot.port');
    }
    if (!canTile(...Q)) return fail('rot.Q');
    // build it
    S.rotors.push({ pivot: C.slice(), shape, a0: o.a0, kind });
    for (const [i, j] of foot) {
      const x = C[0] + i, z = C[2] + j;
      if (rotSet.has(i + ',' + j)) putDyn(x, C[1], z, 'rot'); else S.reserved.add(K(x, C[1], z));
      S.reserved.add(K(x, C[1] + 1, z)); S.reserved.add(K(x, C[1] + 2, z));
      reserveColumn(x, C[1] - 1, z);
    }
    for (let e = 0; e < 4; e++) {
      const tip = [C[0] + reach * DIRS[e][0], C[1], C[2] + reach * DIRS[e][2]];
      reserveGap(...tip, -1);
      if (e === eIn || e === o.f) continue;
      const pp = ports[e];
      S.reserved.add(K(...pp)); S.reserved.add(K(pp[0], pp[1] + 1, pp[2])); reserveColumn(...pp); reserveGap(...pp, -1);
    }
    S.recent = [];
    put(...Q, 1); S.pos = Q.slice(); S.h = o.f; S.run = 1; S.path.push(Q.slice());
    S.cnt.rot++; if (kind === 'ride') S.cnt.ride++;
    return { kind };
  }

  // ---- link: gate + button. A gate blocks the way on; the ball turns into a side
  // branch, presses the button at its end, and the gate opens.
  function linkGate() {
    const h = S.h, d = DIRS[h], J = S.pos.slice();
    const G1 = [J[0] + d[0], J[1], J[2] + d[2]];
    const gateC = [G1[0], G1[1] + 1, G1[2]];
    if (!canTile(...G1) || S.rays.has(K(...gateC)) || !free(...gateC)) return fail('gate.G1');
    const right = (h + 1) & 3, left = (h + 3) & 3;
    const b = R() < 0.5 ? right : left, nb = b === right ? left : right;
    const Sd = [J[0] + DIRS[nb][0], J[1], J[2] + DIRS[nb][2]];
    if (!emptyOk(...Sd) || !emptyOk(Sd[0], Sd[1] + 1, Sd[2])) return fail('gate.side');
    put(...G1, 1); putDyn(...gateC, 'gate');
    const m = ri(1, 3);
    const branch = [];
    for (let i = 1; i <= m; i++) {
      const c = [J[0] + i * DIRS[b][0], J[1], J[2] + i * DIRS[b][2]];
      if (!canTile(...c)) return fail('gate.branch');
      put(...c, 1); branch.push(c);
    }
    const E = [J[0] + (m + 1) * DIRS[b][0], J[1], J[2] + (m + 1) * DIRS[b][2]];
    if (!emptyOk(...E) || !emptyOk(E[0], E[1] + 1, E[2]) || !columnFree(...E)) return fail('gate.end');
    S.reserved.add(K(...E)); S.reserved.add(K(E[0], E[1] + 1, E[2])); reserveColumn(...E); reserveGap(...E, -1);
    S.reserved.add(K(...Sd)); S.reserved.add(K(Sd[0], Sd[1] + 1, Sd[2]));
    const gi = S.groups.length;
    S.groups.push({ bridge: [], gate: [[gateC[0], gateC[1], gateC[2], 1]], kind: 'gate' });
    S.switches.push({ pos: branch[branch.length - 1].slice(), group: gi, gem: false });
    for (const c of branch) S.path.push(c.slice());
    S.recent = [K(...G1), K(...gateC)];
    S.pos = G1.slice(); S.run = 1; S.path.push(G1.slice());
    S.cnt.gate++;
    return { kind: 'gate' };
  }

  // ---- link: bridge + remote button. The way on is a gap that only a bridge can
  // close. Its button sits on an island that a magic view joins to the gap.
  function linkBridge(avoid) {
    if (!prepFront()) return fail('br.front');
    const h = S.h, d = DIRS[h], D = S.pos.slice();
    const len = R() < 0.7 ? 1 : 2;
    const Ns = [];
    for (let i = 1; i <= len; i++) Ns.push([D[0] + i * d[0], D[1], D[2] + i * d[2]]);
    const C = [D[0] + (len + 1) * d[0], D[1], D[2] + (len + 1) * d[2]];
    for (const N of Ns) if (S.rays.has(K(...N)) || !free(...N) || !emptyOk(N[0], N[1] + 1, N[2]) || !emptyOk(N[0], N[1] + 2, N[2]) || !columnFree(N[0], N[1] - 1, N[2])) return fail('br.N');
    if (!canTile(...C)) return fail('br.C');
    const N1 = Ns[0];
    const skip = new Set();
    const m = ri(1, 3);
    for (const [, v, k, I] of illusionCands(N1, spec.views, avoid)) {
      const saved = S.recent; S.recent = [];
      const island = [I];
      let ok = canTile(...I);
      for (let j = 1; ok && j < m; j++) {
        const c = [I[0] + j * d[0], I[1], I[2] + j * d[2]];
        ok = canTile(...c); island.push(c);
      }
      const last = island[island.length - 1];
      const E = [last[0] + d[0], last[1], last[2] + d[2]];
      ok = ok && emptyOk(...E) && emptyOk(E[0], E[1] + 1, E[2]) && columnFree(...E);
      if (ok) ok = crossingOk(D, h, I, v, k, island.concat([C]), skip);
      if (!ok) { S.recent = saved; continue; }
      reserveCrossing(D, h, I, v, k);
      S.reserved.add(K(...E)); S.reserved.add(K(E[0], E[1] + 1, E[2])); reserveColumn(...E); reserveGap(...E, -1);
      for (const c of island) put(...c, 1);
      const gi = S.groups.length;
      S.groups.push({ bridge: Ns.map(N => [N[0], N[1], N[2], 1]), gate: [], kind: 'bridge' });
      for (const N of Ns) { S.reserved.delete(K(...N)); putDyn(...N, 'bridge'); S.reserved.add(K(N[0], N[1] + 1, N[2])); reserveColumn(N[0], N[1] - 1, N[2]); }
      S.switches.push({ pos: last.slice(), group: gi, gem: false });
      for (const c of island) S.path.push(c.slice());
      S.recent = Ns.map(N => K(...N));
      put(...C, 1); S.pos = C.slice(); S.run = 1; S.path.push(C.slice());
      S.cnt.bridge++; S.cnt.ill++;
      return { kind: 'bridge', v };
    }
    return fail('br.island');
  }

  // ---- link: drop. The track ends over a lower track; the ball falls onto it.
  function linkDrop() {
    if (!prepFront()) return fail('drop.front');
    const h = S.h, d = DIRS[h], N = frontCell();
    const m = ri(2, 4);
    const T = [N[0], N[1] - m, N[2]];
    if (T[1] < 0) return fail('drop.low');
    for (let yy = N[1]; yy > T[1]; yy--) if (!emptyOk(N[0], yy, N[2])) return fail('drop.col');
    const saved = S.recent; S.recent = [];
    const nt = [T[0] + d[0], T[1], T[2] + d[2]];
    if (!canTile(...T) || !canTile(...nt)) { S.recent = saved; return fail('drop.T'); }
    for (let yy = N[1] + 1; yy > T[1]; yy--) S.reserved.add(K(N[0], yy, N[2]));
    reserveGap(...N, -1);
    put(...T, 1); S.pos = T.slice(); S.run = 1; S.path.push(T.slice());
    S.cnt.drop++;
    return { kind: 'drop' };
  }

  // ---------------------------------------------------------------- evaluation
  function buildDef(goal) {
    const cells = [];
    for (const [k, t] of S.occ) { const p = UNK(k); cells.push([p[0], p[1], p[2], t]); }
    return {
      start: [start[0], start[1], start[2], startH], goal: goal.slice(), cells,
      switches: S.switches.map(w => ({ pos: w.pos.slice(), group: w.group, gem: !!w.gem })),
      groups: S.groups.map(g => ({ bridge: g.bridge.map(c => c.slice()), gate: g.gate.map(c => c.slice()) })),
      rotors: S.rotors.map(r => ({ pivot: r.pivot.slice(), shape: r.shape, arms: SHAPES[r.shape], a0: r.a0 }))
    };
  }
  const MAXS = 60000;
  function evaluate(goal, opts) {
    const def = buildDef(goal);
    const L = new PX.Level(def);
    const sol = L.solve(L.start, Object.assign({ maxStates: MAXS }, opts || {}));
    return sol ? { L, sol, def } : null;
  }

  // The route: step 0 is the first run of track; step j >= 1 places link j-1
  // and the run after it. When a step keeps failing, the step before it is
  // done again in a different way (backtracking).
  const usedV = [];
  function doStep(j) {
    if (j === 0) {
      const made = grow(ri(ST.seg[0], ST.seg[1]) + (nL === 0 ? 3 : 0), false, spec.forceRamp);
      if (made < 1) return fail('g0');
      if (spec.forceRamp && S.cnt.ramps === 0) return fail('noramp');
      const e0 = evaluate(S.pos);
      if (!e0) return fail('e0');
      S.cost = e0.sol.cost;
      return true;
    }
    const l = j - 1, type = spec.links[l];
    const avoid = usedV.slice(Math.max(0, l - 2), l).filter(u => u !== undefined);
    let res = null;
    if (type === 'ill') res = linkIll(avoid);
    else if (type === 'rotB') res = linkRot('bridge');
    else if (type === 'ride') res = linkRot('ride');
    else if (type === 'gate') res = linkGate();
    else if (type === 'bridge') res = linkBridge(avoid);
    else if (type === 'drop') res = linkDrop();
    if (!res) return null;
    const seg = type === 'gate' ? ri(2, 3) : ri(ST.seg[0], ST.seg[1]);
    if (grow(seg, true) < 1) return fail('g1');
    const e1 = evaluate(S.pos);
    if (!e1) return fail('link.unsolved.' + type);
    const strict = type !== 'gate' && type !== 'drop';
    if (strict ? e1.sol.cost <= S.cost : e1.sol.cost < S.cost) return fail('link.free.' + type);
    S.cost = e1.sol.cost;
    usedV[l] = res.v;
    return true;
  }
  {
    const snap = [cloneS(S)], fails = new Array(nL + 2).fill(0);
    let j = 0, budget = Math.round((12 + nL * 10) * (+process.env.GEN_BUDGET || 2));
    while (j <= nL) {
      if (budget-- <= 0) { fail('at.' + (j - 1)); return fail('budget'); }
      S = cloneS(snap[j]);
      if (doStep(j)) { j++; snap[j] = cloneS(S); fails[j] = 0; continue; }
      if (++fails[j] >= (+process.env.GEN_FAILS || 8) && j > 0) { fails[j] = 0; j--; }
    }
  }
  const goal = S.pos.slice();
  {
    const gd = DIRS[S.h];
    S.reserved.add(K(goal[0] + gd[0], goal[1], goal[2] + gd[2]));
    S.reserved.add(K(goal[0], goal[1] + 2, goal[2]));
  }
  let ev = evaluate(goal);
  if (!ev) return fail('eval');
  const baseCost = ev.sol.cost;

  // ---------------------------------------------------------------- decoys
  const tryFeature = (fn) => {
    const snapS = cloneS(S);
    if (!fn()) { S = snapS; return false; }
    const e2 = evaluate(goal);
    if (!e2 || e2.sol.cost < baseCost) { S = snapS; return false; }
    ev = e2; return true;
  };
  function decoyBranch() {
    const cands = S.path.slice(1, -1);
    if (!cands.length) return false;
    const T = pick(cands);
    const d = DIRS[ri(0, 3)];
    S.recent = [K(...T)];
    let c = T.slice(), m = 0;
    const n = ri(1, 3);
    for (let j = 0; j < n; j++) {
      const nc = [c[0] + d[0], c[1], c[2] + d[2]];
      if (!canTile(...nc)) break;
      put(...nc, 1); c = nc; m++; S.decoyTiles.push(nc);
    }
    return m > 0;
  }
  function decoyBeam() {
    S.recent = [];
    const c0 = [ri(-BX + 1, BX - 1), ri(1, Math.max(1, YHI - 3)), ri(-BX + 1, BX - 1)];
    const d = DIRS[ri(0, 3)];
    if (!canTile(...c0)) return false;
    put(...c0, 1); S.decoyTiles.push(c0);
    let c = c0, m = 1;
    const n = ri(2, 4);
    for (let j = 1; j < n; j++) {
      const nc = [c[0] + d[0], c[1], c[2] + d[2]];
      if (!canTile(...nc)) break;
      put(...nc, 1); c = nc; m++; S.decoyTiles.push(nc);
    }
    return m >= 2;
  }
  // a wrong alignment: from a gap on the route, another magic view leads to a dead end
  function decoyCrossing() {
    if (!S.gaps.length) return false;
    const g = pick(S.gaps);
    const views = [];
    for (let v = 0; v < NV; v++) if (v !== g.v && spec.views.includes(v)) views.push(v);
    if (!views.length) return false;
    const v = pick(views), k = pick(VIEW_K[v]), V = VIEWS[v];
    const B = [g.N[0] + k * V[0], g.N[1] + k * V[1], g.N[2] + k * V[2]];
    S.recent = [];
    const kb = K(...B);
    const had = S.noTile.delete(kb);
    const ok = canTile(...B);
    if (had) S.noTile.add(kb);
    if (!ok) return false;
    if (!crossingOk(g.A, g.h, B, v, k, [B])) return false;
    put(...B, 1); S.decoyTiles.push(B);
    let c = B;
    const n = ri(0, 2), dd = DIRS[g.h];
    for (let j = 0; j < n; j++) {
      const nc = [c[0] + dd[0], c[1], c[2] + dd[2]];
      if (!canTile(...nc)) break;
      put(...nc, 1); c = nc; S.decoyTiles.push(nc);
    }
    return true;
  }
  let decoys = 0;
  for (let i = 0; i < spec.decoys * 4 && decoys < spec.decoys; i++) {
    const r = R();
    const fn = r < 0.4 ? decoyBranch : r < 0.7 && S.gaps.length ? decoyCrossing : decoyBeam;
    if (tryFeature(fn)) decoys++;
  }

  // ---------------------------------------------------------------- gems
  let gems = 0;
  if (spec.gems > 0) {
    const caseC = [goal[0], goal[1] + 1, goal[2]];
    const kc = K(...caseC);
    if (!S.rays.has(kc) && !isOcc(kc)) {
      const gi = S.groups.length;
      S.groups.push({ bridge: [], gate: [[caseC[0], caseC[1], caseC[2], 1]], kind: 'gem' });
      S.dyn.set(kc, 'gate');
      const usedT = new Set(S.switches.map(w => K(...w.pos)));
      usedT.add(K(...start)); usedT.add(K(...goal));
      const costNoGems = ev.sol.cost;
      for (let g = 0; g < spec.gems; g++) {
        const pool = [];
        for (const t of S.decoyTiles) pool.push(t, t, t);
        for (const t of S.path) pool.push(t);
        let ok = false;
        for (let tries = 0; tries < 10 && pool.length && !ok; tries++) {
          const t = pool.splice(Math.floor(R() * pool.length), 1)[0];
          const kt = K(...t);
          if (usedT.has(kt) || S.occ.get(kt) !== 1 || isOcc(K(t[0], t[1] + 1, t[2]))) continue;
          S.switches.push({ pos: t.slice(), group: gi, gem: true });
          const e2 = evaluate(goal);
          if (e2 && e2.sol.cost >= costNoGems) { ev = e2; usedT.add(kt); gems++; ok = true; }
          else S.switches.pop();
        }
        if (!ok) break;
      }
      if (!gems) { S.groups.pop(); S.dyn.delete(kc); ev = evaluate(goal); if (!ev) return fail('gem.undo'); }
    }
  }

  // ---------------------------------------------------------------- supports
  let pillars = 0;
  for (let i = 0; i < spec.pillars * 3 && pillars < spec.pillars; i++) {
    tryFeature(() => {
      const T = R() < 0.7 ? pick(S.path) : (() => { const ks = [...S.occ.keys()].filter(k => S.occ.get(k) === 1); return UNK(pick(ks)); })();
      if (isOcc(K(T[0], T[1] - 1, T[2]))) return false;
      let n = 0;
      for (let y = T[1] - 1; y >= 0; y--) {
        const k = K(T[0], y, T[2]);
        if (isOcc(k)) break;
        if (S.reserved.has(k)) return false;
        S.occ.set(k, 1); n++;
      }
      if (n > 0) pillars++;
      return n > 0;
    });
  }

  // ---------------------------------------------------------------- checks
  const sol = ev.sol, def = ev.def;
  // every mechanism must be needed
  if (def.rotors.length) {
    if (new PX.Level(def).solve(undefined, { noRotate: true, maxStates: MAXS })) return fail('need.rot');
    if (S.cnt.ride && new PX.Level(def).solve(undefined, { noRide: true, maxStates: MAXS })) return fail('need.ride');
  }
  for (let g = 0; g < def.groups.length; g++) {
    const d2 = JSON.parse(JSON.stringify(def));
    d2.switches = d2.switches.filter(w => w.group !== g);
    if (new PX.Level(d2).solve(undefined, { maxStates: MAXS })) return fail('need.group');
  }
  const an = analyze(ev.L);

  // normalise coordinates so they are all >= 0
  let mn = [1e9, 1e9, 1e9], mx = [-1e9, -1e9, -1e9];
  const grow3 = (x, y, z) => { mn = [Math.min(mn[0], x), Math.min(mn[1], y), Math.min(mn[2], z)]; mx = [Math.max(mx[0], x), Math.max(mx[1], y), Math.max(mx[2], z)]; };
  for (const c of def.cells) grow3(c[0], c[1], c[2]);
  for (const [k] of S.dyn) { const p = UNK(k); grow3(p[0], p[1], p[2]); }
  for (const r of def.rotors) { const rr = REACH[r.shape] + 1; grow3(r.pivot[0] - rr, r.pivot[1], r.pivot[2] - rr); grow3(r.pivot[0] + rr, r.pivot[1] + 2, r.pivot[2] + rr); }
  if (mx[0] - mn[0] > 34 || mx[1] - mn[1] > 33 || mx[2] - mn[2] > 34) return fail('size');
  const sh = (c) => [c[0] - mn[0], c[1] - mn[1], c[2] - mn[2]];
  const cells = def.cells.map(c => sh(c).concat([c[3]]));
  cells.sort((a, b) => a[1] - b[1] || a[0] - b[0] || a[2] - b[2]);
  const level = {
    start: sh(def.start).concat([startH]), goal: sh(def.goal), cells,
    switches: def.switches.map(w => ({ pos: sh(w.pos), group: w.group, gem: w.gem })),
    groups: def.groups.map(g => ({ bridge: g.bridge.map(c => sh(c).concat([1])), gate: g.gate.map(c => sh(c).concat([1])) })),
    rotors: def.rotors.map(r => ({ pivot: sh(r.pivot), a0: r.a0, shape: r.shape, arms: SHAPES[r.shape] }))
  };
  const tiles = ev.L.world(ev.L.cfg0).tiles().length;
  const mech = [];
  if (sol.magic) mech.push('ill');
  if (S.cnt.ramps) mech.push('ramp');
  if (S.cnt.gate) mech.push('gate');
  if (S.cnt.bridge) mech.push('bridge');
  if (S.cnt.rot - S.cnt.ride > 0) mech.push('rotB');
  if (S.cnt.ride) mech.push('ride');
  if (S.cnt.drop) mech.push('drop');
  if (gems) mech.push('gem');
  const famMax = sol.plan.reduce((m, p) => p.type === 'roll' && p.view >= 0 ? Math.max(m, VIEW_FAMILY[p.view]) : m, -1);
  const score = 100 * sol.actions + 25 * sol.magic + 12 * sol.distinctViews + 20 * Math.max(0, sol.families - 1) + 15 * Math.max(0, famMax) +
    25 * sol.rotations + 28 * sol.pressed + 10 * Math.log2(1 + an.reach) + 14 * Math.log2(1 + an.dead) +
    0.25 * tiles + 6 * mech.length + 2 * S.cnt.ramps;
  return {
    level, score: Math.round(score * 10) / 10, cost: sol.cost, actions: sol.actions, rolls: sol.rolls, magic: sol.magic,
    rotations: sol.rotations, pressed: sol.pressed, views: sol.distinctViews, families: sol.families, famMax,
    reach: an.reach, dead: an.dead, tiles, ramps: S.cnt.ramps, decoys, gems, mech, style: spec.style, links: spec.links.slice()
  };
}

// Every state the player can reach, and how many of them are dead ends
// (no way to the pin any more: the only way out is restart).
function analyze(L, maxN) {
  maxN = maxN || 30000;
  const loc = [], ids = [], succ = [], goalOk = [];
  const add = (g) => {
    let i = loc[g];
    if (i === undefined) { i = ids.length; loc[g] = i; ids.push(g); succ.push(null); goalOk.push(0); }
    return i;
  };
  add(L.id(L.start));
  for (let qi = 0; qi < ids.length; qi++) {
    if (ids.length > maxN) return { reach: ids.length, dead: 0 };
    const g = ids[qi], out = new Set();
    const take = (tr) => {
      if (tr.goal) goalOk[qi] = 1;
      const n = tr.goal ? tr.ids.length - 1 : tr.ids.length;
      for (let j = 0; j < n; j++) out.add(add(tr.ids[j]));
    };
    const t0 = L.trajI(g, -1);
    take(t0);
    if (t0.ill) for (let v = 0; v < NV; v++) if (t0.ill & (1 << v)) { const tv = L.trajI(g, v); if (tv.magic) take(tv); }
    for (let r = 0; r < L.nRot; r++) { const t = L.rotate(L.sState[g], r); if (t !== null) out.add(add(L.id(t))); }
    succ[qi] = [...out];
  }
  const pred = ids.map(() => []);
  succ.forEach((list, i) => { for (const j of list) pred[j].push(i); });
  const can = new Uint8Array(ids.length), q = [];
  goalOk.forEach((g, i) => { if (g) { can[i] = 1; q.push(i); } });
  while (q.length) { const j = q.pop(); for (const i of pred[j]) if (!can[i]) { can[i] = 1; q.push(i); } }
  let dead = 0;
  for (let i = 0; i < ids.length; i++) if (!can[i]) dead++;
  return { reach: ids.length, dead };
}

// ------------------------------------------------------------------ curriculum
const UNLOCK = { ill: 3, fam1: 13, gate: 31, rotB: 46, bridge: 61, ride: 76, rotL: 101, drop: 151, gems: 201, fam2: 301, fam3: 401, rotT: 451, multi: 501, rotI5: 601 };
function recipeFor(i, R) {
  const ri = (a, b) => a + Math.floor(R() * (b - a + 1));
  const pickW = (items) => { let s = 0; for (const it of items) s += it[1]; let r = R() * s; for (const it of items) { r -= it[1]; if (r <= 0) return it[0]; } return items[items.length - 1][0]; };
  const has = (m) => i >= UNLOCK[m];
  const views = [0, 1, 2, 3];
  if (has('fam1')) views.push(4, 5, 6, 7);
  if (has('fam2')) views.push(8, 9, 10, 11);
  if (has('fam3')) views.push(12, 13, 14, 15);
  let n;
  if (i <= 2) n = 0;
  else if (i <= 12) n = 1;
  else if (i <= 30) n = R() < (i - 12) / 24 ? 2 : 1;
  else n = Math.max(1, Math.min(10, Math.round(1.8 + 7.4 * Math.pow((i - 30) / 970, 0.8) + (R() - 0.5) * 1.4)));
  const boost = (m) => (i >= UNLOCK[m] && i < UNLOCK[m] + 30) ? 4 : 1;
  const types = [['ill', 4]];
  if (has('gate')) types.push(['gate', 1.0 * boost('gate')]);
  if (has('rotB')) types.push(['rotB', 1.2 * boost('rotB')]);
  if (has('bridge')) types.push(['bridge', 1.0 * boost('bridge')]);
  if (has('ride')) types.push(['ride', 1.2 * boost('ride')]);
  if (has('drop')) types.push(['drop', 0.5]);
  const maxRot = has('multi') ? 3 : 1, maxSw = has('multi') ? 3 : 1;
  const isRot = (t) => t === 'rotB' || t === 'ride', isSw = (t) => t === 'gate' || t === 'bridge';
  const links = [];
  let rot = 0, sw = 0;
  for (let j = 0; j < n; j++) {
    let t = 'ill';
    for (let tries = 0; tries < 20; tries++) {
      t = pickW(types);
      if (isRot(t) && rot >= maxRot) continue;
      if (isSw(t) && sw >= maxSw) continue;
      break;
    }
    if ((isRot(t) && rot >= maxRot) || (isSw(t) && sw >= maxSw)) t = 'ill';
    if (isRot(t)) rot++;
    if (isSw(t)) sw++;
    links.push(t);
  }
  // in the first levels after a mechanism appears, every level uses it
  for (const m of ['gate', 'rotB', 'bridge', 'ride']) {
    if (i >= UNLOCK[m] && i < UNLOCK[m] + 12 && !links.includes(m)) {
      let at = links.findIndex(t => (isRot(m) && isRot(t)) || (isSw(m) && isSw(t)));
      if (at < 0) at = links.length ? Math.floor(R() * links.length) : 0;
      links[at] = m;
    }
  }
  const shapes = ['I3'];
  if (has('rotL')) shapes.push('L', 'L');
  if (has('rotT')) shapes.push('T');
  if (has('rotI5')) shapes.push('I5');
  const taps = has('rotL') ? [1, 3] : [1, 1];
  let gems = 0;
  if (has('gems') && R() < (i < UNLOCK.gems + 15 ? 1 : 0.45)) gems = Math.min(5, ri(2, 3) + Math.floor((i - 200) / 300));
  const decoys = i <= 2 ? 0 : Math.min(10, Math.round(n * 0.6 + i / 150 + R() * 2));
  return { i, links, views, style: STYLE_NAMES[Math.floor(R() * STYLE_NAMES.length)], decoys, pillars: ri(1, 5), gems, shapes, taps, forceRamp: i <= 2 };
}

// ------------------------------------------------------------------ pool + selection
function poolMain(b0, b1, out, per, stride) {
  stride = stride || 1;
  per = per || 30;
  const res = [];
  const t0 = Date.now();
  for (let b = b0; b <= b1; b += stride) {
    const R = mulberry32(777 + b * 7919 + (+process.env.POOL_SEED || 0) * 104729);
    let got = 0, att = 0;
    const seen = new Set();
    while (got < per && att < per * 60) {
      att++;
      const i = b * 10 + 1 + Math.floor(R() * 10);
      const spec = recipeFor(i, R);
      const seed = Math.floor(R() * 2147483647);
      let g = null;
      try { g = generate(seed, spec); } catch (e) { fail('error'); if (process.env.GEN_DEBUG) console.error(e); }
      if (!g) continue;
      const enc = PX.encodeLevel(g.level);
      if (seen.has(enc)) continue;
      seen.add(enc);
      delete g.level;
      g.enc = enc; g.block = b; g.i = i;
      res.push(g); got++;
    }
    process.stderr.write(`block ${b}: ${got}/${per} in ${att} attempts, ${((Date.now() - t0) / 1000).toFixed(0)}s\n`);
    fs.writeFileSync(out, JSON.stringify(res));
  }
  process.stderr.write('fails ' + JSON.stringify(FAIL) + '\n');
}

function selectMain(files) {
  let pool = [];
  for (const f of files) pool = pool.concat(JSON.parse(fs.readFileSync(f, 'utf8')));
  // unique levels only
  const seenEnc = new Set();
  pool = pool.filter(g => !seenEnc.has(g.enc) && seenEnc.add(g.enc));
  // leave out levels that are long rather than hard (many taps in a row)
  pool = pool.filter(g => g.rotations <= 8 && g.actions <= 16);
  pool.sort((a, b) => a.score - b.score);
  const M = pool.length, NL = +(process.env.NL || 1000), W_AHEAD = +(process.env.W_AHEAD || 2), W_BACK = +(process.env.W_BACK || 15);
  const sig = (g) => g.mech.slice().sort().join('+') + '/' + g.actions;
  const STY = [...new Set(pool.map(g => g.style))];
  const sty = pool.map(g => STY.indexOf(g.style));

  // Target difficulty per level: a smooth rising curve that follows the pool
  // (40th percentile of each block, made monotone).
  const blk = [];
  for (const g of pool) (blk[g.block] = blk[g.block] || []).push(g.score);
  const nB = blk.length;
  let med = [];
  for (let b = 0; b < nB; b++) { const l = (blk[b] || [0]).slice().sort((x, y) => x - y); med.push(l[Math.floor(l.length * 0.4)]); }
  // isotonic regression (pool adjacent violators)
  { const st = []; for (let b = 0; b < nB; b++) { st.push([med[b], 1]); while (st.length > 1 && st[st.length - 2][0] > st[st.length - 1][0]) { const y = st.pop(), x = st.pop(); st.push([(x[0] * x[1] + y[0] * y[1]) / (x[1] + y[1]), x[1] + y[1]]); } }
    med = []; for (const [v, n] of st) for (let k = 0; k < n; k++) med.push(v); }
  const T = new Float64Array(NL + 1);
  for (let j = 1; j <= NL; j++) {
    const x = (j - 5.5) / 10, b0 = Math.max(0, Math.min(nB - 1, Math.floor(x))), b1 = Math.min(nB - 1, b0 + 1), f = Math.max(0, Math.min(1, x - b0));
    T[j] = med[b0] * (1 - f) + med[b1] * f;
    if (j > 1) T[j] = Math.max(T[j], T[j - 1] + 0.6);
  }
  // early on, climb faster than the pool alone would (two-move puzzles from about level 20)
  const EARLY = [[1, 0], [3, 175], [12, 205], [22, 315], [45, 380], [65, 455], [110, 520], [160, 575]];
  for (let j = 1; j <= NL; j++) {
    for (let e = 0; e + 1 < EARLY.length; e++) {
      const [ja, ta] = EARLY[e], [jb, tb] = EARLY[e + 1];
      if (j >= ja && j <= jb) { T[j] = Math.max(T[j], ta + (tb - ta) * (j - ja) / (jb - ja)); break; }
    }
    if (j > 1) T[j] = Math.max(T[j], T[j - 1] + 0.6);
  }
  // and towards the end, climb into the hardest levels of the pool (a real finale)
  const LATE0 = 700, top = pool.filter(g => g.block >= nB - 10).map(g => g.score).sort((x, y) => x - y);
  const goalEnd = top[Math.floor(top.length * 0.93)];
  const tEnd = T[NL];
  for (let j = LATE0; j <= NL; j++) {
    const f = (j - LATE0) / (NL - LATE0);
    T[j] = Math.max(T[j], T[j] + (goalEnd - tEnd) * f * f);
    T[j] = Math.max(T[j], T[j - 1] + 0.6);
  }
  T[1] = pool[0].score;
  const cost = (j, c) => { const d = (pool[c].score - T[j]) / T[j]; return d * d * (d < 0 ? 1.5 : 1); };

  // DP over levels: best[j][c] = cheapest way to fill levels 1..j with level j = candidate c,
  // scores strictly rising (+0.5) and no two neighbours in the same style.
  const INF = 1e18;
  let prevRow = new Float64Array(M).fill(INF), row = new Float64Array(M);
  const back = new Int32Array((NL + 1) * M).fill(-1);
  // levels 1-2 teach rolling (no lined-up view needed); from level 3 on every level needs at least one
  const okAt = (j, c) => j <= 2 ? pool[c].magic === 0 : pool[c].magic > 0;
  for (let c = 0; c < M; c++) if (pool[c].block <= W_AHEAD && okAt(1, c)) prevRow[c] = cost(1, c);
  const S = STY.length;
  // the fewest moves a level needs never goes down from one level to the next
  const act = pool.map(g => g.actions), A = Math.max(...act) + 1, NOSTYLE = !!process.env.NOSTYLE;
  for (let j = 2; j <= NL; j++) {
    const bj = Math.floor((j - 1) / 10);
    row.fill(INF);
    const mn = new Float64Array(S * A).fill(INF), arg = new Int32Array(S * A).fill(-1);
    let p = 0;
    for (let c = 0; c < M; c++) {
      while (p < M && pool[p].score <= pool[c].score - 0.05) {
        if (prevRow[p] < INF) {
          const base = sty[p] * A;
          for (let a = act[p]; a < A; a++) if (prevRow[p] < mn[base + a]) { mn[base + a] = prevRow[p]; arg[base + a] = p; }
        }
        p++;
      }
      const B = pool[c].block;
      if (B > bj + W_AHEAD || B < bj - W_BACK || !okAt(j, c)) continue;
      let best = INF, bi = -1;
      for (let t = 0; t < S; t++) { const k = t * A + act[c]; if ((t !== sty[c] || NOSTYLE) && mn[k] < best) { best = mn[k]; bi = arg[k]; } }
      if (bi < 0) continue;
      row[c] = best + cost(j, c);
      back[j * M + c] = bi;
    }
    const tmp = prevRow; prevRow = row; row = tmp;
    let any = false; for (let c = 0; c < M; c++) if (prevRow[c] < INF) { any = true; break; }
    if (!any) { process.stderr.write('no chain reaches level ' + j + '\n'); process.exit(1); }
  }
  let end = -1, bestEnd = INF;
  for (let c = 0; c < M; c++) if (prevRow[c] < bestEnd) { bestEnd = prevRow[c]; end = c; }
  if (end < 0) { process.stderr.write('no chain of 1000 levels exists in this pool\n'); process.exit(1); }
  const idx = [];
  for (let j = NL, c = end; j >= 1; j--) { idx.push(c); c = back[j * M + c]; }
  idx.reverse();
  const out = idx.map(c => pool[c]);
  for (let k = 1; k < out.length; k++) {
    if (!(out[k].score > out[k - 1].score)) throw new Error('not rising at ' + (k + 1));
    if (out[k].actions < out[k - 1].actions) throw new Error('fewer moves at ' + (k + 1));
    if (out[k].style === out[k - 1].style) throw new Error('same style at ' + (k + 1));
  }
  const info = out.map(g => {
    let m = 0;
    ['ill', 'ramp', 'gate', 'bridge', 'rotB', 'ride', 'drop', 'gem'].forEach((n, j) => { if (g.mech.includes(n)) m |= 1 << j; });
    return [g.actions, g.rolls, g.magic, g.rotations, g.pressed, g.famMax, m, Math.round(g.score * 10) / 10];
  });
  const js = '/* 1000 generated, solver-verified levels: every level scores harder than the one before it. */\nvar PX_LEVELS=' +
    JSON.stringify(out.map(g => g.enc)) + ';\n/* per level: actions, rolls, magic rolls, platform turns, buttons/gems, hardest view family, mechanisms bitmask, score */\nvar PX_LEVEL_INFO=' +
    JSON.stringify(info) + ';\n';
  fs.writeFileSync(path.join(__dirname, '..', 'levels.js'), js);
  let sameStyle = 0, sameSig = 0, sameShape = 0, fromAhead = 0;
  for (let k = 1; k < out.length; k++) {
    if (out[k].style === out[k - 1].style) sameStyle++;
    if (sig(out[k]) === sig(out[k - 1])) sameSig++;
    if (out[k].links.join() === out[k - 1].links.join() && out[k].style === out[k - 1].style) sameShape++;
  }
  out.forEach((g, k) => { if (g.block > Math.floor(k / 10)) fromAhead++; });
  const first = {};
  out.forEach((g, k) => g.mech.forEach(m => { if (!(m in first)) first[m] = k + 1; }));
  out.forEach((g, k) => { if (g.famMax >= 0 && !(('fam' + g.famMax) in first)) first['fam' + g.famMax] = k + 1; });
  process.stderr.write(`adjacent same style ${sameStyle}, same signature ${sameSig}, same recipe ${sameShape}; taken from a later block ${fromAhead}\n`);
  process.stderr.write('first level with: ' + JSON.stringify(first) + '\n');
  const q = (n) => out[n - 1];
  for (const n of [1, 2, 3, 10, 30, 50, 100, 200, 300, 500, 700, 900, 1000]) {
    const g = q(n);
    process.stderr.write(`L${n}: score ${g.score} actions ${g.actions} magic ${g.magic} rot ${g.rotations} sw ${g.pressed} fam ${g.famMax} mech ${g.mech.join(',')} style ${g.style}\n`);
  }
  process.stderr.write(`wrote levels.js (${js.length} bytes)\n`);
}

if (require.main === module) {
  const a = process.argv.slice(2);
  if (a[0] === 'pool') poolMain(+a[1], +a[2], a[3], a[4] ? +a[4] : 30, a[5] ? +a[5] : 1);
  else if (a[0] === 'select') selectMain(a.slice(1));
  else console.log('usage: node tools/gen.js pool <b0> <b1> <out.json> [per] | select <pools...>');
}
module.exports = { generate, recipeFor, analyze, FAIL, UNLOCK, mulberry32 };
