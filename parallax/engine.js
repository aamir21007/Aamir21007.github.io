/* PARALLAX — shared game logic (used by the game in the browser and by the
   level generator in Node). Pure logic, no rendering.

   World: a voxel grid. Cell types: 1 = solid block, 2..5 = ramp whose
   uphill direction is DIRS[type-2]. A "tile" is a solid block with empty
   space above it: the ball rests on tiles.

   Impossible geometry: the camera is orthographic. When it looks exactly
   along a lattice vector d (a "magic view"), points p and p + k*d land on the
   same spot on screen. In that view, an edge that LOOKS connected IS
   connected: the ball crosses the gap. Every magic view is a real 3D angle
   (there is no straight-down view).

   A level can also have:
   - switches (buttons or gems). A group of switches, once all pressed, makes
     its bridge cells appear and its gate cells vanish.
   - rotors: flat platforms that turn a quarter turn around a pivot when the
     player taps them. The ball rides along if it is on top. */
(function (root) {
  'use strict';

  var DIRS = [[1, 0, 0], [0, 0, 1], [-1, 0, 0], [0, 0, -1]];
  // Magic views: direction from the structure towards the camera.
  var VIEWS = [
    [1, 1, 1], [-1, 1, 1], [1, 1, -1], [-1, 1, -1],     // 0-3   corner, 35° up
    [1, 1, 0], [-1, 1, 0], [0, 1, 1], [0, 1, -1],       // 4-7   side, 45° up
    [1, 2, 1], [-1, 2, 1], [1, 2, -1], [-1, 2, -1],     // 8-11  high corner, 55° up
    [2, 1, 0], [-2, 1, 0], [0, 1, 2], [0, 1, -2]        // 12-15 low side, 27° up
  ];
  var VIEW_FAMILY = [0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3];
  var FAMILY_NAMES = ['from a corner, a little above', 'from one side, halfway up', 'from a corner, high above', 'from one side, low down'];
  var VIEW_K = VIEWS.map(function (v, i) { return VIEW_FAMILY[i] === 2 ? [2, 1, -1, -2] : [3, 2, 1, -1, -2, -3]; });
  var NV = VIEWS.length;

  // Rotor shapes (cells in the platform's own frame, pivot at 0,0).
  var SHAPES = {
    I3: [[-1, 0], [0, 0], [1, 0]],
    L: [[0, 0], [1, 0], [0, 1]],
    T: [[-1, 0], [0, 0], [1, 0], [0, 1]],
    X: [[-1, 0], [0, 0], [1, 0], [0, 1], [0, -1]],
    I5: [[-2, 0], [-1, 0], [0, 0], [1, 0], [2, 0]]
  };
  var ROTOR_INSET = 0.12; // outer faces of a platform are drawn this much smaller

  // sample points along the ball's route, nearest the seam first (where walls show up)
  var SEAM_S = [0.47, 0.36, 0.24, 0.12, 0.0];
  function key(x, y, z) { return (x + 64) | ((y + 64) << 7) | ((z + 64) << 14); }
  function unkey(k) { return [(k & 127) - 64, ((k >> 7) & 127) - 64, ((k >> 14) & 127) - 64]; }
  function rot90(dx, dz, n) { for (var i = 0; i < (n & 3); i++) { var t = dx; dx = -dz; dz = t; } return [dx, dz]; }

  // Visual sweep radius of a platform: the farthest corner from the pivot axis.
  function rotorRadius(arms) {
    var has = {}, r = 0;
    arms.forEach(function (a) { has[a[0] + ',' + a[1]] = 1; });
    arms.forEach(function (a) {
      for (var sx = -1; sx <= 1; sx += 2) for (var sz = -1; sz <= 1; sz += 2) {
        var ex = has[(a[0] + sx) + ',' + a[1]] ? 0 : ROTOR_INSET, ez = has[a[0] + ',' + (a[1] + sz)] ? 0 : ROTOR_INSET;
        var cx = a[0] + sx * (0.5 - ex), cz = a[1] + sz * (0.5 - ez);
        r = Math.max(r, Math.sqrt(cx * cx + cz * cz));
      }
    });
    return r;
  }

  // ------------------------------------------------------------------ World
  // Cells are kept in a flat grid over their bounding box (fast lookups).
  function World(cells) {
    var x0 = 1e9, y0 = 1e9, z0 = 1e9, x1 = -1e9, y1 = -1e9, z1 = -1e9, i, c;
    for (i = 0; i < cells.length; i++) {
      c = cells[i];
      if (c[0] < x0) x0 = c[0]; if (c[0] > x1) x1 = c[0];
      if (c[1] < y0) y0 = c[1]; if (c[1] > y1) y1 = c[1];
      if (c[2] < z0) z0 = c[2]; if (c[2] > z1) z1 = c[2];
    }
    if (!cells.length) { x0 = y0 = z0 = 0; x1 = y1 = z1 = 0; }
    this.x0 = x0; this.y0 = y0; this.z0 = z0; this.x1 = x1; this.y1 = y1; this.z1 = z1;
    this.sx = x1 - x0 + 1; this.sy = y1 - y0 + 1; this.sz = z1 - z0 + 1;
    this.grid = new Uint8Array(this.sx * this.sy * this.sz);
    for (i = 0; i < cells.length; i++) {
      c = cells[i];
      this.grid[((c[1] - y0) * this.sz + (c[2] - z0)) * this.sx + (c[0] - x0)] = c[3];
    }
    this.minY = y0;
    this.maxY = y1;
    this.cells = cells;
    this._tiles = null;
    this._vis = new Map();
    this._seam = new Map();
  }
  World.prototype.get = function (x, y, z) {
    if (x < this.x0 || x > this.x1 || y < this.y0 || y > this.y1 || z < this.z0 || z > this.z1) return 0;
    return this.grid[((y - this.y0) * this.sz + (z - this.z0)) * this.sx + (x - this.x0)];
  };
  World.prototype.isTile = function (x, y, z) {
    return this.get(x, y, z) === 1 && this.get(x, y + 1, z) === 0;
  };
  World.prototype.tiles = function () {
    if (this._tiles) return this._tiles;
    var t = [];
    for (var i = 0; i < this.cells.length; i++) {
      var c = this.cells[i];
      if (this.isTile(c[0], c[1], c[2])) t.push([c[0], c[1], c[2]]);
    }
    this._tiles = t;
    return t;
  };

  // Does a ray from point p towards the camera (unit direction d, d.y > 0) hit
  // any cell? Walks the grid cell by cell until it leaves the structure.
  World.prototype.rayBlocked = function (px, py, pz, dx, dy, dz) {
    var ix = Math.floor(px), iy = Math.floor(py), iz = Math.floor(pz);
    var sx = dx > 0 ? 1 : dx < 0 ? -1 : 0, sz = dz > 0 ? 1 : dz < 0 ? -1 : 0;
    var tdx = sx ? Math.abs(1 / dx) : 1e9, tdy = Math.abs(1 / dy), tdz = sz ? Math.abs(1 / dz) : 1e9;
    var tx = sx > 0 ? (ix + 1 - px) / dx : sx < 0 ? (px - ix) / -dx : 1e9;
    var ty = (iy + 1 - py) / dy;
    var tz = sz > 0 ? (iz + 1 - pz) / dz : sz < 0 ? (pz - iz) / -dz : 1e9;
    for (var n = 0; n < 400; n++) {
      if (iy > this.y1 || (sx > 0 && ix > this.x1) || (sx < 0 && ix < this.x0) || (sz > 0 && iz > this.z1) || (sz < 0 && iz < this.z0)) return false;
      if (this.get(ix, iy, iz) !== 0) return true;
      if (tx < ty) { if (tx < tz) { ix += sx; tx += tdx; } else { iz += sz; tz += tdz; } }
      else { if (ty < tz) { iy += 1; ty += tdy; } else { iz += sz; tz += tdz; } }
    }
    return false;
  };

  // Is the ball's whole route across an illusion visible from view v?
  // The ball rolls from the centre of tile A to its edge, then (on screen
  // seamlessly) from the matching edge of tile B to B's centre. Nothing may be
  // drawn in front of it on the way, otherwise it would seem to pass through a
  // wall. We cast rays towards the camera from points along the ball's path,
  // from the surface up to the top of the ball.
  World.prototype.seamClear = function (ax, ay, az, dIdx, bx, by, bz, v) {
    var ck = ((key(ax, ay, az) * 4 + dIdx) * 2097152 + key(bx, by, bz)) * 16 + v;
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
            if (this.rayBlocked(px + dx * 0.02, py + dy * 0.02, pz + dz * 0.02, dx, dy, dz)) ok = false;
          }
        }
      }
    }
    this._seam.set(ck, ok);
    return ok;
  };

  // Is the top face of tile (x,y,z) visible from magic view v?
  World.prototype.visible = function (x, y, z, v) {
    var kk = key(x, y, z) * 16 + v;
    var cached = this._vis.get(kk);
    if (cached !== undefined) return cached;
    var d = VIEWS[v];
    var len = Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
    var dx = d[0] / len, dy = d[1] / len, dz = d[2] / len;
    var ok = true;
    var offs = [[0, 0], [0.3, 0.3], [-0.3, 0.3], [0.3, -0.3], [-0.3, -0.3]];
    for (var o = 0; o < offs.length && ok; o++) {
      if (this.rayBlocked(x + 0.5 + offs[o][0] + dx * 0.03, y + 1 + dy * 0.03, z + 0.5 + offs[o][1] + dz * 0.03, dx, dy, dz)) ok = false;
    }
    this._vis.set(kk, ok);
    return ok;
  };

  // Try to move from tile (x,y,z) in direction dIdx under view v (-1 = no magic view).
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

  // The gap in front of (x,y,z): does magic view v join it to a tile?
  World.prototype.illusionAt = function (x, y, z, dIdx, v) {
    var h = DIRS[dIdx], nx = x + h[0], nz = z + h[2];
    if (this.get(nx, y + 1, nz) !== 0 || this.get(nx, y, nz) !== 0) return null;
    var d = VIEWS[v], ks = VIEW_K[v];
    for (var i = 0; i < ks.length; i++) {
      var k = ks[i];
      var bx = nx + k * d[0], by = y + k * d[1], bz = nz + k * d[2];
      if (this.isTile(bx, by, bz) && this.visible(bx, by, bz, v) && this.seamClear(x, y, z, dIdx, bx, by, bz, v)) {
        return { type: 'illusion', to: [bx, by, bz], dir: dIdx, ghost: [nx, y, nz], k: k, view: v, deadEnd: true };
      }
    }
    return null;
  };

  // The ball follows the track: straight on if it can, else it turns right,
  // else left. Only at a true dead end does it try the gap straight ahead (an
  // illusion in a magic view, else a fall); if that fails too, it rolls back.
  World.prototype.step = function (x, y, z, dIdx, v) {
    var m = this.tryDir(x, y, z, dIdx, -1);
    if (m && m.type !== 'drop') return m;
    var order = [(dIdx + 1) & 3, (dIdx + 3) & 3];
    for (var i = 0; i < 2; i++) {
      var t = this.tryDir(x, y, z, order[i], -1);
      if (t && t.type !== 'drop') return t;
    }
    if (v >= 0) { var il = this.illusionAt(x, y, z, dIdx, v); if (il) return il; }
    if (m) { m.deadEnd = true; return m; }
    var b = this.tryDir(x, y, z, (dIdx + 2) & 3, -1);
    if (b && b.type !== 'drop') { b.deadEnd = true; return b; }
    return null;
  };

  // ------------------------------------------------------------------ Level
  // A level with its moving parts. A configuration "cfg" packs which switches
  // are pressed (one bit each) and each rotor's quarter-turn count.
  // A ball state packs (cfg, tile, heading) into one number.
  var KEYSPACE = 2097152; // 2^21 tile keys

  function Level(def) {
    this.def = def;
    this.cells = def.cells;
    this.sw = def.switches || [];
    this.groups = def.groups || [];
    this.rotors = (def.rotors || []).map(function (r) {
      return { pivot: r.pivot, arms: r.arms, a0: r.a0 || 0, radius: rotorRadius(r.arms) };
    });
    this.nSw = this.sw.length; this.nRot = this.rotors.length;
    this.swBase = Math.pow(2, this.nSw);
    this.swIndex = new Map();
    for (var i = 0; i < this.sw.length; i++) this.swIndex.set(key(this.sw[i].pos[0], this.sw[i].pos[1], this.sw[i].pos[2]), i);
    var gm = this.groups.map(function () { return 0; });
    for (var j = 0; j < this.sw.length; j++) gm[this.sw[j].group] |= (1 << j);
    this.groupMask = gm;
    this.goalKey = key(def.goal[0], def.goal[1], def.goal[2]);
    var cfg0 = 0;
    for (var r = 0; r < this.nRot; r++) cfg0 += this.rotors[r].a0 * this.swBase * Math.pow(4, r);
    this.cfg0 = cfg0;
    this.start = this.state(cfg0, key(def.start[0], def.start[1], def.start[2]), def.start[3]);
    this.worlds = new Map();
    // Every ball state seen gets a small id; per-id tables live in arrays.
    this.sid = new Map();   // state -> id
    this.sState = [];       // id -> state
    this.sGoal = [];        // id -> 1 if on the pin's tile
    this.stepNext = [];     // id*17+v+1 -> next id (-1: no move)
    this.stepMove = [];     // id*17+v+1 -> move object
    this.trajs = [];        // id*17+v+1 -> {ids, goal, magic, ill}
    this.deadIll = [];      // id -> bitmask of magic views with an illusion here
    this.mark = [];         // scratch for loop detection
    this.gen = 0;
  }
  Level.prototype.state = function (cfg, k, d) { return (cfg * KEYSPACE + k) * 4 + d; };
  Level.prototype.decode = function (s) {
    var d = s % 4, t = (s - d) / 4, k = t % KEYSPACE;
    return { cfg: (t - k) / KEYSPACE, k: k, d: d, pos: unkey(k) };
  };
  Level.prototype.mask = function (cfg) { return cfg % this.swBase; };
  Level.prototype.angle = function (cfg, r) { return Math.floor(cfg / this.swBase / Math.pow(4, r)) % 4; };
  Level.prototype.groupActive = function (cfg, g) {
    var m = this.mask(cfg), gm = this.groupMask[g];
    return gm > 0 && (m & gm) === gm;
  };
  Level.prototype.pressed = function (cfg, i) { return (this.mask(cfg) & (1 << i)) !== 0; };
  Level.prototype.rotorCells = function (r, a) {
    var R = this.rotors[r], p = R.pivot;
    return R.arms.map(function (arm) { var q = rot90(arm[0], arm[1], a); return [p[0] + q[0], p[1], p[2] + q[1]]; });
  };
  Level.prototype.world = function (cfg) {
    var W = this.worlds.get(cfg);
    if (W) return W;
    var cells = this.cells.slice();
    for (var g = 0; g < this.groups.length; g++) {
      var list = this.groupActive(cfg, g) ? this.groups[g].bridge : this.groups[g].gate;
      for (var i = 0; i < list.length; i++) cells.push(list[i]);
    }
    var rotorOf = new Map();
    for (var r = 0; r < this.nRot; r++) {
      var rc = this.rotorCells(r, this.angle(cfg, r));
      for (var j = 0; j < rc.length; j++) { cells.push([rc[j][0], rc[j][1], rc[j][2], 1]); rotorOf.set(key(rc[j][0], rc[j][1], rc[j][2]), r); }
    }
    W = new World(cells);
    W.rotorOf = rotorOf;
    this.worlds.set(cfg, W);
    return W;
  };

  Level.prototype.id = function (s) {
    var i = this.sid.get(s);
    if (i === undefined) {
      i = this.sState.length;
      this.sid.set(s, i); this.sState.push(s);
      var k = ((s - s % 4) / 4) % KEYSPACE;
      this.sGoal.push(k === this.goalKey ? 1 : 0);
      this.deadIll.push(-1);
    }
    return i;
  };

  // One move of the ball (by state id) under view v (-1 = none). Returns the
  // next id or -1; the move itself is in stepMove[i*17+v+1].
  Level.prototype.stepI = function (i, v) {
    var idx = i * 17 + v + 1;
    var n = this.stepNext[idx];
    if (n !== undefined) return n;
    if (v >= 0) {
      // away from dead ends every view gives the same move
      var n0 = this.stepI(i, -1), m0 = this.stepMove[i * 17];
      if (n0 >= 0 && !m0.deadEnd) { this.stepNext[idx] = n0; this.stepMove[idx] = m0; return n0; }
    }
    var st = this.decode(this.sState[i]), W = this.world(st.cfg), p = st.pos;
    var m = W.step(p[0], p[1], p[2], st.d, v);
    n = -1;
    if (m) {
      var nk = key(m.to[0], m.to[1], m.to[2]), cfg = st.cfg;
      var si = this.swIndex.get(nk);
      if (si !== undefined && !this.pressed(cfg, si)) { cfg += (1 << si); m.press = si; }
      n = this.id(this.state(cfg, nk, m.dir));
    }
    this.stepNext[idx] = n; this.stepMove[idx] = m;
    return n;
  };
  Level.prototype.step = function (s, v) {
    var i = this.id(s), n = this.stepI(i, v);
    return n < 0 ? null : { m: this.stepMove[i * 17 + v + 1], next: this.sState[n] };
  };

  // Magic views that open an illusion from this state when it is a dead end.
  Level.prototype.illViews = function (i) {
    var b = this.deadIll[i];
    if (b >= 0) return b;
    b = 0;
    var n0 = this.stepI(i, -1);
    if (n0 < 0 || this.stepMove[i * 17].deadEnd) {
      for (var v = 0; v < NV; v++) {
        this.stepI(i, v);
        var m = this.stepMove[i * 17 + v + 1];
        if (m && m.type === 'illusion') b |= (1 << v);
      }
    }
    this.deadIll[i] = b;
    return b;
  };

  // Follow the ball from state id i under view v until it loops, stops or
  // reaches the goal. ids: states passed (each a place to stop).
  // ill (for v = -1): the magic views that would change this roll.
  Level.prototype.trajI = function (i, v) {
    var idx = i * 17 + v + 1;
    var t = this.trajs[idx];
    if (t !== undefined) return t;
    var gen = ++this.gen, mark = this.mark, out = [], cur = i, goal = false, magic = false, ill = 0;
    mark[i] = gen;
    while (true) {
      if (v < 0) ill |= this.illViews(cur);
      var n = this.stepI(cur, v);
      if (n < 0) break;
      if (v >= 0 && this.stepMove[cur * 17 + v + 1].type === 'illusion') magic = true;
      out.push(n);
      if (this.sGoal[n]) { goal = true; break; }
      if (mark[n] === gen) { out.pop(); break; }
      mark[n] = gen;
      cur = n;
    }
    t = { ids: out, goal: goal, magic: magic, ill: ill };
    this.trajs[idx] = t;
    return t;
  };

  // Same, by state: {states, goal, magic} (magic: an illusion was used).
  Level.prototype.trajectory = function (s, v) {
    var i = this.id(s), t = v < 0 ? this.trajI(i, -1) : null;
    if (v >= 0) {
      var t0 = this.trajI(i, -1);
      t = (t0.ill & (1 << v)) ? this.trajI(i, v) : { ids: t0.ids, goal: t0.goal, magic: false };
    }
    var ss = this.sState;
    return { states: t.ids.map(function (j) { return ss[j]; }), goal: t.goal, magic: t.magic };
  };

  // Tap rotor r: quarter turn. Returns the new state, or null if not allowed
  // (the platform would hit the ball).
  Level.prototype.rotate = function (s, r, noRide) {
    var st = this.decode(s), R = this.rotors[r];
    var a = this.angle(st.cfg, r);
    var ncfg = st.cfg + (a === 3 ? -3 : 1) * this.swBase * Math.pow(4, r);
    var W = this.world(st.cfg), p = st.pos, piv = R.pivot;
    var nk = st.k, nd = st.d;
    if (W.rotorOf.get(st.k) === r) {
      if (noRide) return null;
      var q = rot90(p[0] - piv[0], p[2] - piv[2], 1);
      nk = key(piv[0] + q[0], p[1], piv[2] + q[1]); nd = (st.d + 1) & 3;
    } else {
      // a ball resting next to the platform at its height would be hit by it
      var dist = Math.sqrt((p[0] - piv[0]) * (p[0] - piv[0]) + (p[2] - piv[2]) * (p[2] - piv[2]));
      if (p[1] + 1 === piv[1] && dist < R.radius + 0.45) return null;
    }
    var q2 = unkey(nk);
    if (!this.world(ncfg).isTile(q2[0], q2[1], q2[2])) return null;
    return this.state(ncfg, nk, nd);
  };

  function rollWeight(v) { return v < 0 ? 1 : 2; }

  // Binary heap of (cost, id) pairs in two parallel arrays
  function Heap() { this.c = []; this.s = []; }
  Heap.prototype.push = function (c, s) {
    var C = this.c, S = this.s, i = C.length;
    C.push(c); S.push(s);
    while (i > 0) {
      var p = (i - 1) >> 1;
      if (C[p] <= c) break;
      C[i] = C[p]; S[i] = S[p]; i = p;
    }
    C[i] = c; S[i] = s;
  };
  Heap.prototype.pop = function () {
    var C = this.c, S = this.s, top = S[0];
    this.topC = C[0];
    var lc = C.pop(), ls = S.pop(), n = C.length;
    if (n) {
      var i = 0;
      while (true) {
        var l = 2 * i + 1, r = l + 1, m = -1, mc = lc;
        if (l < n && C[l] < mc) { m = l; mc = C[l]; }
        if (r < n && C[r] < mc) { m = r; mc = C[r]; }
        if (m < 0) break;
        C[i] = C[m]; S[i] = S[m]; i = m;
      }
      C[i] = lc; S[i] = ls;
    }
    return top;
  };

  // Cheapest way from state `from` to the goal. Actions: roll (with no view,
  // or a magic view) and stop anywhere along the way, or turn a rotor.
  // opts.noRotate: rotors are fixed; opts.noRide: the ball may not ride a
  // platform; opts.maxStates: give up beyond this many states.
  Level.prototype.solve = function (from, opts) {
    opts = opts || {};
    if (from === undefined) from = this.start;
    var src = this.id(from);
    var dist = [], prev = [], heap = new Heap(), count = 1;
    dist[src] = 0; heap.push(0, src);
    var best = null, bestPrev = null, maxStates = opts.maxStates || 400000;
    var self = this;
    function relax(t, nc, s, v) {
      var ids = t.ids;
      for (var j = 0; j < ids.length; j++) {
        var u = ids[j], od = dist[u];
        if (od === undefined || nc < od) {
          if (od === undefined) count++;
          dist[u] = nc; prev[u] = { from: s, type: 'roll', view: v, stop: u }; heap.push(nc, u);
        }
      }
    }
    while (heap.c.length) {
      var s = heap.pop(), c = heap.topC;
      if (c > dist[s]) continue;
      if (best !== null && c >= best) break;
      if (count > maxStates) return null;
      var t0 = this.trajI(s, -1);
      if (t0.goal) {
        if (best === null || c + 1 < best) { best = c + 1; bestPrev = { from: s, type: 'roll', view: -1, stop: -1 }; }
      } else relax(t0, c + 1, s, -1);
      var ill = t0.ill;
      if (ill) {
        for (var v = 0; v < NV; v++) {
          if (!(ill & (1 << v))) continue;
          var tv = this.trajI(s, v), nc = c + 2;
          if (!tv.magic) continue;
          if (tv.goal) {
            if (best === null || nc < best) { best = nc; bestPrev = { from: s, type: 'roll', view: v, stop: -1 }; }
            continue;
          }
          relax(tv, nc, s, v);
        }
      }
      if (!opts.noRotate) {
        for (var r = 0; r < this.nRot; r++) {
          var ts = this.rotate(this.sState[s], r, opts.noRide);
          if (ts === null) continue;
          var t2 = this.id(ts), nc2 = c + 1, od2 = dist[t2];
          if (od2 === undefined || nc2 < od2) {
            if (od2 === undefined) count++;
            dist[t2] = nc2; prev[t2] = { from: s, type: 'rotate', rotor: r, to: t2 }; heap.push(nc2, t2);
          }
        }
      }
    }
    if (best === null) return null;
    var planI = [bestPrev], cur = bestPrev.from;
    while (cur !== src) { var p = prev[cur]; planI.unshift(p); cur = p.from; }
    var ss = this.sState;
    var plan = planI.map(function (st) {
      if (st.type === 'rotate') return { from: ss[st.from], type: 'rotate', rotor: st.rotor, to: ss[st.to] };
      return { from: ss[st.from], type: 'roll', view: st.view, stop: st.stop < 0 ? -1 : ss[st.stop] };
    });
    // statistics
    var rolls = 0, magic = 0, rots = 0, views = new Set(), fams = new Set();
    plan.forEach(function (st) {
      if (st.type === 'rotate') rots++;
      else { rolls++; if (st.view >= 0) { magic++; views.add(st.view); fams.add(VIEW_FAMILY[st.view]); } }
    });
    // switches pressed on the way
    var last = planI[planI.length - 1], tr2 = this.trajI(last.from, last.view);
    var endState = ss[tr2.ids[tr2.ids.length - 1]];
    var mask = this.mask(this.decode(endState).cfg), pressedN = 0;
    for (var b = 0; b < this.nSw; b++) if (mask & (1 << b)) pressedN++;
    return {
      cost: best, plan: plan, actions: plan.length, rolls: rolls, magic: magic, rotations: rots,
      distinctViews: views.size, families: fams.size, pressed: pressedN, reach: count
    };
  };

  // ------------------------------------------------------------------ encoding
  var B36 = '0123456789abcdefghijklmnopqrstuvwxyz';
  function c36(n) { return B36[n]; }
  function d36(ch) { return B36.indexOf(ch); }
  function encCells(list) { return list.map(function (c) { return c36(c[0]) + c36(c[1]) + c36(c[2]) + c36(c[3]); }).join(''); }
  function decCells(s) { var out = []; for (var i = 0; i + 3 < s.length; i += 4) out.push([d36(s[i]), d36(s[i + 1]), d36(s[i + 2]), d36(s[i + 3])]); return out; }
  var SHAPE_NAMES = Object.keys(SHAPES);

  // header | static cells | switches | groups | rotors
  function encodeLevel(L) {
    var s = c36(L.start[0]) + c36(L.start[1]) + c36(L.start[2]) + c36(L.start[3]) + c36(L.goal[0]) + c36(L.goal[1]) + c36(L.goal[2]);
    s += '|' + encCells(L.cells);
    s += '|' + (L.switches || []).map(function (w) { return c36(w.pos[0]) + c36(w.pos[1]) + c36(w.pos[2]) + c36(w.group) + (w.gem ? '1' : '0'); }).join('');
    s += '|' + (L.groups || []).map(function (g) { return encCells(g.bridge) + '/' + encCells(g.gate); }).join(',');
    s += '|' + (L.rotors || []).map(function (r) { return c36(r.pivot[0]) + c36(r.pivot[1]) + c36(r.pivot[2]) + c36(r.a0 || 0) + c36(SHAPE_NAMES.indexOf(r.shape)); }).join('');
    return s;
  }
  function decodeLevel(str) {
    var p = str.split('|'), a = p[0];
    var L = {
      start: [d36(a[0]), d36(a[1]), d36(a[2]), d36(a[3])], goal: [d36(a[4]), d36(a[5]), d36(a[6])],
      cells: decCells(p[1] || ''), switches: [], groups: [], rotors: []
    };
    var sw = p[2] || '';
    for (var i = 0; i + 4 < sw.length; i += 5) L.switches.push({ pos: [d36(sw[i]), d36(sw[i + 1]), d36(sw[i + 2])], group: d36(sw[i + 3]), gem: sw[i + 4] === '1' });
    if (p[3]) p[3].split(',').forEach(function (g) { var q = g.split('/'); L.groups.push({ bridge: decCells(q[0] || ''), gate: decCells(q[1] || '') }); });
    var ro = p[4] || '';
    for (var j = 0; j + 4 < ro.length; j += 5) {
      var shape = SHAPE_NAMES[d36(ro[j + 4])];
      L.rotors.push({ pivot: [d36(ro[j]), d36(ro[j + 1]), d36(ro[j + 2])], a0: d36(ro[j + 3]), shape: shape, arms: SHAPES[shape] });
    }
    return L;
  }

  var api = {
    DIRS: DIRS, VIEWS: VIEWS, VIEW_FAMILY: VIEW_FAMILY, FAMILY_NAMES: FAMILY_NAMES, VIEW_K: VIEW_K, NV: NV,
    SHAPES: SHAPES, ROTOR_INSET: ROTOR_INSET, rotorRadius: rotorRadius, rot90: rot90,
    World: World, Level: Level, key: key, unkey: unkey,
    decodeLevel: decodeLevel, encodeLevel: encodeLevel
  };
  if (typeof module !== 'undefined' && module.exports) module.exports = api;
  else root.PX = api;
})(this);
