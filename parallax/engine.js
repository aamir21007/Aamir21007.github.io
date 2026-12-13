/* PARALLAX — shared game logic (used by the game in the browser and by the
   level generator in Node). Pure logic, no rendering.

   World: a voxel grid. Cell types: 1 = solid block, 2..5 = ramp whose
   uphill direction is DIRS[type-2]. A "tile" is a solid block with empty
   space above it: the ball rests on tiles.

   Impossible geometry: the camera is orthographic. When it looks exactly
   along a lattice vector d (a "magic view"), points p and p + k*d land on the
   same spot on screen. In that view, an edge that LOOKS connected IS
   connected: the ball crosses the gap. */
(function (root) {
  'use strict';

  var DIRS = [[1, 0, 0], [0, 0, 1], [-1, 0, 0], [0, 0, -1]];
  // Magic views: direction from the structure towards the camera.
  var VIEWS = [
    [0, 1, 0],
    [1, 1, 1], [-1, 1, 1], [1, 1, -1], [-1, 1, -1],
    [1, 1, 0], [-1, 1, 0], [0, 1, 1], [0, 1, -1]
  ];
  var VIEW_K = [];
  (function () {
    for (var v = 0; v < VIEWS.length; v++) {
      var ks = [];
      if (v === 0) { ks = [4, 3, 2]; }
      else { ks = [3, 2, 1, -1, -2, -3]; }
      VIEW_K.push(ks);
    }
  })();

  // sample points along the ball's route, nearest the seam first (where walls show up)
  var SEAM_S = [0.47, 0.36, 0.24, 0.12, 0.0];
  function key(x, y, z) { return (x + 64) | ((y + 64) << 7) | ((z + 64) << 14); }

  function World(cells) {
    this.m = new Map();
    this.minY = 0;
    var my = 1e9;
    for (var i = 0; i < cells.length; i++) {
      var c = cells[i];
      this.m.set(key(c[0], c[1], c[2]), c[3]);
      if (c[1] < my) my = c[1];
    }
    this.minY = my === 1e9 ? 0 : my;
    var mY = 0; for (var j = 0; j < cells.length; j++) if (cells[j][1] > mY) mY = cells[j][1];
    this.maxY = mY;
    this.cells = cells;
    this._tiles = null;
    this._vis = new Map();
  }
  World.prototype.get = function (x, y, z) { return this.m.get(key(x, y, z)) || 0; };
  World.prototype.isTile = function (x, y, z) {
    return this.get(x, y, z) === 1 && this.get(x, y + 1, z) === 0;
  };
  World.prototype.tiles = function () {
    if (this._tiles) return this._tiles;
    var t = [], idx = new Map();
    for (var i = 0; i < this.cells.length; i++) {
      var c = this.cells[i];
      if (this.isTile(c[0], c[1], c[2])) { idx.set(key(c[0], c[1], c[2]), t.length); t.push([c[0], c[1], c[2]]); }
    }
    this._tiles = t; this._tileIdx = idx;
    return t;
  };
  World.prototype.tileIndex = function (x, y, z) {
    this.tiles();
    var i = this._tileIdx.get(key(x, y, z));
    return i === undefined ? -1 : i;
  };
  // Is the top face of tile (x,y,z) visible from magic view v?
  // Is the ball's whole route across an illusion visible from view v?
  // The ball rolls from the centre of tile A to its edge, then (on screen
  // seamlessly) from the matching edge of tile B to B's centre. Nothing may be
  // drawn in front of it on the way, otherwise it would seem to pass through a
  // wall. We cast rays towards the camera from points along the ball's path,
  // from the surface up to the top of the ball.
  World.prototype.seamClear = function (ax, ay, az, dIdx, bx, by, bz, v) {
    var ck = key(ax, ay, az) + '|' + dIdx + '|' + key(bx, by, bz) + '|' + v;
    if (!this._seam) this._seam = new Map();
    var cached = this._seam.get(ck);
    if (cached !== undefined) return cached;
    var d = VIEWS[v], h = DIRS[dIdx], w = DIRS[(dIdx + 1) & 3];
    var len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
    var dx = d[0] / len, dy = d[1] / len, dz = d[2] / len;
    var ok = true;
    var sides = [[ax, ay, az, 1], [bx, by, bz, -1]];
    for (var si = 0; si < 2 && ok; si++) {
      var T = sides[si], sg = T[3];
      for (var si2 = 0; si2 < SEAM_S.length && ok; si2++) {
        var s = SEAM_S[si2];
        for (var lat = -0.18; lat <= 0.181 && ok; lat += 0.18) {
          for (var hg = 0.03; hg <= 0.44 && ok; hg += 0.2) {
            var px = T[0] + 0.5 + h[0] * s * sg + w[0] * lat;
            var py = T[1] + 1 + hg;
            var pz = T[2] + 0.5 + h[2] * s * sg + w[2] * lat;
            for (var t = 0.02; t < 16; t += 0.08) {
              var cy = Math.floor(py + dy * t);
              if (cy > this.maxY) break;
              if (this.get(Math.floor(px + dx * t), cy, Math.floor(pz + dz * t)) !== 0) { ok = false; break; }
            }
          }
        }
      }
    }
    this._seam.set(ck, ok);
    return ok;
  };

  World.prototype.visible = function (x, y, z, v) {
    var kk = key(x, y, z) * 16 + v;
    var cached = this._vis.get(kk);
    if (cached !== undefined) return cached;
    var d = VIEWS[v];
    var len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
    var dx = d[0] / len, dy = d[1] / len, dz = d[2] / len;
    var px = x + 0.5, py = y + 1.0, pz = z + 0.5;
    var ok = true;
    // sample the ray from the face centre and from points near its corners
    var offs = [[0, 0], [0.3, 0.3], [-0.3, 0.3], [0.3, -0.3], [-0.3, -0.3]];
    for (var o = 0; o < offs.length && ok; o++) {
      for (var t = 0.03; t < 24; t += 0.07) {
        var cx = Math.floor(px + offs[o][0] + dx * t);
        var cy = Math.floor(py + dy * t);
        var cz = Math.floor(pz + offs[o][1] + dz * t);
        if (cy > 40) break;
        if (this.get(cx, cy, cz) !== 0) { ok = false; break; }
      }
    }
    this._vis.set(kk, ok);
    return ok;
  };

  // Try to move from tile (x,y,z) in direction dIdx under view v (-1 = generic).
  // Returns a move object or null when that direction is blocked / empty.
  World.prototype.tryDir = function (x, y, z, dIdx, v) {
    var h = DIRS[dIdx];
    var nx = x + h[0], nz = z + h[2];
    var above = this.get(nx, y + 1, nz);
    if (above !== 0) {
      if (above === 2 + dIdx) { // ramp going up in our direction
        var ux = nx + h[0], uz = nz + h[2];
        if (this.get(nx, y + 2, nz) === 0 && this.isTile(ux, y + 1, uz) && this.get(ux, y + 2, uz) === 0) {
          return { type: 'rampUp', to: [ux, y + 1, uz], dir: dIdx, ramp: [nx, y + 1, nz] };
        }
      }
      return null; // wall
    }
    var t = this.get(nx, y, nz);
    if (t >= 2) {
      if (t === 2 + ((dIdx + 2) & 3)) { // ramp going down
        var lx = nx + h[0], lz = nz + h[2];
        if (this.isTile(lx, y - 1, lz)) {
          return { type: 'rampDown', to: [lx, y - 1, lz], dir: dIdx, ramp: [nx, y, nz] };
        }
      }
      return null;
    }
    if (t === 1) return { type: 'roll', to: [nx, y, nz], dir: dIdx };
    // empty in front: an illusion may connect it
    if (v >= 0) {
      var d = VIEWS[v], ks = VIEW_K[v];
      for (var i = 0; i < ks.length; i++) {
        var k = ks[i];
        var bx = nx + k * d[0], by = y + k * d[1], bz = nz + k * d[2];
        if (this.isTile(bx, by, bz) && this.visible(bx, by, bz, v) && this.seamClear(x, y, z, dIdx, bx, by, bz, v)) {
          return { type: 'illusion', to: [bx, by, bz], dir: dIdx, ghost: [nx, y, nz], k: k, view: v };
        }
      }
    }
    // real fall onto something lower
    for (var yy = y - 1; yy >= this.minY - 1; yy--) {
      var c = this.get(nx, yy, nz);
      if (c === 0) continue;
      if (c === 1) return { type: 'drop', to: [nx, yy, nz], dir: dIdx };
      break;
    }
    return null;
  };

  // The ball follows the track: straight on if it can, else it turns right,
  // else left. Only at a true dead end does it try the straight gap (illusion
  // or a fall); if that fails too, it rolls back.
  World.prototype.step = function (x, y, z, dIdx, v) {
    var m = this.tryDir(x, y, z, dIdx, v);
    if (m && m.type !== 'illusion' && m.type !== 'drop') return m;
    var fancy = m;
    var order = [(dIdx + 1) & 3, (dIdx + 3) & 3];
    for (var i = 0; i < 2; i++) {
      var t = this.tryDir(x, y, z, order[i], -1);
      if (t && t.type !== 'drop') return t;
    }
    if (fancy) return fancy;
    var b = this.tryDir(x, y, z, (dIdx + 2) & 3, -1);
    if (b && b.type !== 'drop') return b;
    return null;
  };

  // ---------- solver ----------
  // state = tileIndex*4 + dir
  World.prototype.buildTransitions = function () {
    if (this._trans) return this._trans;
    var tiles = this.tiles();
    var nv = VIEWS.length + 1; // index 0 = generic, 1..9 = magic
    var trans = new Int32Array(tiles.length * 4 * nv).fill(-1);
    for (var ti = 0; ti < tiles.length; ti++) {
      var T = tiles[ti];
      for (var d = 0; d < 4; d++) {
        for (var vi = 0; vi < nv; vi++) {
          var m = this.step(T[0], T[1], T[2], d, vi - 1);
          if (m) {
            var to = this.tileIndex(m.to[0], m.to[1], m.to[2]);
            if (to >= 0) trans[(ti * 4 + d) * nv + vi] = to * 4 + m.dir;
          }
        }
      }
    }
    this._trans = trans; this._nv = nv;
    return trans;
  };

  // Follow the ball from state s under view vi (0 generic, 1..9 magic) until it
  // loops or reaches the goal tile. Returns {states:[...], goal:bool}.
  World.prototype.trajectory = function (s, vi, goalTile) {
    var trans = this.buildTransitions(), nv = this._nv;
    var seen = new Set(), out = [];
    var cur = s;
    while (true) {
      var nx = trans[cur * nv + vi];
      if (nx < 0) return { states: out, goal: false };
      if ((nx >> 2) === goalTile) { out.push(nx); return { states: out, goal: true }; }
      if (seen.has(nx)) return { states: out, goal: false };
      seen.add(nx); out.push(nx);
      cur = nx;
    }
  };

  function viewWeight(vi) { return vi === 0 ? 1 : 2; }

  // Forward Dijkstra from the start state. Returns cost & plan or null.
  World.prototype.solve = function (startState, goalTile) {
    var nv = (this.buildTransitions(), this._nv);
    var dist = new Map(), prev = new Map();
    var heap = [[0, startState]];
    dist.set(startState, 0);
    var trajCache = new Map();
    var best = null, bestPrev = null;
    var expanded = 0;
    while (heap.length) {
      // tiny binary-free priority queue (weights are small)
      var bi = 0;
      for (var i = 1; i < heap.length; i++) if (heap[i][0] < heap[bi][0]) bi = i;
      var it = heap[bi]; heap[bi] = heap[heap.length - 1]; heap.pop();
      var c = it[0], s = it[1];
      if (c > dist.get(s)) continue;
      if (best && c >= best.cost) break;
      expanded++;
      for (var vi = 0; vi < nv; vi++) {
        var tk = s * 16 + vi;
        var tr = trajCache.get(tk);
        if (!tr) { tr = this.trajectory(s, vi, goalTile); trajCache.set(tk, tr); }
        var nc = c + viewWeight(vi);
        if (tr.goal) {
          if (!best || nc < best.cost) { best = { cost: nc }; bestPrev = [s, vi]; }
          continue;
        }
        for (var j = 0; j < tr.states.length; j++) {
          var t = tr.states[j];
          var od = dist.get(t);
          if (od === undefined || nc < od) { dist.set(t, nc); prev.set(t, [s, vi]); heap.push([nc, t]); }
        }
      }
    }
    if (!best) return null;
    // reconstruct
    var plan = [{ view: bestPrev[1] - 1, stop: -1 }];
    var cur = bestPrev[0];
    while (cur !== startState) {
      var p = prev.get(cur);
      plan.unshift({ view: p[1] - 1, stop: cur });
      cur = p[0];
    }
    var rolls = plan.length, magic = 0, views = new Set();
    for (var q = 0; q < plan.length; q++) { if (plan[q].view >= 0) { magic++; views.add(plan[q].view); } }
    return { cost: best.cost, plan: plan, rolls: rolls, magic: magic, distinctViews: views.size, reach: dist.size };
  };

  // Distance-to-goal for every state (reverse search) — used for hints.
  World.prototype.distToGoal = function (goalTile) {
    var tiles = this.tiles(), nv = (this.buildTransitions(), this._nv);
    var N = tiles.length * 4;
    var INF = 1e9;
    var direct = new Int32Array(N).fill(INF); // best cost to finish in one roll
    var rev = []; for (var i = 0; i < N; i++) rev.push([]);
    var trajs = [];
    for (var s = 0; s < N; s++) {
      for (var vi = 0; vi < nv; vi++) {
        var tr = this.trajectory(s, vi, goalTile);
        trajs.push(tr);
        var w = viewWeight(vi);
        if (tr.goal) { if (w < direct[s]) direct[s] = w; }
        else for (var j = 0; j < tr.states.length; j++) rev[tr.states[j]].push(s * 16 + vi);
      }
    }
    var dist = new Float64Array(N).fill(INF);
    var heap = [];
    for (var s2 = 0; s2 < N; s2++) if (direct[s2] < INF) { dist[s2] = direct[s2]; heap.push([direct[s2], s2]); }
    while (heap.length) {
      var bi = 0;
      for (var a = 1; a < heap.length; a++) if (heap[a][0] < heap[bi][0]) bi = a;
      var it = heap[bi]; heap[bi] = heap[heap.length - 1]; heap.pop();
      if (it[0] > dist[it[1]]) continue;
      var lst = rev[it[1]];
      for (var b = 0; b < lst.length; b++) {
        var from = lst[b] >> 4, v = lst[b] & 15;
        var nd = it[0] + viewWeight(v);
        if (nd < dist[from]) { dist[from] = nd; heap.push([nd, from]); }
      }
    }
    return { dist: dist, trajs: trajs, nv: nv };
  };

  // Next hint from state s: which view to use and where to stop.
  World.prototype.hint = function (s, goalTile, dg) {
    if (!dg) dg = this.distToGoal(goalTile);
    var INF = 1e9, nv = dg.nv;
    if (dg.dist[s] >= INF) return null;
    var bestV = -1, bestC = INF, bestStops = null, goalNow = false;
    for (var vi = 0; vi < nv; vi++) {
      var tr = dg.trajs[s * nv + vi], w = viewWeight(vi);
      if (tr.goal) { if (w < bestC) { bestC = w; bestV = vi; bestStops = []; goalNow = true; } continue; }
      var m = INF;
      for (var j = 0; j < tr.states.length; j++) if (dg.dist[tr.states[j]] < m) m = dg.dist[tr.states[j]];
      if (w + m < bestC) {
        bestC = w + m; bestV = vi; goalNow = false;
        bestStops = [];
        for (var q = 0; q < tr.states.length; q++) if (dg.dist[tr.states[q]] === m) bestStops.push(tr.states[q]);
      }
    }
    return { view: bestV - 1, stops: bestStops, goal: goalNow, remaining: dg.dist[s] };
  };

  // ---------- level encoding ----------
  var B36 = '0123456789abcdefghijklmnopqrstuvwxyz';
  function decodeLevel(str) {
    var parts = str.split('|');
    var a = parts[0];
    var start = [B36.indexOf(a[0]), B36.indexOf(a[1]), B36.indexOf(a[2]), B36.indexOf(a[3])];
    var goal = [B36.indexOf(a[4]), B36.indexOf(a[5]), B36.indexOf(a[6])];
    var cs = parts[1], cells = [];
    for (var i = 0; i + 3 < cs.length; i += 4) {
      cells.push([B36.indexOf(cs[i]), B36.indexOf(cs[i + 1]), B36.indexOf(cs[i + 2]), B36.indexOf(cs[i + 3])]);
    }
    return { start: start, goal: goal, cells: cells };
  }
  function encodeLevel(L) {
    var s = '' + B36[L.start[0]] + B36[L.start[1]] + B36[L.start[2]] + B36[L.start[3]] +
      B36[L.goal[0]] + B36[L.goal[1]] + B36[L.goal[2]] + '|';
    for (var i = 0; i < L.cells.length; i++) {
      var c = L.cells[i];
      s += B36[c[0]] + B36[c[1]] + B36[c[2]] + B36[c[3]];
    }
    return s;
  }

  var api = {
    DIRS: DIRS, VIEWS: VIEWS, World: World, key: key,
    decodeLevel: decodeLevel, encodeLevel: encodeLevel
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.PX = api;
})(this);
