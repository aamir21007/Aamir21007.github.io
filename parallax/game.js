/* PARALLAX — game client: rendering, controls, ball movement, UI. */
(function () {
  'use strict';
  var DIRS = PX.DIRS, VIEWS = PX.VIEWS;
  var TOTAL = PX_LEVELS.length;
  var PI = Math.PI;

  // ---------------------------------------------------------------- palettes
  // Pack 1 uses the colours of the reference video; every pack of 100 levels
  // gets its own atmosphere.
  var PALETTES = [
    { bg: '#cac49a', block: '#ffe85e', ball: '#c8341c', ink: '#3b3620', accent: '#c8341c' },
    { bg: '#bfd8d2', block: '#ff9470', ball: '#3d4a8f', ink: '#20403a', accent: '#3d4a8f' },
    { bg: '#cdc5e3', block: '#86e3c8', ball: '#e2445c', ink: '#35304d', accent: '#e2445c' },
    { bg: '#2e3a52', block: '#ffd166', ball: '#ef476f', ink: '#f4f1e8', accent: '#ef476f' },
    { bg: '#f1d6d8', block: '#74c7f7', ball: '#f25c3b', ink: '#4a2f33', accent: '#f25c3b' },
    { bg: '#d6e0b6', block: '#f4a259', ball: '#5b3f8c', ink: '#39402a', accent: '#5b3f8c' },
    { bg: '#1e2b2f', block: '#ef6f86', ball: '#f6f2e8', ink: '#f2efe6', accent: '#ef6f86' },
    { bg: '#e4dac5', block: '#5ec4ab', ball: '#d9481f', ink: '#3f3828', accent: '#d9481f' },
    { bg: '#b7c4d6', block: '#ffe28a', ball: '#c22f4a', ink: '#27344a', accent: '#c22f4a' },
    { bg: '#111214', block: '#f1f1ee', ball: '#d8261c', ink: '#f1f1ee', accent: '#d8261c' }
  ];
  // colours for buttons (and what they control) and for gems
  var MARKS = ['#2f6fe0', '#8a46d6', '#0f9e8e', '#ee6a12', '#d8327f', '#3a9a3e'];

  // ---------------------------------------------------------------- storage
  var SAVE_KEY = 'parallax.save.v1';
  var save = { unlocked: 1, done: '', current: 1, sound: true };
  try { var s0 = JSON.parse(localStorage.getItem(SAVE_KEY)); if (s0) for (var k0 in s0) save[k0] = s0[k0]; } catch (e) { }
  // the levels were redesigned (v2): old per-level progress does not match the new levels
  if (save.version !== 2) {
    save.version = 2; save.done = '';
    save.unlocked = Math.max(1, Math.min(save.unlocked || 1, 60));
    save.current = Math.max(1, Math.min(save.current || 1, save.unlocked));
  }
  if (save.done.length < TOTAL) save.done = save.done + new Array(TOTAL - save.done.length + 1).join('0');
  var qs = new URLSearchParams(location.search);
  if (qs.get('unlock') === '1') save.unlocked = TOTAL;
  function persist() { try { localStorage.setItem(SAVE_KEY, JSON.stringify(save)); } catch (e) { } }
  function isDone(n) { return save.done.charAt(n - 1) === '1'; }
  function markDone(n) {
    save.done = save.done.substring(0, n - 1) + '1' + save.done.substring(n);
    if (n + 1 > save.unlocked) save.unlocked = Math.min(TOTAL, n + 1);
    persist();
  }

  // ---------------------------------------------------------------- three.js
  var canvas = document.getElementById('c');
  var renderer = new THREE.WebGLRenderer({ canvas: canvas, antialias: true, alpha: true });
  renderer.setPixelRatio(Math.min(2, window.devicePixelRatio || 1));
  renderer.setClearColor(0x000000, 0);
  var scene = new THREE.Scene();
  var camera = new THREE.OrthographicCamera(-1, 1, 1, -1, 0.1, 400);
  scene.add(new THREE.HemisphereLight(0xffffff, 0x887755, 1.6));
  var sun = new THREE.DirectionalLight(0xffffff, 1.6); sun.position.set(-3, 8, 5); scene.add(sun);

  var root = new THREE.Group(); scene.add(root);

  function srgbToLin(c) { return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }
  function hexRGB(hex) { var n = parseInt(hex.slice(1), 16); return [(n >> 16 & 255) / 255, (n >> 8 & 255) / 255, (n & 255) / 255]; }
  function mixRGB(a, b, t) { return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t]; }
  function col3(rgb) { return new THREE.Color().setRGB(rgb[0], rgb[1], rgb[2], THREE.SRGBColorSpace); }
  var LH = new THREE.Vector3(-0.55, 0, 0.83).normalize();
  function shade(base, n) {
    var s = 0.76 + 0.24 * n.y + 0.11 * (n.x * LH.x + n.z * LH.z);
    if (n.y < -0.5) s = 0.5;
    return [srgbToLin(Math.min(1, base[0] * s)), srgbToLin(Math.min(1, base[1] * s)), srgbToLin(Math.min(1, base[2] * s))];
  }
  function rampProfile(a) { return (1 - Math.cos(PI * a)) / 2; }

  // ---- geometry helper: faces shaded by orientation, baked into vertex colours ----
  function Geo() { this.pos = []; this.col = []; }
  Geo.prototype.tri = function (a, b, c, n, base) {
    var cc = shade(base, n);
    this.pos.push(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]);
    this.col.push(cc[0], cc[1], cc[2], cc[0], cc[1], cc[2], cc[0], cc[1], cc[2]);
  };
  Geo.prototype.quad = function (a, b, c, d, n, base) { this.tri(a, b, c, n, base); this.tri(a, c, d, n, base); };
  Geo.prototype.box = function (x0, x1, y0, y1, z0, z1, base) {
    var N = new THREE.Vector3();
    this.quad([x1, y0, z0], [x1, y1, z0], [x1, y1, z1], [x1, y0, z1], N.set(1, 0, 0), base);
    this.quad([x0, y0, z0], [x0, y0, z1], [x0, y1, z1], [x0, y1, z0], N.set(-1, 0, 0), base);
    this.quad([x0, y1, z0], [x0, y1, z1], [x1, y1, z1], [x1, y1, z0], N.set(0, 1, 0), base);
    this.quad([x0, y0, z0], [x1, y0, z0], [x1, y0, z1], [x0, y0, z1], N.set(0, -1, 0), base);
    this.quad([x0, y0, z1], [x1, y0, z1], [x1, y1, z1], [x0, y1, z1], N.set(0, 0, 1), base);
    this.quad([x0, y0, z0], [x0, y1, z0], [x1, y1, z0], [x1, y0, z0], N.set(0, 0, -1), base);
  };
  Geo.prototype.mesh = function (opts) {
    var g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(this.pos, 3));
    g.setAttribute('color', new THREE.Float32BufferAttribute(this.col, 3));
    var m = { vertexColors: true, side: THREE.DoubleSide };
    for (var k in (opts || {})) m[k] = opts[k];
    return new THREE.Mesh(g, new THREE.MeshBasicMaterial(m));
  };

  // ---- the fixed structure: blocks and ramps ----
  function buildStructure(world, base) {
    var G = new Geo();
    var tmpN = new THREE.Vector3();
    var FACES = [
      { n: [1, 0, 0], v: [[1, 0, 0], [1, 1, 0], [1, 1, 1], [1, 0, 1]] },
      { n: [-1, 0, 0], v: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]] },
      { n: [0, 1, 0], v: [[0, 1, 0], [0, 1, 1], [1, 1, 1], [1, 1, 0]] },
      { n: [0, -1, 0], v: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]] },
      { n: [0, 0, 1], v: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]] },
      { n: [0, 0, -1], v: [[0, 0, 0], [0, 1, 0], [1, 1, 0], [1, 0, 0]] }
    ];
    world.cells.forEach(function (c) {
      var x = c[0], y = c[1], z = c[2], t = c[3];
      if (t === 1) {
        FACES.forEach(function (F) {
          var nb = world.get(x + F.n[0], y + F.n[1], z + F.n[2]);
          if (nb === 1) return;
          if (nb >= 2) {
            var u = DIRS[nb - 2];
            if (F.n[1] === 1) return;                       // ramp sits on top of us
            if (F.n[0] === -u[0] && F.n[2] === -u[2] && F.n[1] === 0) return; // ramp's tall back side
          }
          var v = F.v.map(function (p) { return [x + p[0], y + p[1], z + p[2]]; });
          G.quad(v[0], v[1], v[2], v[3], tmpN.set(F.n[0], F.n[1], F.n[2]), base);
        });
      } else if (t >= 2) {
        var u = DIRS[t - 2], w = DIRS[(t - 1) & 3];
        var cx = x + 0.5, cz = z + 0.5;
        var P = function (a, b, h) { return [cx + u[0] * (a - 0.5) + w[0] * (b - 0.5), y + h, cz + u[2] * (a - 0.5) + w[2] * (b - 0.5)]; };
        var N = 14;
        for (var i = 0; i < N; i++) {
          var a0 = i / N, a1 = (i + 1) / N, h0 = rampProfile(a0), h1 = rampProfile(a1);
          var sl = (h1 - h0) / (a1 - a0);
          var n = new THREE.Vector3(-u[0] * sl, 1, -u[2] * sl).normalize();
          G.quad(P(a0, 0, h0), P(a1, 0, h1), P(a1, 1, h1), P(a0, 1, h0), n, base);
          G.quad(P(a0, 0, 0), P(a1, 0, 0), P(a1, 0, h1), P(a0, 0, h0), tmpN.set(-w[0], 0, -w[2]), base);
          G.quad(P(a0, 1, 0), P(a0, 1, h0), P(a1, 1, h1), P(a1, 1, 0), tmpN.set(w[0], 0, w[2]), base);
        }
        if (world.get(x + u[0], y, z + u[2]) !== 1) G.quad(P(1, 0, 0), P(1, 1, 0), P(1, 1, 1), P(1, 0, 1), tmpN.set(u[0], 0, u[2]), base);
        if (world.get(x, y - 1, z) !== 1) G.quad(P(0, 0, 0), P(1, 0, 0), P(1, 1, 0), P(0, 1, 0), tmpN.set(0, -1, 0), base);
      }
    });
    return G.mesh();
  }

  // ---- a turning platform: slim bars from the pivot, an axle and a turn arrow ----
  var REACH = { I3: 1, L: 1, T: 1, I5: 2 };
  function buildRotor(r, base, markCol) {
    var grp = new THREE.Group();
    grp.position.set(r.pivot[0] + 0.5, r.pivot[1], r.pivot[2] + 0.5);
    var G = new Geo(), w = 0.5 - PX.ROTOR_INSET, reach = REACH[r.shape];
    var slab = mixRGB(base, [1, 1, 1], 0.3);
    G.box(-w, w, 0.6, 1, -w, w, slab);
    r.arms.forEach(function (a) {
      if (Math.abs(a[0]) + Math.abs(a[1]) !== reach) return;
      var sx = Math.sign(a[0]), sz = Math.sign(a[1]), L = reach + w;
      if (sx) G.box(Math.min(0, sx * L), Math.max(0, sx * L), 0.6, 1, -w, w, slab);
      else G.box(-w, w, 0.6, 1, Math.min(0, sz * L), Math.max(0, sz * L), slab);
    });
    var body = G.mesh(); grp.add(body);
    // axle under the pivot
    var ax = new THREE.Mesh(new THREE.CylinderGeometry(0.12, 0.12, 0.75, 16), new THREE.MeshLambertMaterial({ color: col3(mixRGB(base, [0, 0, 0], 0.4)) }));
    ax.position.y = 0.3; grp.add(ax);
    // circular arrow on top, showing which way it turns
    var arrowMat = new THREE.MeshBasicMaterial({ color: markCol, side: THREE.DoubleSide, polygonOffset: true, polygonOffsetFactor: -3, polygonOffsetUnits: -3 });
    var t0 = 0.7, tl = 4.4, rm = 0.21;
    var ring = new THREE.RingGeometry(0.17, 0.25, 32, 1, t0, tl); ring.rotateX(-PI / 2);
    var ringM = new THREE.Mesh(ring, arrowMat); ringM.position.y = 1.004;
    var hp = [[(rm - 0.1) * Math.cos(t0), (rm - 0.1) * Math.sin(t0)], [(rm + 0.1) * Math.cos(t0), (rm + 0.1) * Math.sin(t0)], [rm * Math.cos(t0 - 0.55), rm * Math.sin(t0 - 0.55)]];
    var hg = new THREE.BufferGeometry();
    hg.setAttribute('position', new THREE.Float32BufferAttribute([hp[0][0], hp[0][1], 0, hp[1][0], hp[1][1], 0, hp[2][0], hp[2][1], 0], 3));
    hg.rotateX(-PI / 2);
    var head = new THREE.Mesh(hg, arrowMat); head.position.y = 1.004;
    var mark = new THREE.Group(); mark.add(ringM); mark.add(head); grp.add(mark);
    // invisible disc: an easy target for taps
    var hit = new THREE.Mesh(new THREE.CircleGeometry(PX.rotorRadius(r.arms) + 0.15, 24).rotateX(-PI / 2), new THREE.MeshBasicMaterial({ visible: false, side: THREE.DoubleSide }));
    hit.position.y = 1.0; grp.add(hit);
    grp.userData = { body: body, hit: hit, mark: mark };
    return grp;
  }

  function makePin() {
    var pts = [[0, 0], [0.085, 0], [0.11, 0.06], [0.13, 0.17], [0.125, 0.25], [0.095, 0.34], [0.06, 0.41], [0.052, 0.46],
      [0.062, 0.52], [0.064, 0.57], [0.05, 0.62], [0.025, 0.65], [0, 0.66]].map(function (p) { return new THREE.Vector2(p[0], p[1]); });
    var m = new THREE.Mesh(new THREE.LatheGeometry(pts, 28), new THREE.MeshLambertMaterial({ color: '#fbfaf5' }));
    var stripe = new THREE.Mesh(new THREE.CylinderGeometry(0.058, 0.056, 0.035, 24, 1, true), new THREE.MeshLambertMaterial({ color: '#c8341c' }));
    stripe.position.y = 0.455;
    var grp = new THREE.Group(); grp.add(m); grp.add(stripe);
    return grp;
  }

  function makeArrow(color) {
    var s = new THREE.Shape();
    s.moveTo(0.26, 0); s.lineTo(0.02, 0.2); s.lineTo(0.02, 0.08); s.lineTo(-0.24, 0.08);
    s.lineTo(-0.24, -0.08); s.lineTo(0.02, -0.08); s.lineTo(0.02, -0.2); s.lineTo(0.26, 0);
    var g = new THREE.ShapeGeometry(s); g.rotateX(-PI / 2);
    return new THREE.Mesh(g, new THREE.MeshBasicMaterial({ color: color, transparent: true, opacity: 0.85, depthWrite: false,
      polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2 }));
  }

  // ---------------------------------------------------------------- state
  var level = 0, LV = null, data = null, palette = PALETTES[0], marks = MARKS;
  var structMesh = null, ballMesh = null, ballShadow = null, pin = null, arrow = null, ringMesh = null;
  var dynGroup = null;           // rotors, bridges, gates, buttons, gems
  var rotorObjs = [], groupObjs = [], switchObjs = [], hitList = [];
  var glowGroup = new THREE.Group(); scene.add(glowGroup);
  var particles = [], anims = [];
  var center = new THREE.Vector3(), radius = 5;
  var BALL_R = 0.2;
  var gemTotal = 0;

  var cam = { yaw: 0.5, pitch: 0.9, vy: 0, vp: 0, zoom: 1, target: null, dragging: false, aligned: -1 };
  var ball = { s: 0, tile: [0, 0, 0], dir: 0, rolling: false, move: null, dist: 0, speed: 0, stopReq: false, view: -1, won: false };
  var input = { locked: false, turning: false };
  var hint = null;  // the step the last hint asked for

  function topOf(t) { return new THREE.Vector3(t[0] + 0.5, t[1] + 1, t[2] + 0.5); }

  function disposeObj(o) {
    if (!o) return;
    o.traverse(function (c) { if (c.geometry) c.geometry.dispose(); if (c.material) c.material.dispose(); });
    if (o.parent) o.parent.remove(o);
  }
  function anim(dur, fn, done) { anims.push({ t0: performance.now(), dur: dur, fn: fn, done: done }); }
  function smooth(a) { return a * a * (3 - 2 * a); }

  function setPalette(p) {
    palette = p;
    var rs = document.documentElement.style;
    rs.setProperty('--bg', p.bg); rs.setProperty('--ink', p.ink); rs.setProperty('--accent', p.accent);
    var light = hexRGB(p.bg); var lum = light[0] * 0.3 + light[1] * 0.59 + light[2] * 0.11;
    rs.setProperty('--card', lum < 0.4 ? 'rgba(255,255,255,.14)' : 'rgba(255,255,255,.92)');
    document.querySelector('meta[name=theme-color]').setAttribute('content', p.bg);
    // button/gem colours that stand out best against this pack
    var dist = function (a, b) { var x = hexRGB(a), y = hexRGB(b); return Math.hypot(x[0] - y[0], x[1] - y[1], x[2] - y[2]); };
    var sc = function (c) { return Math.min(dist(c, p.bg), dist(c, p.block) * 1.2, dist(c, p.ball)); };
    marks = MARKS.slice().sort(function (a, b) { return sc(b) - sc(a); });
    rs.setProperty('--gem', marks[0]);
  }

  function cfgNow() { return LV.decode(ball.s).cfg; }
  function isGemGroup(g) { return data.switches.some(function (w) { return w.group === g && w.gem; }); }
  function groupColor(g) {
    if (isGemGroup(g)) return marks[0];
    var n = 0; for (var i = 0; i < g; i++) if (!isGemGroup(i)) n++;
    return marks[1 + (n % (marks.length - 1))];
  }

  // ---- rotors, bridges, gates, buttons and gems ----
  function buildDynamic() {
    disposeObj(dynGroup);
    dynGroup = new THREE.Group(); root.add(dynGroup);
    rotorObjs = []; groupObjs = []; switchObjs = []; hitList = [];
    var base = hexRGB(palette.block);
    data.rotors.forEach(function (spec, i) {
      var o = buildRotor(spec, base, col3(hexRGB(palette.accent)));
      o.rotation.y = -spec.a0 * PI / 2;
      o.userData.index = i; o.userData.angle = spec.a0;
      o.userData.hit.userData.rotor = i; o.userData.body.userData.rotor = i;
      hitList.push(o.userData.hit, o.userData.body);
      dynGroup.add(o); rotorObjs.push(o);
    });
    data.groups.forEach(function (g, gi) {
      var gc = hexRGB(groupColor(gi));
      var obj = { bridges: [], gates: [], active: false };
      g.bridge.forEach(function (c) {
        // the bridge (hidden until its button is pressed) and a dashed outline of where it will appear
        var G = new Geo();
        G.box(0, 1, 0, 1, 0, 1, mixRGB(base, gc, 0.3));
        var m = G.mesh({ transparent: true, opacity: 1 });
        m.position.set(c[0], c[1], c[2]); m.visible = false;
        var ln = new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.BoxGeometry(0.96, 0.96, 0.96)),
          new THREE.LineDashedMaterial({ color: col3(gc), dashSize: 0.09, gapSize: 0.07 }));
        ln.computeLineDistances();
        ln.position.set(c[0] + 0.5, c[1] + 0.5, c[2] + 0.5);
        dynGroup.add(m); dynGroup.add(ln);
        obj.bridges.push({ mesh: m, line: ln, cell: c });
      });
      g.gate.forEach(function (c) {
        var gemCase = isGemGroup(gi);
        var gg = new THREE.Group();
        gg.add(new THREE.Mesh(new THREE.BoxGeometry(0.92, 0.94, 0.92), new THREE.MeshBasicMaterial({ color: col3(gemCase ? mixRGB(gc, [1, 1, 1], 0.55) : gc), transparent: true, opacity: gemCase ? 0.3 : 0.5, depthWrite: false })));
        gg.add(new THREE.LineSegments(new THREE.EdgesGeometry(new THREE.BoxGeometry(0.92, 0.94, 0.92)), new THREE.LineBasicMaterial({ color: col3(mixRGB(gc, [0, 0, 0], 0.25)), transparent: true, opacity: 0.95 })));
        if (!gemCase) {
          // two stripes, so it reads as a gate
          [0.3, 0.62].forEach(function (yy) {
            var st = new THREE.Mesh(new THREE.BoxGeometry(0.94, 0.07, 0.94), new THREE.MeshBasicMaterial({ color: col3(mixRGB(gc, [1, 1, 1], 0.35)), transparent: true, opacity: 0.8, depthWrite: false }));
            st.position.y = yy - 0.47; gg.add(st);
          });
        }
        gg.position.set(c[0] + 0.5, c[1] + 0.47, c[2] + 0.5);
        gg.traverse(function (ch) { ch.renderOrder = 3; });
        dynGroup.add(gg);
        obj.gates.push({ obj: gg, cell: c, gemCase: gemCase });
      });
      groupObjs.push(obj);
    });
    gemTotal = 0;
    data.switches.forEach(function (w) {
      var gc = col3(hexRGB(groupColor(w.group)));
      var o;
      if (w.gem) {
        gemTotal++;
        o = new THREE.Mesh(new THREE.OctahedronGeometry(0.16, 0), new THREE.MeshLambertMaterial({ color: gc, emissive: gc, emissiveIntensity: 0.35 }));
      } else {
        o = new THREE.Group();
        var baseRing = new THREE.Mesh(new THREE.CylinderGeometry(0.33, 0.35, 0.04, 28), new THREE.MeshLambertMaterial({ color: col3(mixRGB(hexRGB(palette.block), [0, 0, 0], 0.3)) }));
        baseRing.position.y = 0.02;
        var cap = new THREE.Mesh(new THREE.CylinderGeometry(0.25, 0.27, 0.09, 28), new THREE.MeshLambertMaterial({ color: gc }));
        cap.position.y = 0.075;
        o.add(baseRing); o.add(cap); o.userData.cap = cap;
      }
      o.userData.sw = w;
      dynGroup.add(o); switchObjs.push(o);
    });
  }

  // put every moving part back where the level starts
  function resetDynamic() {
    rotorObjs.forEach(function (o, i) { o.userData.angle = data.rotors[i].a0; o.rotation.y = -data.rotors[i].a0 * PI / 2; o.userData.glow = false; });
    groupObjs.forEach(function (g) {
      g.active = false;
      g.bridges.forEach(function (b) { b.mesh.visible = false; b.mesh.position.y = b.cell[1]; b.mesh.material.opacity = 1; b.line.visible = true; });
      g.gates.forEach(function (q) { q.obj.visible = true; q.obj.scale.set(1, 1, 1); q.obj.position.y = q.cell[1] + 0.47; setOpacity(q.obj, 1); });
    });
    switchObjs.forEach(function (o) {
      var w = o.userData.sw;
      o.userData.pressed = false; o.visible = true;
      if (w.gem) { o.scale.set(1, 1.35, 1); o.position.set(w.pos[0] + 0.5, w.pos[1] + 1.42, w.pos[2] + 0.5); }
      else { o.position.set(w.pos[0] + 0.5, w.pos[1] + 1, w.pos[2] + 0.5); o.userData.cap.scale.y = 1; o.userData.cap.position.y = 0.075; }
    });
    updateGems();
  }
  function setOpacity(obj, f) {
    obj.traverse(function (c) {
      if (c.material) { if (c.userData.op === undefined) c.userData.op = c.material.opacity; c.material.opacity = c.userData.op * f; }
    });
  }

  // the ball arrived on switch i: press it, then open/raise whatever that completes
  function pressSwitch(i, cfgBefore) {
    var o = switchObjs[i], w = o.userData.sw;
    o.userData.pressed = true;
    if (w.gem) {
      SFX.gem(); if (navigator.vibrate) navigator.vibrate(10);
      var y0 = o.position.y;
      anim(420, function (t) { o.position.y = y0 + t * 0.6; var s = Math.max(0.01, 1 - t); o.scale.set(s, s * 1.35, s); }, function () { o.visible = false; });
      burst(o.position.clone(), [groupColor(w.group), '#ffffff'], 12, 0.6);
    } else {
      SFX.press(); if (navigator.vibrate) navigator.vibrate(12);
      var cap = o.userData.cap;
      anim(160, function (t) { cap.scale.y = 1 - 0.7 * t; cap.position.y = 0.075 - 0.032 * t; });
    }
    updateGems();
    var cfg = cfgNow();
    data.groups.forEach(function (g, gi) {
      if (LV.groupActive(cfg, gi) && !LV.groupActive(cfgBefore, gi)) activateGroup(gi);
    });
  }
  function activateGroup(gi) {
    var g = groupObjs[gi];
    g.active = true;
    if (g.bridges.length) SFX.rise(); else SFX.open();
    g.bridges.forEach(function (b, j) {
      b.line.visible = false; b.mesh.visible = true;
      var y = b.cell[1];
      anim(380 + j * 90, function (t) { var e = smooth(t); b.mesh.position.y = y - 0.6 * (1 - e); b.mesh.material.opacity = e; });
    });
    g.gates.forEach(function (q) {
      var y = q.cell[1] + 0.47;
      anim(480, function (t) {
        var e = smooth(t);
        if (q.gemCase) { q.obj.position.y = y + e * 0.9; setOpacity(q.obj, 1 - e); }
        else { q.obj.scale.y = Math.max(0.01, 1 - e); q.obj.position.y = y - 0.47 * e; setOpacity(q.obj, 1 - 0.6 * e); }
      }, function () { q.obj.visible = false; });
    });
  }
  function updateGems() {
    var el = document.getElementById('gems');
    if (!gemTotal) { el.classList.remove('on'); return; }
    var got = 0;
    switchObjs.forEach(function (o) { if (o.userData.sw.gem && o.userData.pressed) got++; });
    el.innerHTML = '<i></i>' + got + ' / ' + gemTotal;
    el.classList.add('on');
  }

  function loadLevel(n, instant) {
    n = Math.max(1, Math.min(TOTAL, n));
    var go = function () {
      level = n; save.current = n; persist();
      data = PX.decodeLevel(PX_LEVELS[n - 1]);
      LV = new PX.Level(data);
      clearHint(); hideHintPanel();
      setPalette(PALETTES[Math.floor((n - 1) / 100) % PALETTES.length]);
      [structMesh, ballMesh, ballShadow, pin, arrow, ringMesh].forEach(disposeObj);
      particles.forEach(function (p) { disposeObj(p.m); }); particles = []; anims = [];
      var base = hexRGB(palette.block);
      structMesh = buildStructure(new PX.World(data.cells), base); root.add(structMesh);
      buildDynamic();
      // bounds (moving parts included)
      var box = new THREE.Box3(), V = THREE.Vector3;
      var addCell = function (c, top) { box.expandByPoint(new V(c[0], c[1], c[2])); box.expandByPoint(new V(c[0] + 1, c[1] + (top || 1.7), c[2] + 1)); };
      data.cells.forEach(function (c) { addCell(c); });
      data.groups.forEach(function (g) { g.bridge.forEach(function (c) { addCell(c); }); g.gate.forEach(function (c) { addCell(c, 1); }); });
      data.rotors.forEach(function (r) {
        var q = REACH[r.shape] + 0.4;
        box.expandByPoint(new V(r.pivot[0] + 0.5 - q, r.pivot[1] - 0.2, r.pivot[2] + 0.5 - q));
        box.expandByPoint(new V(r.pivot[0] + 0.5 + q, r.pivot[1] + 1.7, r.pivot[2] + 0.5 + q));
      });
      box.getCenter(center); radius = Math.max(3, box.getSize(new V()).length() / 2);
      levelBox = box;
      fitPts = fitPoints();
      fitView();
      // ball
      ballMesh = new THREE.Mesh(new THREE.SphereGeometry(BALL_R, 32, 20), new THREE.MeshLambertMaterial({ color: palette.ball }));
      ballMesh.renderOrder = 5;
      root.add(ballMesh);
      ballShadow = new THREE.Mesh(new THREE.CircleGeometry(BALL_R * 0.95, 24).rotateX(-PI / 2),
        new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: 0.16, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -3, polygonOffsetUnits: -3 }));
      root.add(ballShadow);
      pin = makePin(); pin.position.copy(topOf(data.goal)); root.add(pin);
      // engraved start arrow and goal ring
      var dark = hexRGB(palette.block).map(function (v) { return v * 0.78; });
      arrow = makeArrow(col3(dark));
      arrow.position.copy(topOf(data.start)); arrow.position.y += 0.002;
      var d = DIRS[data.start[3]]; arrow.rotation.y = Math.atan2(-d[2], d[0]);
      root.add(arrow);
      ringMesh = new THREE.Mesh(new THREE.RingGeometry(0.2, 0.3, 32).rotateX(-PI / 2),
        new THREE.MeshBasicMaterial({ color: col3(dark), transparent: true, opacity: 0.6, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2 }));
      ringMesh.position.copy(topOf(data.goal)); ringMesh.position.y += 0.002; root.add(ringMesh);
      resetBall();
      // starting camera: an ordinary angle, well away from every lined-up view
      cam.yaw = PI / 8 + ((n * 7) % 4) * PI / 2; cam.pitch = 0.7; cam.vy = cam.vp = 0; cam.zoom = 1; cam.target = null; cam.aligned = -1;
      updateAligned();
      updateHud();
      resize();
      showTutorial();
    };
    if (instant) { go(); fadeIn(); }
    else { fadeOut(function () { go(); fadeIn(); }); }
  }

  function resetBall() {
    ball.s = LV.start; ball.tile = data.start.slice(0, 3); ball.dir = data.start[3];
    ball.rolling = false; ball.move = null; ball.stopReq = false; ball.won = false; ball.speed = 0;
    input.turning = false;
    resetDynamic();
    ballMesh.position.copy(topOf(ball.tile)); ballMesh.position.y += BALL_R;
    ballMesh.quaternion.identity();
    ballMesh.visible = true;
    ballMesh.material.depthTest = true; ballShadow.visible = true;
    placeShadow(topOf(ball.tile));
    if (pin) { pin.position.copy(topOf(data.goal)); pin.quaternion.identity(); pin.visible = true; pin.userData.anim = null; }
    SFX.roll(0);
    setRollIcon();
  }

  // ---------------------------------------------------------------- fades
  var fadeEl = document.getElementById('fade');
  function fadeOut(cb) { fadeEl.style.opacity = 1; setTimeout(cb, 330); }
  function fadeIn() { requestAnimationFrame(function () { fadeEl.style.opacity = 0; }); }

  // ---------------------------------------------------------------- camera
  function dirVec(yaw, pitch) { return new THREE.Vector3(Math.sin(yaw) * Math.cos(pitch), Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)); }
  var MAGIC = VIEWS.map(function (v) { return new THREE.Vector3(v[0], v[1], v[2]).normalize(); });
  function nearestMagic() {
    var d = dirVec(cam.yaw, cam.pitch), best = -1, ba = 9;
    for (var i = 0; i < MAGIC.length; i++) {
      var a = Math.acos(Math.max(-1, Math.min(1, d.dot(MAGIC[i]))));
      if (a < ba) { ba = a; best = i; }
    }
    return { i: best, ang: ba };
  }
  function magicYawPitch(i) {
    var v = VIEWS[i];
    var yaw = Math.atan2(v[0], v[2]), pitch = Math.atan2(v[1], Math.hypot(v[0], v[2]));
    while (yaw - cam.yaw > PI) yaw -= 2 * PI;
    while (yaw - cam.yaw < -PI) yaw += 2 * PI;
    return { yaw: yaw, pitch: pitch };
  }
  // the closest ordinary angle (not lined up with anything)
  function plainYawPitch() {
    return { yaw: Math.round((cam.yaw - PI / 8) / (PI / 4)) * (PI / 4) + PI / 8, pitch: 0.7 };
  }
  var SNAP_ANGLE = 8.5 * PI / 180;
  function trySnap() {
    var m = nearestMagic();
    if (m.ang < SNAP_ANGLE) { cam.target = magicYawPitch(m.i); cam.target.view = m.i; return true; }
    return false;
  }
  function setAligned(v) {
    if (v !== cam.aligned) {
      cam.aligned = v;
      if (v >= 0) { SFX.snap(); if (navigator.vibrate) navigator.vibrate(12); }
      updateAligned();
    }
  }
  function updateAligned() {
    document.getElementById('aligned').classList.toggle('on', cam.aligned >= 0);
    updateStatus();
  }

  function updateCamera(dt) {
    if (cam.target) {
      var k = 1 - Math.exp(-dt * 13);
      cam.yaw += (cam.target.yaw - cam.yaw) * k;
      cam.pitch += (cam.target.pitch - cam.pitch) * k;
      if (Math.abs(cam.target.yaw - cam.yaw) < 0.0005 && Math.abs(cam.target.pitch - cam.pitch) < 0.0005) {
        cam.yaw = cam.target.yaw; cam.pitch = cam.target.pitch;
        var v = cam.target.view; var cb = cam.target.cb;
        cam.target = null;
        setAligned(v === undefined ? -1 : v);
        if (cb) cb();
      }
    } else if (!cam.dragging && (Math.abs(cam.vy) > 0.0001 || Math.abs(cam.vp) > 0.0001)) {
      cam.yaw += cam.vy * dt; cam.pitch += cam.vp * dt;
      var damp = Math.exp(-dt * 5.5);
      cam.vy *= damp; cam.vp *= damp;
      clampPitch();
      if (Math.abs(cam.vy) < 0.12 && Math.abs(cam.vp) < 0.12) { cam.vy = cam.vp = 0; trySnap(); }
    }
    var d = dirVec(cam.yaw, cam.pitch);
    camera.position.copy(center).addScaledVector(d, radius + 40);
    camera.quaternion.setFromEuler(new THREE.Euler(-cam.pitch, cam.yaw, 0, 'YXZ'));
    camera.near = 0.1; camera.far = radius * 2 + 90;
    var aspect = window.innerWidth / window.innerHeight;
    var hh = fitHalf / cam.zoom, hw = hh * aspect;
    camera.left = -hw; camera.right = hw; camera.top = hh * (1 - fitShift); camera.bottom = -hh * (1 + fitShift);
    camera.updateProjectionMatrix();
  }
  // One zoom level per level, so the structure fits the screen from every
  // angle. It is measured on the blocks themselves (not their bounding box),
  // so loose structures are not shown smaller than they need to be.
  var levelBox = null, fitHalf = 6, fitShift = 0, fitPts = [];
  function fitPoints() {
    var pts = [], seen = {};
    var add = function (x, y, z) { var k = x + ',' + y + ',' + z; if (seen[k]) return; seen[k] = 1; pts.push(new THREE.Vector3(x, y, z)); };
    var cell = function (c, top) {
      for (var i = 0; i < 8; i++) add(c[0] + (i & 1), c[1] + (i & 2 ? top : 0), c[2] + (i & 4 ? 1 : 0));
    };
    data.cells.forEach(function (c) { cell(c, 1); });
    [data.start, data.goal].forEach(function (c) { cell(c, 1.75); });
    data.groups.forEach(function (g) { g.bridge.forEach(function (c) { cell(c, 1); }); g.gate.forEach(function (c) { cell(c, 1); }); });
    data.rotors.forEach(function (r) {
      var q = REACH[r.shape] + 0.4;
      for (var i = 0; i < 8; i++) add(r.pivot[0] + 0.5 + (i & 1 ? q : -q), r.pivot[1] + (i & 2 ? 1.4 : -0.1), r.pivot[2] + 0.5 + (i & 4 ? q : -q));
    });
    return pts.map(function (p) { return p.sub(center); });
  }
  function fitView() {
    if (!levelBox) return;
    var W = window.innerWidth, H = window.innerHeight;
    var nx = 1, ny = 1, q = new THREE.Quaternion(), e = new THREE.Euler(), rx = new THREE.Vector3(), ry = new THREE.Vector3();
    for (var yi = 0; yi < 16; yi++) for (var pi = 0; pi <= 5; pi++) {
      var yaw = yi * PI / 8, pitch = 0.06 + pi * (PI / 2 - 0.08) / 5;
      q.setFromEuler(e.set(-pitch, yaw, 0, 'YXZ'));
      rx.set(1, 0, 0).applyQuaternion(q); ry.set(0, 1, 0).applyQuaternion(q);
      for (var c = 0; c < fitPts.length; c++) {
        var p = fitPts[c];
        nx = Math.max(nx, Math.abs(p.dot(rx))); ny = Math.max(ny, Math.abs(p.dot(ry)));
      }
    }
    // keep the structure clear of the buttons at the top and the bottom
    var topR = 92, botR = 150;
    var usableH = Math.max(H * 0.45, H - topR - botR), usableW = Math.max(W * 0.8, W - 24);
    fitHalf = Math.max(ny * H / usableH, nx * H / usableW) * 1.02;
    fitShift = Math.min(0.2, (botR - topR) / H);
  }
  function clampPitch() { cam.pitch = Math.max(0.06, Math.min(PI / 2 - 0.02, cam.pitch)); }

  // ---------------------------------------------------------------- input
  var pointers = new Map(), lastMove = 0, pinchD = 0, tap = null;
  canvas.addEventListener('pointerdown', function (e) {
    SFX.init();
    canvas.setPointerCapture(e.pointerId);
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    tap = pointers.size === 1 ? { id: e.pointerId, t: performance.now(), moved: 0 } : null;
    if (pointers.size === 2) { var p = Array.from(pointers.values()); pinchD = Math.hypot(p[0].x - p[1].x, p[0].y - p[1].y); }
    if (ball.rolling || input.locked) return;
    cam.dragging = true; cam.target = null; cam.vy = cam.vp = 0; lastMove = performance.now();
  });
  canvas.addEventListener('pointermove', function (e) {
    var p = pointers.get(e.pointerId); if (!p) return;
    var dx = e.clientX - p.x, dy = e.clientY - p.y;
    p.x = e.clientX; p.y = e.clientY;
    if (tap && tap.id === e.pointerId) tap.moved += Math.abs(dx) + Math.abs(dy);
    if (pointers.size === 2) {
      var q = Array.from(pointers.values()); var d = Math.hypot(q[0].x - q[1].x, q[0].y - q[1].y);
      if (pinchD > 0) cam.zoom = Math.max(0.6, Math.min(3, cam.zoom * d / pinchD));
      pinchD = d; return;
    }
    if (ball.rolling && tap && tap.moved > 10 && !tap.warned) { tap.warned = true; flashStatus(); }
    if (!cam.dragging || ball.rolling || input.locked) return;
    var now = performance.now(), dt = Math.max(1, now - lastMove) / 1000; lastMove = now;
    var s = 0.0085;
    cam.yaw -= dx * s; cam.pitch += dy * s; clampPitch();
    cam.vy = cam.vy * 0.5 + (-dx * s / dt) * 0.5; cam.vp = cam.vp * 0.5 + (dy * s / dt) * 0.5;
    if (Math.abs(dx) + Math.abs(dy) > 0.5) setAligned(-1);
  });
  function up(e) {
    var wasTap = tap && tap.id === e.pointerId && tap.moved < 9 && performance.now() - tap.t < 450 && pointers.size === 1;
    var tx = e.clientX, ty = e.clientY;
    pointers.delete(e.pointerId);
    if (pointers.size < 2) pinchD = 0;
    if (wasTap) { tap = null; onTap(tx, ty); }
    if (!cam.dragging) return;
    if (pointers.size > 0) return;
    cam.dragging = false;
    if (performance.now() - lastMove > 90) { cam.vy = cam.vp = 0; }
    var lim = 7; cam.vy = Math.max(-lim, Math.min(lim, cam.vy)); cam.vp = Math.max(-lim, Math.min(lim, cam.vp));
    if (Math.abs(cam.vy) < 0.12 && Math.abs(cam.vp) < 0.12) trySnap();
  }
  canvas.addEventListener('pointerup', up);
  canvas.addEventListener('pointercancel', function (e) { tap = null; up(e); });
  canvas.addEventListener('wheel', function (e) { e.preventDefault(); cam.zoom = Math.max(0.6, Math.min(3, cam.zoom * Math.exp(-e.deltaY * 0.001))); }, { passive: false });
  window.addEventListener('keydown', function (e) {
    if (e.code === 'Space' || e.code === 'Enter') { e.preventDefault(); onRoll(); }
    if (e.key === 'r') restart();
  });

  // ---- tapping a turning platform ----
  var raycaster = new THREE.Raycaster(), ndc = new THREE.Vector2();
  function onTap(x, y) {
    if (!hitList.length || ball.won || input.locked) return;
    ndc.set(x / window.innerWidth * 2 - 1, -(y / window.innerHeight) * 2 + 1);
    raycaster.setFromCamera(ndc, camera);
    var hits = raycaster.intersectObjects(hitList, false);
    if (!hits.length) return;
    if (ball.rolling) { flashStatus(); return; }
    turnRotor(hits[0].object.userData.rotor);
  }
  function turnRotor(r) {
    if (input.turning || ball.rolling || ball.won || input.locked) return false;
    SFX.init();
    var o = rotorObjs[r];
    var next = LV.rotate(ball.s, r);
    if (next === null) {
      // the ball is in the way
      SFX.blocked();
      var a = o.rotation.y;
      anim(260, function (t) { o.rotation.y = a + Math.sin(t * PI * 3) * 0.06 * (1 - t); }, function () { o.rotation.y = a; });
      showToastShort('The ball is in the way');
      return false;
    }
    hideTip();
    input.turning = true;
    SFX.rotate(); if (navigator.vibrate) navigator.vibrate(10);
    var st = LV.decode(ball.s);
    var riding = LV.world(st.cfg).rotorOf.get(st.k) === r;
    var a0 = o.userData.angle, piv = new THREE.Vector3(data.rotors[r].pivot[0] + 0.5, 0, data.rotors[r].pivot[2] + 0.5);
    var bp0 = ballMesh.position.clone(), q0 = ballMesh.quaternion.clone(), yAxis = new THREE.Vector3(0, 1, 0);
    anim(300, function (t) {
      var e = smooth(t);
      o.rotation.y = -(a0 + e) * PI / 2;
      if (riding) {
        var th = -e * PI / 2, dx = bp0.x - piv.x, dz = bp0.z - piv.z, c = Math.cos(th), s = Math.sin(th);
        ballMesh.position.set(piv.x + dx * c + dz * s, bp0.y, piv.z - dx * s + dz * c);
        ballMesh.quaternion.copy(q0).premultiply(new THREE.Quaternion().setFromAxisAngle(yAxis, th));
        placeShadow(new THREE.Vector3(ballMesh.position.x, bp0.y - BALL_R, ballMesh.position.z));
      }
    }, function () {
      o.userData.angle = (a0 + 1) & 3;
      o.rotation.y = -o.userData.angle * PI / 2;
      ball.s = next;
      var ns = LV.decode(next);
      ball.tile = ns.pos; ball.dir = ns.d;
      ballMesh.position.copy(topOf(ball.tile)); ballMesh.position.y += BALL_R;
      placeShadow(topOf(ball.tile));
      input.turning = false;
      afterAction('rotate', r);
    });
    return true;
  }

  // ---------------------------------------------------------------- ball movement
  var SPEED = 3.4; // tiles per second

  function planMove(m) {
    var A = topOf(ball.tile), h = DIRS[m.dir];
    var hv = new THREE.Vector3(h[0], 0, h[2]);
    var mv = { m: m, len: 1, from: A };
    if (m.type === 'roll') {
      var B = topOf(m.to);
      mv.len = 1; mv.pos = function (u) { return A.clone().lerp(B, u); }; mv.surf = mv.pos;
    } else if (m.type === 'rampUp' || m.type === 'rampDown') {
      var upw = m.type === 'rampUp';
      mv.len = 2.15;
      mv.pos = function (u) {
        var s = u * 2, p = A.clone().addScaledVector(hv, s), hgt;
        if (s < 0.5) hgt = 0; else if (s > 1.5) hgt = 1; else hgt = rampProfile(s - 0.5);
        p.y += upw ? hgt : -hgt;
        return p;
      };
      mv.surf = mv.pos;
    } else if (m.type === 'illusion') {
      var d = VIEWS[m.view], off = new THREE.Vector3(d[0] * m.k, d[1] * m.k, d[2] * m.k);
      mv.len = 1;
      mv.pos = function (u) { var p = A.clone().addScaledVector(hv, u); if (u >= 0.5) p.add(off); return p; };
      mv.surf = mv.pos;
      mv.illusion = true;
    } else if (m.type === 'drop') {
      var B2 = topOf(m.to), dh = A.y - B2.y, g = 26;
      var tEdge = 0.5 / SPEED, tFall = Math.sqrt(2 * dh / g);
      var total = Math.max(1 / SPEED, tEdge + tFall);
      mv.len = total * SPEED;
      mv.pos = function (u) {
        var t = u * total, x = Math.min(1, t * SPEED);
        var p = A.clone().addScaledVector(hv, x);
        if (t > tEdge) p.y = Math.max(B2.y, A.y - 0.5 * g * (t - tEdge) * (t - tEdge));
        return p;
      };
      mv.surf = function (u) { var t = u * total, x = Math.min(1, t * SPEED); var p = A.clone().addScaledVector(hv, x); p.y = x < 0.5 ? A.y : B2.y; return p; };
      mv.drop = true;
    }
    mv.dir = hv;
    return mv;
  }

  function placeShadow(p) { ballShadow.position.set(p.x, p.y + 0.004, p.z); }

  function startRoll(view) {
    ball.view = view; ball.rolling = true; ball.stopReq = false; ball.speed = 0.25;
    SFX.start();
    setRollIcon();
    nextMove();
  }
  function nextMove() {
    var r = LV.step(ball.s, ball.view);
    if (!r) { endRoll(); SFX.bounce(); return; }
    var m = r.m;
    if (m.dir === ((ball.dir + 2) & 3)) SFX.bounce();
    ball.move = planMove(m); ball.move.next = r.next; ball.dist = 0;
    if (m.type === 'rampUp') SFX.ramp(true);
    if (m.type === 'rampDown') SFX.ramp(false);
  }
  function endRoll() {
    ball.rolling = false; ball.move = null; ball.stopReq = false; ball.speed = 0;
    SFX.roll(0); setRollIcon(); updateStatus();
    afterAction('stop');
  }

  function updateBall(dt) {
    if (!ball.rolling || !ball.move) return;
    var mv = ball.move;
    var remaining = mv.len - ball.dist;
    var target = 1;
    if (ball.stopReq) target = Math.max(0.28, Math.min(1, Math.sqrt(remaining * 1.6)));
    ball.speed += (target - ball.speed) * (1 - Math.exp(-dt * (ball.stopReq ? 12 : 4)));
    var step = SPEED * ball.speed * dt;
    ball.dist = Math.min(mv.len, ball.dist + step);
    var u = ball.dist / mv.len;
    var p = mv.pos(u);
    ballMesh.position.set(p.x, p.y + BALL_R, p.z);
    var axis = new THREE.Vector3(mv.dir.z, 0, -mv.dir.x);
    ballMesh.quaternion.premultiply(new THREE.Quaternion().setFromAxisAngle(axis, step / BALL_R));
    // illusion: draw the ball on top while it crosses the seam
    var seam = mv.illusion && u > 0.44 && u < 0.56;
    ballMesh.material.depthTest = !seam;
    if (mv.illusion && !mv.chimed && u >= 0.5) { mv.chimed = true; SFX.illusion(); if (navigator.vibrate) navigator.vibrate(8); }
    var sp = mv.surf(u);
    var airborne = mv.drop && p.y > sp.y + 0.02 && ball.dist / mv.len > 0.3;
    ballShadow.visible = !seam;
    placeShadow(mv.drop ? new THREE.Vector3(p.x, (u * mv.len / SPEED) > (0.5 / SPEED) ? mv.m.to[1] + 1 : sp.y, p.z) : sp);
    SFX.roll(airborne ? 0 : Math.min(1, ball.speed));
    // knock the pin over when the ball reaches it
    var isGoal = mv.m.to[0] === data.goal[0] && mv.m.to[1] === data.goal[1] && mv.m.to[2] === data.goal[2];
    if (isGoal && !ball.won && u > 0.62) win(mv.dir);
    if (ball.dist >= mv.len - 1e-6) {
      var cfgBefore = cfgNow();
      ball.s = mv.next; ball.tile = mv.m.to; ball.dir = mv.m.dir;
      ballMesh.material.depthTest = true; ballShadow.visible = true;
      if (mv.drop) { SFX.land(); if (navigator.vibrate) navigator.vibrate(15); }
      if (isGoal) { ball.rolling = false; ball.move = null; SFX.roll(0); setRollIcon(); return; }
      if (mv.m.press !== undefined) pressSwitch(mv.m.press, cfgBefore);
      if (ball.stopReq) { endRoll(); SFX.stop(); return; }
      nextMove();
    }
  }

  // ---------------------------------------------------------------- win / particles
  function burst(at, cols, n, power) {
    for (var i = 0; i < n; i++) {
      var m = new THREE.Mesh(new THREE.BoxGeometry(0.06, 0.06, 0.06), new THREE.MeshBasicMaterial({ color: cols[i % cols.length], transparent: true }));
      m.position.copy(at);
      root.add(m);
      particles.push({ m: m, v: new THREE.Vector3((Math.random() - 0.5) * 4 * power, (2 + Math.random() * 3) * power, (Math.random() - 0.5) * 4 * power), life: 1 });
    }
  }
  function win(dirV) {
    ball.won = true;
    SFX.win(); if (navigator.vibrate) navigator.vibrate([20, 40, 30]);
    clearHint(); hideHintPanel();
    var t0 = performance.now(), base = pin.position.clone();
    var axis = new THREE.Vector3(dirV.z, 0, -dirV.x);
    pin.userData.anim = function (now) {
      var t = Math.min(1, (now - t0) / 650);
      pin.quaternion.setFromAxisAngle(axis, -smooth(t) * PI * 0.5);
      pin.position.copy(base).addScaledVector(dirV, t * 0.55);
      pin.position.y = base.y + Math.sin(t * PI) * 0.25;
      return t >= 1;
    };
    burst(base.clone().add(new THREE.Vector3(dirV.x * 0.3, 0.4, dirV.z * 0.3)), [palette.ball, '#ffffff', palette.block], 30, 1);
    markDone(level);
    var finished = level;
    setTimeout(function () {
      if (finished === TOTAL) { ending(); return; }
      showToast('LEVEL ' + finished + ' CLEARED', finished % 100 === 0 ? 'PACK ' + (finished / 100) + ' COMPLETE' : '');
      setTimeout(function () { hideToast(); loadLevel(finished + 1); }, 1100);
    }, 750);
  }
  function updateParticles(dt) {
    for (var i = particles.length - 1; i >= 0; i--) {
      var p = particles[i];
      p.v.y -= 12 * dt; p.m.position.addScaledVector(p.v, dt);
      p.m.rotation.x += dt * 7; p.m.rotation.y += dt * 5;
      p.life -= dt * 0.9; p.m.material.opacity = Math.max(0, p.life);
      if (p.life <= 0) { disposeObj(p.m); particles.splice(i, 1); }
    }
  }
  function updateAnims(now) {
    var list = anims.slice();
    for (var i = 0; i < list.length; i++) {
      var a = list[i], t = Math.min(1, (now - a.t0) / a.dur);
      a.fn(t);
      if (t >= 1) { var j = anims.indexOf(a); if (j >= 0) anims.splice(j, 1); if (a.done) a.done(); }
    }
  }

  // ---------------------------------------------------------------- UI
  var $ = function (id) { return document.getElementById(id); };
  var ICON_PLAY = '<svg viewBox="0 0 24 24" fill="currentColor"><path d="M8 5.5v13a1 1 0 0 0 1.5.86l10.2-6.5a1 1 0 0 0 0-1.72L9.5 4.64A1 1 0 0 0 8 5.5z"/></svg>';
  var ICON_STOP = '<svg viewBox="0 0 24 24" fill="currentColor"><rect x="6" y="5" width="4.2" height="14" rx="1.3"/><rect x="13.8" y="5" width="4.2" height="14" rx="1.3"/></svg>';
  var ICON_SOUND = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9v6h4l5 4V5L8 9H4z" fill="currentColor"/><path d="M16.5 8.5a5 5 0 0 1 0 7"/><path d="M19 6a8.5 8.5 0 0 1 0 12"/></svg>';
  var ICON_MUTE = '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.3" stroke-linecap="round" stroke-linejoin="round"><path d="M4 9v6h4l5 4V5L8 9H4z" fill="currentColor"/><path d="M17 9l5 6M22 9l-5 6"/></svg>';

  function setRollIcon() { $('roll').innerHTML = ball.rolling ? ICON_STOP : ICON_PLAY; updateStatus(); }
  function updateHud() {
    $('lvlnum').textContent = 'LEVEL ' + level;
    var p = Math.floor((level - 1) / 100);
    $('lvlsub').textContent = 'Pack ' + (p + 1) + ' · ' + (p * 100 + 1) + '–' + (p * 100 + 100);
  }
  var flashT = 0, holdStatus = false;
  function updateStatus() {
    var el = $('status');
    if (!data || holdStatus) return;
    if (ball.won) { el.innerHTML = ''; return; }
    if (ball.rolling) el.innerHTML = ball.stopReq ? 'Stopping…' : 'Rolling · tap <b>❚❚</b> to stop';
    else if (cam.aligned >= 0) el.innerHTML = 'Lined up · paths that look joined <b>are</b> joined';
    else if (data.rotors.length) el.innerHTML = 'Drag to look around · <b>tap</b> a platform to turn it';
    else el.innerHTML = 'Drag to turn the structure · <b>▶</b> to roll';
  }
  function flashStatus() { showToastShort('Stop the ball (<b>❚❚</b>) before turning anything'); }
  function showToastShort(t) {
    var el = $('status'); el.innerHTML = t; holdStatus = true;
    clearTimeout(flashT); flashT = setTimeout(function () { holdStatus = false; updateStatus(); }, 2000);
  }
  function showToast(a, b) { var t = $('toast'); t.innerHTML = a + (b ? '<small>' + b + '</small>' : ''); t.classList.add('on'); }
  function hideToast() { $('toast').classList.remove('on'); }

  function onRoll() {
    SFX.init();
    if (ball.won || input.locked || input.turning) return;
    if (ball.rolling) { if (!ball.stopReq) { ball.stopReq = true; updateStatus(); } return; }
    if (cam.dragging) return;
    hideTip();
    var m = nearestMagic();
    if (m.ang < SNAP_ANGLE) {
      if (m.ang < 0.002 && !cam.target) { setAligned(m.i); startRoll(m.i); }
      else { cam.vy = cam.vp = 0; cam.target = magicYawPitch(m.i); cam.target.view = m.i; cam.target.cb = function () { startRoll(m.i); }; }
    } else {
      cam.vy = cam.vp = 0; cam.target = null; setAligned(-1); startRoll(-1);
    }
  }
  $('roll').addEventListener('click', onRoll);

  function restart() {
    SFX.init(); SFX.tap();
    if (ball.won || input.locked) return;
    anims = [];
    clearHint(); hideHintPanel();
    resetBall();
    cam.vy = cam.vp = 0; cam.target = null;
    updateStatus();
  }
  $('bRestart').addEventListener('click', restart);

  function setSoundIcon() { $('bSound').innerHTML = save.sound ? ICON_SOUND : ICON_MUTE; }
  $('bSound').addEventListener('click', function () {
    save.sound = !save.sound; persist(); SFX.init(); SFX.setEnabled(save.sound); setSoundIcon(); SFX.tap();
  });

  // ---- tutorial tips, shown the first time a new idea appears ----
  // PX_LEVEL_INFO per level: actions, rolls, magic rolls, platform turns, presses, hardest view family, mechanisms bitmask, score
  var MECH = { ill: 1, ramp: 2, gate: 4, bridge: 8, rotB: 16, ride: 32, drop: 64, gem: 128 };
  var TIPS = {};
  (function () {
    var first = function (test) { for (var i = 0; i < PX_LEVEL_INFO.length; i++) if (test(PX_LEVEL_INFO[i])) return i + 1; return 0; };
    var add = function (n, t) { if (n) TIPS[n] = TIPS[n] ? TIPS[n] + '<br><br>' + t : t; };
    add(1, 'Tap <b>▶</b> to roll the ball. Knock over the pin!');
    add(2, 'Drag anywhere to turn the structure and look around. The ball follows the track: straight on if it can, otherwise it turns.');
    add(first(function (x) { return x[2] > 0; }), 'A gap! Drag to turn the structure. When two paths <b>look</b> joined on screen, they <b>are</b> joined. Line them up (it clicks into place), then roll. Stuck? Tap the 💡 hint.');
    add(first(function (x) { return x[5] >= 1; }), 'Not every gap joins from the same angle. Try looking from one side instead of from a corner.');
    add(first(function (x) { return x[2] >= 2; }), 'Two gaps that need two different views. Tap <b>❚❚</b> to stop the ball, turn the structure again, then roll on.');
    add(first(function (x) { return x[6] & MECH.gate; }), 'A glass gate blocks the way. Roll the ball over the button of the same colour to open it.');
    add(first(function (x) { return x[6] & MECH.rotB; }), '<b>Tap</b> the turning platform to give it a quarter turn. Line it up with the track, then roll.');
    add(first(function (x) { return x[6] & MECH.bridge; }), 'The dashed outline is a bridge that isn’t there yet. Find the view that takes the ball to its button.');
    add(first(function (x) { return x[6] & MECH.ride; }), 'The ball can ride a turning platform: stop the ball on it (<b>❚❚</b>), then tap the platform.');
    add(first(function (x) { return x[6] & MECH.drop; }), 'The ball can drop down onto lower track. There is no way back up, so look before you roll!');
    add(first(function (x) { return x[6] & MECH.gem; }), 'Collect every gem to open the glass case around the pin.');
    add(first(function (x) { return x[5] >= 2; }), 'A new angle: look down from high above a corner.');
    add(first(function (x) { return x[5] >= 3; }), 'A new angle: look from low down at one side.');
  })();
  function showTutorial() {
    var t = TIPS[level];
    if (t && !isDone(level)) { $('tiptext').innerHTML = t; $('tip').classList.add('on'); }
    else hideTip();
  }
  function hideTip() { $('tip').classList.remove('on'); }
  $('tipx').addEventListener('click', hideTip);

  // ---------------------------------------------------------------- hints
  // The solver plans the fastest way from where the ball is now; the hint is
  // only its next step, so it never plays the level for you.
  function clearHint() {
    hint = null;
    while (glowGroup.children.length) disposeObj(glowGroup.children[0]);
    rotorObjs.forEach(function (o) { o.userData.glow = false; });
    $('roll').classList.remove('go');
  }
  function hideHintPanel() { $('hintpanel').classList.remove('on'); }
  function computeHint() {
    var sol = LV.solve(ball.s, { maxStates: 400000 });
    if (!sol) return null;
    var a = sol.plan[0];
    if (a.type === 'rotate') {
      var n = 0;
      while (n < sol.plan.length && sol.plan[n].type === 'rotate' && sol.plan[n].rotor === a.rotor) n++;
      return { type: 'rotate', rotor: a.rotor, taps: n, remaining: sol.actions };
    }
    return { type: 'roll', view: a.view, stop: a.stop, goal: a.stop < 0, remaining: sol.actions };
  }
  function showHint() {
    SFX.init();
    if (ball.won) return;
    hideTip();
    $('hinttitle').textContent = 'Hint';
    if (ball.rolling || input.turning) { $('hinttext').innerHTML = 'Stop the ball first (<b>❚❚</b>), then ask again.'; $('hintShow').style.display = 'none'; $('hintpanel').classList.add('on'); return; }
    SFX.hint();
    clearHint();
    $('hinttext').innerHTML = 'Thinking…'; $('hintShow').style.display = 'none';
    $('hintpanel').classList.add('on');
    setTimeout(function () {
      var h = computeHint();
      hint = h;
      var txt, showBtn = true;
      if (!h) {
        txt = 'The ball can’t reach the pin from here any more. Tap <b>↻</b> (top right) to restart the level.';
        showBtn = false;
      } else {
        $('hinttitle').textContent = 'Hint · ' + h.remaining + ' step' + (h.remaining > 1 ? 's' : '') + ' to go';
        if (h.type === 'rotate') {
          txt = 'Tap the <b>glowing turning platform</b>' + (h.taps > 1 ? ' <b>' + h.taps + ' times</b>.' : ' once.');
          rotorObjs[h.rotor].userData.glow = true;
          showBtn = false;
        } else {
          var viewTxt, plainNow = cam.aligned < 0 && nearestMagic().ang >= SNAP_ANGLE;
          if (h.view < 0) {
            viewTxt = plainNow ? 'Keep this ordinary angle (not lined up)' : 'Turn the structure to an ordinary angle (so nothing is lined up)';
            if (plainNow) showBtn = false;
          } else {
            viewTxt = cam.aligned === h.view ? 'Keep this lined-up view' : 'Turn the structure so you look at it <b>' + PX.FAMILY_NAMES[PX.VIEW_FAMILY[h.view]] + '</b>, lined up';
            if (cam.aligned === h.view) showBtn = false;
          }
          if (h.goal) txt = viewTxt + ', then roll <b>▶</b>. The ball will reach the pin.';
          else {
            txt = viewTxt + ', then roll <b>▶</b> and stop it (<b>❚❚</b>) on the <b>glowing tile</b>. Then ask for the next hint.';
            buildGlow(LV.decode(h.stop).pos);
          }
        }
      }
      $('hinttext').innerHTML = txt;
      $('hintShow').style.display = showBtn ? '' : 'none';
    }, 30);
  }
  function buildGlow(t) {
    while (glowGroup.children.length) disposeObj(glowGroup.children[0]);
    var m = new THREE.Mesh(new THREE.PlaneGeometry(0.86, 0.86).rotateX(-PI / 2),
      new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.6, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -4, polygonOffsetUnits: -4 }));
    m.position.copy(topOf(t)); m.position.y += 0.003;
    glowGroup.add(m);
  }
  // called after the ball stops or a platform turns: did that do what the hint said?
  function afterAction(kind, r) {
    if (!hint) return;
    if (hint.type === 'roll' && kind === 'stop') {
      if (!hint.goal && ball.s === hint.stop) { clearHint(); showToastShort('Nice! Tap 💡 for the next step'); }
    } else if (hint.type === 'rotate' && kind === 'rotate') {
      if (r === hint.rotor && --hint.taps > 0) return;
      var ok = r === hint.rotor;
      clearHint();
      if (ok) showToastShort('Nice! Tap 💡 for the next step');
    } else if (kind === 'rotate') clearHint();
  }
  $('bHint').addEventListener('click', showHint);
  $('hintClose').addEventListener('click', function () { SFX.tap(); hideHintPanel(); });
  $('hintShow').addEventListener('click', function () {
    SFX.tap(); hideHintPanel();
    if (!hint || hint.type !== 'roll') return;
    cam.vy = cam.vp = 0;
    if (hint.view >= 0) { cam.target = magicYawPitch(hint.view); cam.target.view = hint.view; }
    else cam.target = plainYawPitch();
  });

  // ---------------------------------------------------------------- level select
  var selPack = 0;
  function openLevels() {
    SFX.init(); SFX.tap();
    selPack = Math.floor((level - 1) / 100);
    $('levels').classList.add('on');
    renderPacks(); renderGrid();
  }
  function renderPacks() {
    var h = '';
    for (var p = 0; p < 10; p++) {
      var cnt = 0; for (var i = p * 100 + 1; i <= p * 100 + 100; i++) if (isDone(i)) cnt++;
      var locked = p * 100 + 1 > save.unlocked;
      h += '<button class="pack' + (p === selPack ? ' sel' : '') + (locked ? ' lock' : '') + '" data-p="' + p + '">' +
        (p * 100 + 1) + '–' + (p * 100 + 100) + '<small>' + (locked ? 'locked' : cnt + ' / 100 done') + '</small></button>';
    }
    $('packs').innerHTML = h;
    var sel = $('packs').querySelector('.sel'); if (sel) sel.scrollIntoView({ inline: 'center', block: 'nearest' });
  }
  function renderGrid() {
    var h = '';
    for (var i = selPack * 100 + 1; i <= selPack * 100 + 100; i++) {
      var cls = 'lv';
      if (i > save.unlocked) cls += ' lock';
      else if (i === level) cls += ' cur';
      else if (isDone(i)) cls += ' done';
      h += '<button class="' + cls + '" data-l="' + i + '">' + i + '</button>';
    }
    $('grid').innerHTML = h;
    $('grid').scrollTop = 0;
  }
  $('packs').addEventListener('click', function (e) {
    var b = e.target.closest('.pack'); if (!b) return;
    SFX.tap(); selPack = +b.dataset.p; renderPacks(); renderGrid();
  });
  $('grid').addEventListener('click', function (e) {
    var b = e.target.closest('.lv'); if (!b) return;
    var n = +b.dataset.l;
    if (n > save.unlocked) { SFX.bounce(); return; }
    SFX.tap();
    $('levels').classList.remove('on');
    hideHintPanel();
    loadLevel(n);
  });
  $('bLevels').addEventListener('click', openLevels);
  $('lvClose').addEventListener('click', function () { SFX.tap(); $('levels').classList.remove('on'); });

  // ---------------------------------------------------------------- the end
  function ending() {
    input.locked = true;
    hideHintPanel(); hideTip();
    var el = $('ending'), tx = $('endtext');
    var words = ['all', 'this', 'for', 'what?'];
    tx.innerHTML = words.map(function (w) { return '<span>' + w + '</span>'; }).join('<br>');
    // let the structure drift away first
    var t0 = performance.now();
    structMesh.userData.anim = function (now) {
      var t = (now - t0) / 4000;
      root.rotation.y = t * 1.2; root.scale.setScalar(Math.max(0.001, 1 - t * 0.9));
      return t >= 1;
    };
    SFX.ending();
    setTimeout(function () {
      el.classList.add('on');
      requestAnimationFrame(function () { el.style.opacity = 1; });
      var spans = tx.querySelectorAll('span');
      spans.forEach(function (s, i) { setTimeout(function () { s.classList.add('v'); }, 2600 + i * 1300); });
      setTimeout(function () { $('endagain').classList.add('on'); }, 2600 + spans.length * 1300 + 3500);
    }, 1800);
  }
  $('endagain').addEventListener('click', function () {
    var el = $('ending'); el.style.opacity = 0;
    setTimeout(function () {
      el.classList.remove('on'); $('endagain').classList.remove('on');
      root.rotation.y = 0; root.scale.setScalar(1); input.locked = false;
      loadLevel(1, true);
    }, 1200);
  });

  // ---------------------------------------------------------------- loop
  function resize() {
    renderer.setSize(window.innerWidth, window.innerHeight, false);
    fitView();
  }
  window.addEventListener('resize', resize);

  var last = performance.now(), glowT = 0;
  function frame(now) {
    var dt = Math.min(0.05, (now - last) / 1000); last = now;
    if (data) {
      updateCamera(dt);
      updateBall(dt);
      updateAnims(now);
      updateParticles(dt);
      if (pin && pin.userData.anim && pin.userData.anim(now)) pin.userData.anim = null;
      if (structMesh && structMesh.userData.anim && structMesh.userData.anim(now)) structMesh.userData.anim = null;
      glowT += dt;
      var pulse = 0.35 + 0.3 * (0.5 + 0.5 * Math.sin(glowT * 5));
      glowGroup.children.forEach(function (g) { g.material.opacity = pulse; });
      // gems spin and bob; a platform named by a hint pulses
      switchObjs.forEach(function (o) {
        var w = o.userData.sw;
        if (w.gem && !o.userData.pressed) { o.rotation.y += dt * 2.2; o.position.y = w.pos[1] + 1.42 + Math.sin(glowT * 2.4 + w.pos[0]) * 0.04; }
      });
      rotorObjs.forEach(function (o) { o.userData.mark.scale.setScalar(o.userData.glow ? 1.15 + 0.45 * (0.5 + 0.5 * Math.sin(glowT * 6)) : 1); });
      // while a hint is active, flash the stop button just before the ball reaches the glowing tile
      var go = false;
      if (hint && hint.type === 'roll' && !hint.goal && ball.rolling && ball.move && !ball.stopReq) go = ball.move.next === hint.stop;
      $('roll').classList.toggle('go', go);
      renderer.render(scene, camera);
    }
    requestAnimationFrame(frame);
  }

  // ---------------------------------------------------------------- boot
  SFX.setEnabled(save.sound);
  setSoundIcon();
  var startLevel = parseInt(qs.get('level'), 10);
  if (!(startLevel >= 1)) startLevel = save.current || 1;
  if (startLevel > save.unlocked) startLevel = save.unlocked;
  resize();
  loadLevel(startLevel, true);
  requestAnimationFrame(frame);
  // test hooks (used by automated checks)
  window.PXGAME = {
    state: function () {
      return { level: level, s: ball.s, tile: ball.tile, dir: ball.dir, rolling: ball.rolling, won: ball.won, turning: input.turning, aligned: cam.aligned,
        yaw: cam.yaw, pitch: cam.pitch, stopReq: ball.stopReq, move: ball.move ? { to: ball.move.m.to, dir: ball.move.m.dir, type: ball.move.m.type, next: ball.move.next } : null };
    },
    setView: function (v) {
      var t = v >= 0 ? magicYawPitch(v) : plainYawPitch();
      cam.yaw = t.yaw; cam.pitch = t.pitch; cam.target = null; cam.vy = cam.vp = 0; setAligned(v >= 0 ? v : -1);
    },
    roll: onRoll, stop: function () { if (ball.rolling) ball.stopReq = true; }, speed: function (x) { SPEED = x; },
    turn: turnRotor, load: function (n) { loadLevel(n, true); },
    plan: function () { var s = LV.solve(ball.s, { maxStates: 400000 }); return s ? s.plan : null; },
    hint: showHint, hintState: function () { return hint; }, level: function () { return LV; }, data: function () { return data; },
    screenOf: function (x, y, z) { var p = new THREE.Vector3(x, y, z).project(camera); return { x: (p.x + 1) / 2 * window.innerWidth, y: (1 - p.y) / 2 * window.innerHeight }; }
  };
})();
