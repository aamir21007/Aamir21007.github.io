/* PARALLAX — game client: rendering, controls, ball movement, UI. */
(function () {
  'use strict';
  var World = PX.World, DIRS = PX.DIRS, VIEWS = PX.VIEWS;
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

  // ---------------------------------------------------------------- storage
  var SAVE_KEY = 'parallax.save.v1';
  var save = { unlocked: 1, done: '', current: 1, sound: true };
  try { var s0 = JSON.parse(localStorage.getItem(SAVE_KEY)); if (s0) for (var k0 in s0) save[k0] = s0[k0]; } catch (e) { }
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
  var LH = new THREE.Vector3(-0.55, 0, 0.83).normalize();
  function shade(base, n) {
    var s = 0.76 + 0.24 * n.y + 0.11 * (n.x * LH.x + n.z * LH.z);
    if (n.y < -0.5) s = 0.5;
    return [srgbToLin(Math.min(1, base[0] * s)), srgbToLin(Math.min(1, base[1] * s)), srgbToLin(Math.min(1, base[2] * s))];
  }
  function rampProfile(a) { return (1 - Math.cos(PI * a)) / 2; }

  // ---- structure mesh: one merged geometry, faces shaded by orientation ----
  function buildStructure(world, base) {
    var pos = [], col = [];
    var tmpN = new THREE.Vector3();
    function tri(a, b, c, n) {
      var cc = shade(base, n);
      pos.push(a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2]);
      col.push(cc[0], cc[1], cc[2], cc[0], cc[1], cc[2], cc[0], cc[1], cc[2]);
    }
    function quad(a, b, c, d, n) { tri(a, b, c, n); tri(a, c, d, n); }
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
          quad(v[0], v[1], v[2], v[3], tmpN.set(F.n[0], F.n[1], F.n[2]));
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
          quad(P(a0, 0, h0), P(a1, 0, h1), P(a1, 1, h1), P(a0, 1, h0), n);
          quad(P(a0, 0, 0), P(a1, 0, 0), P(a1, 0, h1), P(a0, 0, h0), tmpN.set(-w[0], 0, -w[2]));
          quad(P(a0, 1, 0), P(a0, 1, h0), P(a1, 1, h1), P(a1, 1, 0), tmpN.set(w[0], 0, w[2]));
        }
        if (world.get(x + u[0], y, z + u[2]) !== 1) quad(P(1, 0, 0), P(1, 1, 0), P(1, 1, 1), P(1, 0, 1), tmpN.set(u[0], 0, u[2]));
        if (world.get(x, y - 1, z) !== 1) quad(P(0, 0, 0), P(1, 0, 0), P(1, 1, 0), P(0, 1, 0), tmpN.set(0, -1, 0));
      }
    });
    var g = new THREE.BufferGeometry();
    g.setAttribute('position', new THREE.Float32BufferAttribute(pos, 3));
    g.setAttribute('color', new THREE.Float32BufferAttribute(col, 3));
    return new THREE.Mesh(g, new THREE.MeshBasicMaterial({ vertexColors: true, side: THREE.DoubleSide }));
  }

  function makePin() {
    var pts = [[0, 0], [0.085, 0], [0.11, 0.06], [0.13, 0.17], [0.125, 0.25], [0.095, 0.34], [0.06, 0.41], [0.052, 0.46],
      [0.062, 0.52], [0.064, 0.57], [0.05, 0.62], [0.025, 0.65], [0, 0.66]].map(function (p) { return new THREE.Vector2(p[0], p[1]); });
    var g = new THREE.LatheGeometry(pts, 28);
    var cols = [], p = g.attributes.position;
    for (var i = 0; i < p.count; i++) {
      var y = p.getY(i);
      var red = (y > 0.425 && y < 0.445) || (y > 0.465 && y < 0.485);
      var c = new THREE.Color(red ? '#c8341c' : '#fbfaf5');
      cols.push(c.r, c.g, c.b);
    }
    g.setAttribute('color', new THREE.Float32BufferAttribute(cols, 3));
    // the narrow stripes need extra rings to show up: use a slightly finer stripe band material instead
    var m = new THREE.Mesh(g, new THREE.MeshLambertMaterial({ vertexColors: true }));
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
  var level = 0, world = null, data = null, palette = PALETTES[0];
  var structMesh = null, ballMesh = null, ballShadow = null, pin = null, arrow = null, ringMesh = null;
  var glowGroup = new THREE.Group(); scene.add(glowGroup);
  var particles = [];
  var center = new THREE.Vector3(), radius = 5;
  var BALL_R = 0.2;

  var cam = { yaw: 0.5, pitch: 0.9, vy: 0, vp: 0, zoom: 1, target: null, dragging: false, aligned: -1 };
  var ball = { tile: [0, 0, 0], dir: 0, rolling: false, move: null, dist: 0, speed: 0, stopReq: false, view: -1, won: false };
  var input = { locked: false };
  var dg = null; // hint data (distance to goal)
  var hintStops = null, hintActive = false;

  function topOf(t) { return new THREE.Vector3(t[0] + 0.5, t[1] + 1, t[2] + 0.5); }

  function disposeObj(o) {
    if (!o) return;
    o.traverse(function (c) { if (c.geometry) c.geometry.dispose(); if (c.material) c.material.dispose(); });
    if (o.parent) o.parent.remove(o);
  }

  function setPalette(p) {
    palette = p;
    var rs = document.documentElement.style;
    rs.setProperty('--bg', p.bg); rs.setProperty('--ink', p.ink); rs.setProperty('--accent', p.accent);
    var light = hexRGB(p.bg); var lum = light[0] * 0.3 + light[1] * 0.59 + light[2] * 0.11;
    rs.setProperty('--card', lum < 0.4 ? 'rgba(255,255,255,.14)' : 'rgba(255,255,255,.92)');
    document.querySelector('meta[name=theme-color]').setAttribute('content', p.bg);
  }

  function loadLevel(n, instant) {
    n = Math.max(1, Math.min(TOTAL, n));
    var go = function () {
      level = n; save.current = n; persist();
      data = PX.decodeLevel(PX_LEVELS[n - 1]);
      world = new World(data.cells);
      dg = null; clearHint();
      setPalette(PALETTES[Math.floor((n - 1) / 100) % PALETTES.length]);
      [structMesh, ballMesh, ballShadow, pin, arrow, ringMesh].forEach(disposeObj);
      particles.forEach(function (p) { disposeObj(p.m); }); particles = [];
      var base = hexRGB(palette.block);
      structMesh = buildStructure(world, base); root.add(structMesh);
      // bounds
      var box = new THREE.Box3();
      data.cells.forEach(function (c) { box.expandByPoint(new THREE.Vector3(c[0], c[1], c[2])); box.expandByPoint(new THREE.Vector3(c[0] + 1, c[1] + 1.7, c[2] + 1)); });
      box.getCenter(center); radius = Math.max(3, box.getSize(new THREE.Vector3()).length() / 2);
      levelBox = box;
      fitView();
      // ball
      ballMesh = new THREE.Mesh(new THREE.SphereGeometry(BALL_R, 32, 20), new THREE.MeshLambertMaterial({ color: palette.ball }));
      ballMesh.renderOrder = 5;
      root.add(ballMesh);
      ballShadow = new THREE.Mesh(new THREE.CircleGeometry(BALL_R * 0.95, 24).rotateX(-PI / 2),
        new THREE.MeshBasicMaterial({ color: 0x000000, transparent: true, opacity: 0.16, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -3, polygonOffsetUnits: -3 }));
      root.add(ballShadow);
      // pin on goal
      pin = makePin(); pin.position.copy(topOf(data.goal)); root.add(pin);
      // engraved start arrow
      var dark = hexRGB(palette.block).map(function (v) { return v * 0.78; });
      arrow = makeArrow(new THREE.Color().setRGB(dark[0], dark[1], dark[2], THREE.SRGBColorSpace));
      arrow.position.copy(topOf(data.start)); arrow.position.y += 0.002;
      var d = DIRS[data.start[3]]; arrow.rotation.y = Math.atan2(-d[2], d[0]);
      root.add(arrow);
      ringMesh = new THREE.Mesh(new THREE.RingGeometry(0.2, 0.3, 32).rotateX(-PI / 2),
        new THREE.MeshBasicMaterial({ color: new THREE.Color().setRGB(dark[0], dark[1], dark[2], THREE.SRGBColorSpace), transparent: true, opacity: 0.6, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -2, polygonOffsetUnits: -2 }));
      ringMesh.position.copy(topOf(data.goal)); ringMesh.position.y += 0.002; root.add(ringMesh);
      resetBall();
      // starting camera: a normal (not lined-up) angle
      cam.yaw = 0.52 + ((n * 7) % 4) * PI / 2; cam.pitch = 0.9; cam.vy = cam.vp = 0; cam.zoom = 1; cam.target = null; cam.aligned = -1;
      updateAligned();
      updateHud();
      resize();
      showTutorial();
    };
    if (instant) { go(); fadeIn(); }
    else { fadeOut(function () { go(); fadeIn(); }); }
  }

  function resetBall() {
    ball.tile = data.start.slice(0, 3); ball.dir = data.start[3];
    ball.rolling = false; ball.move = null; ball.stopReq = false; ball.won = false; ball.speed = 0;
    ballMesh.position.copy(topOf(ball.tile)); ballMesh.position.y += BALL_R;
    ballMesh.quaternion.identity();
    ballMesh.visible = true;
    placeShadow(topOf(ball.tile));
    if (pin) { pin.position.copy(topOf(data.goal)); pin.rotation.set(0, 0, 0); pin.visible = true; }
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
    if (v[0] === 0 && v[2] === 0) return { yaw: cam.yaw, pitch: PI / 2 };
    var yaw = Math.atan2(v[0], v[2]), pitch = Math.atan2(v[1], Math.hypot(v[0], v[2]));
    while (yaw - cam.yaw > PI) yaw -= 2 * PI;
    while (yaw - cam.yaw < -PI) yaw += 2 * PI;
    return { yaw: yaw, pitch: pitch };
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
    camera.left = -hw; camera.right = hw; camera.top = hh * 1.04; camera.bottom = -hh * 0.96;
    camera.updateProjectionMatrix();
  }
  // Choose one zoom level per level so the structure fits the screen from every angle.
  var levelBox = null, fitHalf = 6;
  function fitView() {
    if (!levelBox) return;
    var aspect = window.innerWidth / window.innerHeight;
    var corners = [];
    for (var i = 0; i < 8; i++) corners.push(new THREE.Vector3(i & 1 ? levelBox.max.x : levelBox.min.x, i & 2 ? levelBox.max.y : levelBox.min.y, i & 4 ? levelBox.max.z : levelBox.min.z).sub(center));
    var need = 2, q = new THREE.Quaternion(), e = new THREE.Euler(), rx = new THREE.Vector3(), ry = new THREE.Vector3();
    for (var yi = 0; yi < 16; yi++) for (var pi = 0; pi <= 5; pi++) {
      var yaw = yi * PI / 8, pitch = 0.15 + pi * (PI / 2 - 0.15) / 5;
      q.setFromEuler(e.set(-pitch, yaw, 0, 'YXZ'));
      rx.set(1, 0, 0).applyQuaternion(q); ry.set(0, 1, 0).applyQuaternion(q);
      for (var c = 0; c < 8; c++) {
        need = Math.max(need, Math.abs(corners[c].dot(ry)), Math.abs(corners[c].dot(rx)) / aspect);
      }
    }
    // leave room for the buttons at the top and bottom of the screen
    var usable = Math.max(0.5, 1 - 300 / window.innerHeight);
    fitHalf = need * 0.92 / usable;
  }
  function clampPitch() { cam.pitch = Math.max(0.06, Math.min(PI / 2, cam.pitch)); }

  // ---------------------------------------------------------------- input
  var pointers = new Map(), lastMove = 0, pinchD = 0;
  canvas.addEventListener('pointerdown', function (e) {
    SFX.init();
    canvas.setPointerCapture(e.pointerId);
    pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (pointers.size === 2) { var p = Array.from(pointers.values()); pinchD = Math.hypot(p[0].x - p[1].x, p[0].y - p[1].y); }
    if (ball.rolling || input.locked) { if (ball.rolling) flashStatus(); return; }
    cam.dragging = true; cam.target = null; cam.vy = cam.vp = 0; lastMove = performance.now();
  });
  canvas.addEventListener('pointermove', function (e) {
    var p = pointers.get(e.pointerId); if (!p) return;
    var dx = e.clientX - p.x, dy = e.clientY - p.y;
    p.x = e.clientX; p.y = e.clientY;
    if (pointers.size === 2) {
      var q = Array.from(pointers.values()); var d = Math.hypot(q[0].x - q[1].x, q[0].y - q[1].y);
      if (pinchD > 0) cam.zoom = Math.max(0.6, Math.min(3, cam.zoom * d / pinchD));
      pinchD = d; return;
    }
    if (!cam.dragging || ball.rolling || input.locked) return;
    var now = performance.now(), dt = Math.max(1, now - lastMove) / 1000; lastMove = now;
    var s = 0.0085;
    cam.yaw -= dx * s; cam.pitch += dy * s; clampPitch();
    cam.vy = cam.vy * 0.5 + (-dx * s / dt) * 0.5; cam.vp = cam.vp * 0.5 + (dy * s / dt) * 0.5;
    if (Math.abs(dx) + Math.abs(dy) > 0.5) setAligned(-1);
  });
  function up(e) {
    pointers.delete(e.pointerId);
    if (pointers.size < 2) pinchD = 0;
    if (!cam.dragging) return;
    if (pointers.size > 0) return;
    cam.dragging = false;
    if (performance.now() - lastMove > 90) { cam.vy = cam.vp = 0; }
    var lim = 7; cam.vy = Math.max(-lim, Math.min(lim, cam.vy)); cam.vp = Math.max(-lim, Math.min(lim, cam.vp));
    if (Math.abs(cam.vy) < 0.12 && Math.abs(cam.vp) < 0.12) trySnap();
  }
  canvas.addEventListener('pointerup', up);
  canvas.addEventListener('pointercancel', up);
  canvas.addEventListener('wheel', function (e) { e.preventDefault(); cam.zoom = Math.max(0.6, Math.min(3, cam.zoom * Math.exp(-e.deltaY * 0.001))); }, { passive: false });
  window.addEventListener('keydown', function (e) {
    if (e.code === 'Space' || e.code === 'Enter') { e.preventDefault(); onRoll(); }
    if (e.key === 'r') restart();
  });

  // ---------------------------------------------------------------- ball movement
  var SPEED = 3.4; // tiles per second
  function smooth(a) { return a * a * (3 - 2 * a); }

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
    var m = world.step(ball.tile[0], ball.tile[1], ball.tile[2], ball.dir, ball.view);
    if (!m) { endRoll(); SFX.bounce(); return; }
    if (m.dir === ((ball.dir + 2) & 3)) SFX.bounce();
    ball.move = planMove(m); ball.dist = 0; ball.pinHit = false;
    if (m.type === 'rampUp') SFX.ramp(true);
    if (m.type === 'rampDown') SFX.ramp(false);
  }
  function endRoll() {
    ball.rolling = false; ball.move = null; ball.stopReq = false; ball.speed = 0;
    SFX.roll(0); setRollIcon(); updateStatus();
    if (hintActive) refreshHintAfterStop();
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
    if (isGoal && !ball.pinHit && u > 0.62) { ball.pinHit = true; win(mv.dir); }
    if (ball.dist >= mv.len - 1e-6) {
      ball.tile = mv.m.to; ball.dir = mv.m.dir;
      ballMesh.material.depthTest = true; ballShadow.visible = true;
      if (mv.drop) { SFX.land(); if (navigator.vibrate) navigator.vibrate(15); }
      if (isGoal) { ball.rolling = false; ball.move = null; SFX.roll(0); setRollIcon(); return; }
      if (ball.stopReq) { endRoll(); SFX.stop(); return; }
      nextMove();
    }
  }

  // ---------------------------------------------------------------- win / particles
  function win(dirV) {
    ball.won = true;
    SFX.win(); if (navigator.vibrate) navigator.vibrate([20, 40, 30]);
    clearHint();
    // pin falls over
    var t0 = performance.now(), base = pin.position.clone();
    var axis = new THREE.Vector3(dirV.z, 0, -dirV.x);
    pin.userData.anim = function (now) {
      var t = Math.min(1, (now - t0) / 650);
      pin.quaternion.setFromAxisAngle(axis, -smooth(t) * PI * 0.5);
      pin.position.copy(base).addScaledVector(dirV, t * 0.55);
      pin.position.y = base.y + Math.sin(t * PI) * 0.25;
      return t >= 1;
    };
    var cols = [palette.ball, '#ffffff', palette.block];
    for (var i = 0; i < 30; i++) {
      var m = new THREE.Mesh(new THREE.BoxGeometry(0.07, 0.07, 0.07), new THREE.MeshBasicMaterial({ color: cols[i % 3], transparent: true }));
      m.position.copy(base).add(new THREE.Vector3(0, 0.4, 0));
      root.add(m);
      particles.push({ m: m, v: new THREE.Vector3((Math.random() - 0.5) * 4 + dirV.x * 1.5, 2 + Math.random() * 3.5, (Math.random() - 0.5) * 4 + dirV.z * 1.5), life: 1 });
    }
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
  function updateStatus() {
    var el = $('status');
    if (!data) return;
    if (ball.won) { el.innerHTML = ''; return; }
    if (ball.rolling) el.innerHTML = ball.stopReq ? 'Stopping…' : 'Rolling · tap <b>❚❚</b> to stop';
    else if (cam.aligned >= 0) el.innerHTML = 'Lined up · paths that look joined <b>are</b> joined';
    else el.innerHTML = 'Drag to turn the structure · <b>▶</b> to roll';
  }
  var flashT = 0;
  function flashStatus() {
    var el = $('status'); el.innerHTML = 'Stop the ball (<b>❚❚</b>) before turning the structure';
    clearTimeout(flashT); flashT = setTimeout(updateStatus, 1600);
  }
  function showToast(a, b) { var t = $('toast'); t.innerHTML = a + (b ? '<small>' + b + '</small>' : ''); t.classList.add('on'); }
  function hideToast() { $('toast').classList.remove('on'); }

  function onRoll() {
    SFX.init();
    if (ball.won || input.locked) return;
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
    if (ball.won) return;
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

  // ---- tutorial tips for the first levels ----
  var TIPS = {};
  (function () {
    var firstIllusion = 0, firstTwo = 0, firstThree = 0;
    for (var i = 0; i < PX_LEVEL_INFO.length; i++) {
      if (!firstIllusion && PX_LEVEL_INFO[i][0] >= 2) firstIllusion = i + 1;
      if (!firstTwo && PX_LEVEL_INFO[i][1] >= 2) firstTwo = i + 1;
      if (!firstThree && PX_LEVEL_INFO[i][1] >= 3) firstThree = i + 1;
    }
    TIPS[1] = 'Tap <b>▶</b> to roll the ball. Knock over the pin!';
    TIPS[2] = 'Drag anywhere to turn the structure and look around. The ball always follows the track.';
    TIPS[firstIllusion] = 'A gap! Drag to turn the structure. When the two paths <b>look</b> joined on screen, they <b>are</b> joined. Line them up (it clicks into place), then roll. Stuck? Tap the 💡 hint.';
    TIPS[firstIllusion + 1] = 'Try looking straight down from above, or from a corner. Each lined-up view joins different paths.';
    TIPS[firstTwo] = 'Two gaps, two different views. Tap <b>❚❚</b> to stop the ball, turn the structure again, then keep rolling.';
    TIPS[firstThree] = 'The ball bounces back at dead ends, so you can wait for it and stop it where you need it.';
  })();
  function showTutorial() {
    var t = TIPS[level];
    if (t && !isDone(level)) { $('tiptext').innerHTML = t; $('tip').classList.add('on'); }
    else hideTip();
  }
  function hideTip() { $('tip').classList.remove('on'); }
  $('tipx').addEventListener('click', hideTip);

  // ---------------------------------------------------------------- hints
  var VIEW_NAMES = ['straight down from above', 'from a corner, a little above', 'from a corner, a little above', 'from a corner, a little above',
    'from a corner, a little above', 'from one side, halfway up', 'from one side, halfway up', 'from one side, halfway up', 'from one side, halfway up'];
  var currentHint = null;
  function clearHint() {
    hintActive = false; hintStops = null; currentHint = null;
    while (glowGroup.children.length) disposeObj(glowGroup.children[0]);
    $('roll').classList.remove('go');
  }
  function hideHintPanel() { $('hintpanel').classList.remove('on'); }
  function stateNow() { return world.tileIndex(ball.tile[0], ball.tile[1], ball.tile[2]) * 4 + ball.dir; }
  function computeHint() {
    if (!dg) dg = world.distToGoal(world.tileIndex(data.goal[0], data.goal[1], data.goal[2]));
    var gi = world.tileIndex(data.goal[0], data.goal[1], data.goal[2]);
    return world.hint(stateNow(), gi, dg);
  }
  function showHint() {
    SFX.init();
    if (ball.won) return;
    hideTip();
    if (ball.rolling) { $('hinttext').innerHTML = 'Stop the ball first (<b>❚❚</b>), then ask again.'; $('hintShow').style.display = 'none'; $('hintpanel').classList.add('on'); return; }
    SFX.hint();
    clearHint();
    var h = computeHint();
    currentHint = h;
    var txt, showBtn = true;
    if (!h) {
      txt = 'The ball can’t reach the pin from here. Tap <b>↻</b> (top right) to restart the level.';
      showBtn = false;
    } else {
      var viewTxt;
      if (h.view < 0) {
        viewTxt = cam.aligned >= 0 || nearestMagic().ang < SNAP_ANGLE ? 'Turn the structure to any ordinary angle (so it is <b>not</b> lined up)' : 'Keep this ordinary angle (not lined up)';
        if (cam.aligned < 0 && nearestMagic().ang >= SNAP_ANGLE) showBtn = false;
      } else {
        viewTxt = cam.aligned === h.view ? 'Keep this lined-up view' : 'Turn the structure so you look at it <b>' + VIEW_NAMES[h.view] + '</b>';
        if (cam.aligned === h.view) showBtn = false;
      }
      if (h.goal) txt = viewTxt + ', then roll <b>▶</b>. The ball will reach the pin.';
      else txt = viewTxt + ', then roll <b>▶</b> and stop it (<b>❚❚</b>) on a <b>glowing tile</b>. Then ask for the next hint.';
      var left = Math.max(1, Math.round(h.remaining / 2));
      $('hinttitle').textContent = 'Hint · about ' + left + ' roll' + (left > 1 ? 's' : '') + ' to go';
      hintActive = true;
      hintStops = new Set((h.stops || []).map(function (s) { return s >> 2; }));
      buildGlow();
    }
    $('hinttext').innerHTML = txt;
    $('hintShow').style.display = showBtn ? '' : 'none';
    $('hintpanel').classList.add('on');
  }
  function buildGlow() {
    while (glowGroup.children.length) disposeObj(glowGroup.children[0]);
    if (!hintStops) return;
    var tiles = world.tiles();
    hintStops.forEach(function (ti) {
      var t = tiles[ti];
      var m = new THREE.Mesh(new THREE.PlaneGeometry(0.86, 0.86).rotateX(-PI / 2),
        new THREE.MeshBasicMaterial({ color: 0xffffff, transparent: true, opacity: 0.6, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -4, polygonOffsetUnits: -4 }));
      m.position.copy(topOf(t)); m.position.y += 0.003;
      glowGroup.add(m);
    });
  }
  function refreshHintAfterStop() {
    // the ball stopped: if it is on a glowing tile, the step is done
    var ti = world.tileIndex(ball.tile[0], ball.tile[1], ball.tile[2]);
    if (hintStops && hintStops.has(ti)) { clearHint(); showToastShort('Nice! Tap 💡 for the next step'); }
  }
  var stT = 0;
  function showToastShort(t) { var el = $('status'); el.innerHTML = t; clearTimeout(stT); stT = setTimeout(updateStatus, 2200); }
  $('bHint').addEventListener('click', showHint);
  $('hintClose').addEventListener('click', function () { SFX.tap(); hideHintPanel(); });
  $('hintShow').addEventListener('click', function () {
    SFX.tap(); hideHintPanel();
    if (!currentHint) return;
    cam.vy = cam.vp = 0;
    if (currentHint.view >= 0) { cam.target = magicYawPitch(currentHint.view); cam.target.view = currentHint.view; }
    else { cam.target = { yaw: cam.yaw + 0.35, pitch: 0.9 }; }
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
    // let the structure drift apart first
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
      updateParticles(dt);
      if (pin && pin.userData.anim && pin.userData.anim(now)) pin.userData.anim = null;
      if (structMesh && structMesh.userData.anim && structMesh.userData.anim(now)) structMesh.userData.anim = null;
      glowT += dt;
      var pulse = 0.35 + 0.3 * (0.5 + 0.5 * Math.sin(glowT * 5));
      glowGroup.children.forEach(function (g) { g.material.opacity = pulse; });
      // while a hint is active, flash the stop button when the ball heads for a glowing tile
      var go = false;
      if (hintActive && hintStops && ball.rolling && ball.move && !ball.stopReq) {
        var to = ball.move.m.to; go = hintStops.has(world.tileIndex(to[0], to[1], to[2]));
      }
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
    state: function () { return { level: level, tile: ball.tile, dir: ball.dir, rolling: ball.rolling, won: ball.won, aligned: cam.aligned, yaw: cam.yaw, pitch: cam.pitch, stopReq: ball.stopReq, move: ball.move ? { to: ball.move.m.to, dir: ball.move.m.dir, type: ball.move.m.type } : null }; },
    setView: function (v) { if (v >= 0) { var t = magicYawPitch(v); cam.yaw = t.yaw; cam.pitch = t.pitch; setAligned(v); } else { cam.yaw = 0.52; cam.pitch = 0.9; setAligned(-1); } },
    roll: onRoll, stop: function () { if (ball.rolling) ball.stopReq = true; }, speed: function (x) { SPEED = x; },
    load: function (n) { loadLevel(n, true); },
    hint: showHint, world: function () { return world; }, data: function () { return data; }
  };
})();
