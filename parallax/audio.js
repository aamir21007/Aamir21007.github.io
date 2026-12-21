/* PARALLAX — all sounds are synthesised with the Web Audio API (no files). */
(function (root) {
  'use strict';
  var ac = null, master = null, sfx = null, music = null, rollGain = null, rollFilter = null;
  var enabled = true, musicTimer = null, delayIn = null;

  function init() {
    if (ac) { if (ac.state === 'suspended') ac.resume(); return; }
    var AC = root.AudioContext || root.webkitAudioContext;
    if (!AC) return;
    ac = new AC();
    master = ac.createGain(); master.gain.value = enabled ? 1 : 0; master.connect(ac.destination);
    sfx = ac.createGain(); sfx.gain.value = 0.9; sfx.connect(master);
    music = ac.createGain(); music.gain.value = 0.22; music.connect(master);
    // soft echo for the ambient music
    delayIn = ac.createGain();
    var dl = ac.createDelay(2); dl.delayTime.value = 0.42;
    var fb = ac.createGain(); fb.gain.value = 0.38;
    var lp = ac.createBiquadFilter(); lp.type = 'lowpass'; lp.frequency.value = 2200;
    delayIn.connect(dl); dl.connect(lp); lp.connect(fb); fb.connect(dl); lp.connect(music); delayIn.connect(music);
    // rolling rumble: looped brown noise through a low-pass filter
    var len = ac.sampleRate * 2, buf = ac.createBuffer(1, len, ac.sampleRate), d = buf.getChannelData(0), last = 0;
    for (var i = 0; i < len; i++) { var w = Math.random() * 2 - 1; last = (last + 0.02 * w) / 1.02; d[i] = last * 3.5; }
    var src = ac.createBufferSource(); src.buffer = buf; src.loop = true;
    rollFilter = ac.createBiquadFilter(); rollFilter.type = 'lowpass'; rollFilter.frequency.value = 380;
    rollGain = ac.createGain(); rollGain.gain.value = 0;
    src.connect(rollFilter); rollFilter.connect(rollGain); rollGain.connect(sfx); src.start();
    startMusic();
  }

  function env(g, t, a, peak, dec) {
    g.gain.cancelScheduledValues(t);
    g.gain.setValueAtTime(0.0001, t);
    g.gain.exponentialRampToValueAtTime(peak, t + a);
    g.gain.exponentialRampToValueAtTime(0.0001, t + a + dec);
  }
  function tone(type, f0, f1, dur, vol, when, dest) {
    if (!ac) return;
    var t = ac.currentTime + (when || 0);
    var o = ac.createOscillator(), g = ac.createGain();
    o.type = type; o.frequency.setValueAtTime(f0, t);
    if (f1 && f1 !== f0) o.frequency.exponentialRampToValueAtTime(f1, t + dur);
    env(g, t, 0.006, vol, dur);
    o.connect(g); g.connect(dest || sfx); o.start(t); o.stop(t + dur + 0.05);
  }
  function noise(dur, freq, q, vol, when) {
    if (!ac) return;
    var t = ac.currentTime + (when || 0);
    var n = Math.floor(ac.sampleRate * dur), b = ac.createBuffer(1, n, ac.sampleRate), d = b.getChannelData(0);
    for (var i = 0; i < n; i++) d[i] = (Math.random() * 2 - 1) * (1 - i / n);
    var s = ac.createBufferSource(); s.buffer = b;
    var f = ac.createBiquadFilter(); f.type = 'bandpass'; f.frequency.value = freq; f.Q.value = q;
    var g = ac.createGain(); g.gain.value = vol;
    s.connect(f); f.connect(g); g.connect(sfx); s.start(t);
  }

  // gentle generative ambience: slow pentatonic notes through an echo
  var SCALE = [196.0, 220.0, 261.6, 293.7, 329.6, 392.0, 440.0, 523.3];
  function startMusic() {
    if (musicTimer) return;
    var step = function () {
      if (ac && enabled && document.visibilityState !== 'hidden') {
        var t = ac.currentTime;
        var f = SCALE[Math.floor(Math.random() * SCALE.length)];
        [f, f * 1.5].forEach(function (fr, i) {
          var o = ac.createOscillator(), g = ac.createGain();
          o.type = 'sine'; o.frequency.value = fr * (Math.random() < 0.3 ? 0.5 : 1);
          g.gain.setValueAtTime(0.0001, t);
          g.gain.exponentialRampToValueAtTime(i ? 0.05 : 0.11, t + 1.2);
          g.gain.exponentialRampToValueAtTime(0.0001, t + 5.5);
          o.connect(g); g.connect(delayIn); o.start(t); o.stop(t + 6);
        });
      }
      musicTimer = setTimeout(step, 2600 + Math.random() * 3200);
    };
    musicTimer = setTimeout(step, 1200);
  }

  var S = {
    init: init,
    setEnabled: function (on) {
      enabled = on;
      if (master) master.gain.setTargetAtTime(on ? 1 : 0, ac.currentTime, 0.05);
    },
    isEnabled: function () { return enabled; },
    roll: function (speed) { // 0..1 continuous rumble
      if (!ac) return;
      rollGain.gain.setTargetAtTime(0.55 * speed, ac.currentTime, 0.05);
      rollFilter.frequency.setTargetAtTime(260 + 260 * speed, ac.currentTime, 0.1);
    },
    tap: function () { tone('sine', 1400, 1100, 0.05, 0.08); },
    snap: function () { tone('triangle', 1760, 1320, 0.07, 0.12); tone('sine', 880, 880, 0.25, 0.08, 0.02); },
    illusion: function () {
      tone('sine', 660, 990, 0.45, 0.12); tone('sine', 990, 1485, 0.5, 0.07, 0.05); tone('triangle', 1320, 1980, 0.4, 0.04, 0.09);
    },
    bounce: function () { tone('sine', 170, 70, 0.14, 0.35); },
    land: function () { tone('sine', 140, 50, 0.22, 0.5); noise(0.08, 300, 1, 0.3); },
    ramp: function (up) { tone('sine', up ? 220 : 330, up ? 330 : 200, 0.35, 0.06); },
    start: function () { tone('triangle', 440, 660, 0.12, 0.08); },
    stop: function () { tone('triangle', 520, 360, 0.12, 0.08); },
    win: function () {
      noise(0.35, 2200, 0.8, 0.5); tone('square', 420, 300, 0.08, 0.06); tone('square', 380, 260, 0.08, 0.05, 0.06);
      [523.3, 659.3, 784.0, 1046.5].forEach(function (f, i) { tone('triangle', f, f, 0.5, 0.12, 0.2 + i * 0.09); });
    },
    hint: function () { tone('sine', 784, 784, 0.3, 0.08); tone('sine', 1175, 1175, 0.35, 0.06, 0.1); },
    // a turning platform: a short mechanical clack and a sliding hum
    rotate: function () { noise(0.05, 1800, 2, 0.35); tone('triangle', 180, 240, 0.26, 0.09); noise(0.06, 900, 2, 0.3, 0.24); },
    blocked: function () { tone('square', 150, 120, 0.09, 0.05); tone('square', 150, 120, 0.09, 0.04, 0.11); },
    press: function () { tone('square', 900, 600, 0.04, 0.05); tone('sine', 300, 180, 0.12, 0.25); },
    gem: function () { [1318.5, 1568, 2093].forEach(function (f, i) { tone('sine', f, f * 1.01, 0.35, 0.07, i * 0.05); }); },
    open: function () { tone('sine', 392, 784, 0.5, 0.08); tone('triangle', 587, 1175, 0.55, 0.05, 0.08); noise(0.4, 1200, 0.7, 0.18); },
    rise: function () { tone('sine', 196, 392, 0.45, 0.12); tone('triangle', 294, 588, 0.5, 0.05, 0.05); },
    ending: function () {
      if (!ac) return;
      var t = ac.currentTime;
      [55, 82.4, 110, 164.8].forEach(function (f, i) {
        var o = ac.createOscillator(), g = ac.createGain();
        o.type = i % 2 ? 'triangle' : 'sine'; o.frequency.value = f;
        g.gain.setValueAtTime(0.0001, t);
        g.gain.exponentialRampToValueAtTime(0.16 / (i + 1), t + 4);
        g.gain.exponentialRampToValueAtTime(0.0001, t + 16);
        o.connect(g); g.connect(master); o.start(t); o.stop(t + 16.5);
      });
    }
  };
  root.SFX = S;
})(this);
