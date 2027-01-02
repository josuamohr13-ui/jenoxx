"use strict";
/* JenoXx 3D-Vorschau: Spieler mit Cosmetics (WebGL). Die Dateien kommen fertig beleuchtet aus dem Spiel ("JXC4",
   siehe tools/cosmetic-thumbs/LIESMICH.txt) und gehen ohne Umwege in die Grafikkarte; zwischen den 16 Bildern
   rechnet der Shader weich ueber, deshalb laeuft alles mit voller Bildrate. */
const JX3D = (() => {
  /** Datei lesen: Spalten je Bild, gespeichert als Unterschied zum vorigen Bild. -> { ms, frames: [{ n, data }] } (12 Byte je Ecke) */
  function decode(buf) {
    const dv = new DataView(buf), b = new Uint8Array(buf);
    if (buf.byteLength < 10 || String.fromCharCode(b[0], b[1], b[2], b[3]) !== "JXC4") return null;
    const count = dv.getUint16(4, true), ms = dv.getUint16(6, true) || 188, art = !!b[8], frames = [];
    let o = 10 + count * 8, prev = null, pv = -1;
    for (let f = 0; f < count; f++) {
      const v = dv.getInt32(10 + f * 4, true) * 4, same = pv === v;
      const out = new ArrayBuffer(v * 12), pos = new Int16Array(out), col = new Uint8Array(out);
      for (let a = 0; a < 3; a++) {
        let last = 0;
        for (let k = 0, i = a; k < v; k++, i += 6) {
          const z = b[o + k] | b[o + v + k] << 8, d = (z >>> 1) ^ -(z & 1);
          last = pos[i] = (same ? prev.pos[i] : last) + d;
        }
        o += v * 2;
      }
      for (let a = 0; a < 6; a++) { // u, v, r, g, b, a
        let last = 0;
        for (let k = 0, i = 6 + a; k < v; k++, i += 12) last = col[i] = (same ? prev.col[i] : last) + b[o + k];
        o += v;
      }
      prev = { pos, col }; pv = v;
      frames.push({ n: v / 4, art: dv.getInt32(10 + count * 4 + f * 4, true), data: out });
    }
    return { ms, art, frames };
  }
  async function load(url) {
    const r = await fetch(url);
    if (!r.ok) throw new Error("not found");
    if (!("DecompressionStream" in window)) throw new Error("Browser zu alt");
    const d = decode(await new Response(r.body.pipeThrough(new DecompressionStream("gzip"))).arrayBuffer());
    if (!d) throw new Error("bad file");
    return d;
  }

  /** Bild fuer die Texturen. */
  async function picture(url) { const i = new Image(); i.src = url; await i.decode(); return i; }
  /** Farbe eines Eckpunkts mal Textur: kleine Bilder (atlas) oder die 4 x 4 Bilder der Animation (art), weich ueberblendet. */
  const TEX = "\n#ifdef GL_FRAGMENT_PRECISION_HIGH\nprecision highp float;\n#else\nprecision mediump float;\n#endif\n"
    + "varying vec4 vC;varying vec2 vT;uniform sampler2D atlas,art;uniform vec4 cell;uniform vec2 mode;"
    + "vec4 color(){vec2 u=clamp(vT,.003,.997);vec4 x=mode.x<.5?texture2D(atlas,vT):mix(texture2D(art,(u+cell.xy)*.25),texture2D(art,(u+cell.zw)*.25),mode.y);return x.a<.01?vec4(0.):vec4(x.rgb/x.a,x.a)*vC;}";
  const cellOf = (i) => [i % 4, i >> 2];
  function texture(gl, img) {
    const t = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, t);
    gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, true); gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img); gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL, false);
    const how = img.naturalWidth === 960 ? gl.LINEAR : gl.NEAREST; // nur Umhaenge sind glatt, alles andere hat harte Pixel
    for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, how], [gl.TEXTURE_MAG_FILTER, how], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
    return t;
  }

  // ---------- Matrizen (spaltenweise) ----------
  const mul = (a, b) => { const o = new Float32Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) { let s = 0; for (let k = 0; k < 4; k++) s += a[k * 4 + r] * b[c * 4 + k]; o[c * 4 + r] = s; } return o; };
  const rotY = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, 0, -s, 0, 0, 1, 0, 0, s, 0, c, 0, 0, 0, 0, 1]; };
  const rotX = (a) => { const c = Math.cos(a), s = Math.sin(a); return [1, 0, 0, 0, 0, c, s, 0, 0, -s, c, 0, 0, 0, 0, 1]; };
  const rotZ = (a) => { const c = Math.cos(a), s = Math.sin(a); return [c, s, 0, 0, -s, c, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1]; };
  const trans = (x, y, z) => [1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, x, y, z, 1];
  const RAD = Math.PI / 180, UNIT = [-1 / 32, 0, 0, 0, 0, -1 / 32, 0, 0, 0, 0, 1 / 32, 0, 0, 0, 0, 1];

  function program(gl, vs, fs, attribs, uniforms) {
    const sh = (t, s) => { const x = gl.createShader(t); gl.shaderSource(x, s); gl.compileShader(x); return x; };
    const p = gl.createProgram();
    gl.attachShader(p, sh(gl.VERTEX_SHADER, vs)); gl.attachShader(p, sh(gl.FRAGMENT_SHADER, fs));
    attribs.forEach((a, i) => gl.bindAttribLocation(p, i, a));
    gl.linkProgram(p);
    const u = {}; uniforms.forEach((n) => u[n] = gl.getUniformLocation(p, n));
    return { p, u };
  }

  // ---------- Skin ----------
  function box(out, X0, Y0, Z0, X1, Y1, Z1, u, v, w, h, d, th, inf) {
    const x0 = X0 - inf, x1 = X1 + inf, y0 = Y0 - inf, y1 = Y1 + inf, z0 = Z0 - inf, z1 = Z1 + inf;
    const face = (c, ru, rv, rw, rh, l) => { const uv = [[ru, rv], [ru + rw, rv], [ru + rw, rv + rh], [ru, rv + rh]]; for (let k = 0; k < 4; k++) out.push(c[k][0], c[k][1], c[k][2], uv[k][0] / 64, uv[k][1] / th, l); };
    face([[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]], u + d, v + d, w, h, .96);
    face([[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]], u + 2 * d + w, v + d, w, h, .74);
    face([[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]], u, v + d, d, h, .8);
    face([[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]], u + d + w, v + d, d, h, .7);
    face([[x1, y1, z1], [x0, y1, z1], [x0, y1, z0], [x1, y1, z0]], u + d, v, w, d, 1);
    face([[x1, y0, z1], [x0, y0, z1], [x0, y0, z0], [x1, y0, z0]], u + d + w, v, w, d, .5);
  }
  function skinShape(slim, legacy) {
    const head = [], body = [], aw = slim ? 3 : 4, th = legacy ? 32 : 64, B = (...a) => box(body, ...a);
    box(head, -4, 0, -4, 4, 8, 4, 0, 0, 8, 8, 8, th, 0); box(head, -4, 0, -4, 4, 8, 4, 32, 0, 8, 8, 8, th, .5);
    B(-4, -12, -2, 4, 0, 2, 16, 16, 8, 12, 4, th, 0);
    B(4, -12, -2, 4 + aw, 0, 2, 40, 16, aw, 12, 4, th, 0);
    B(-4 - aw, -12, -2, -4, 0, 2, legacy ? 40 : 32, legacy ? 16 : 48, aw, 12, 4, th, 0);
    B(-.1, -24, -2, 3.9, -12, 2, 0, 16, 4, 12, 4, th, 0);
    B(-3.9, -24, -2, .1, -12, 2, legacy ? 0 : 16, legacy ? 16 : 48, 4, 12, 4, th, 0);
    if (!legacy) {
      B(-4, -12, -2, 4, 0, 2, 16, 32, 8, 12, 4, th, .25); B(4, -12, -2, 4 + aw, 0, 2, 40, 32, aw, 12, 4, th, .25);
      B(-4 - aw, -12, -2, -4, 0, 2, 48, 48, aw, 12, 4, th, .25); B(-.1, -24, -2, 3.9, -12, 2, 0, 32, 4, 12, 4, th, .25);
      B(-3.9, -24, -2, .1, -12, 2, 0, 48, 4, 12, 4, th, .25);
    }
    return { head: new Float32Array(head), body: new Float32Array(body) };
  }
  // Notfall-Puppe, solange der Skin laedt (oder offline)
  function dummySkin() {
    const c = document.createElement("canvas"); c.width = 64; c.height = 64; const x = c.getContext("2d");
    const r = (col, X, Y, W, H) => { x.fillStyle = col; x.fillRect(X, Y, W, H); };
    r("#c99a76", 0, 0, 32, 16); r("#3a2b22", 8, 0, 8, 8); r("#3a2b22", 0, 8, 32, 2);
    r("#f4f7fc", 9, 12, 2, 1); r("#3b4252", 10, 12, 1, 1); r("#f4f7fc", 13, 12, 2, 1); r("#3b4252", 13, 12, 1, 1); r("#8a5a44", 11, 14, 2, 1);
    r("#e9ecf2", 16, 16, 24, 16); r("#c9ced9", 20, 20, 8, 1); r("#e9ecf2", 40, 16, 16, 6); r("#c99a76", 40, 22, 16, 10);
    r("#e9ecf2", 32, 48, 16, 6); r("#c99a76", 32, 54, 16, 10);
    r("#22242c", 0, 16, 16, 12); r("#0f1015", 0, 28, 16, 4); r("#22242c", 16, 48, 16, 12); r("#0f1015", 16, 60, 16, 4);
    return c;
  }

  /** Buehne auf einem Canvas. opts: { drag, spin, zoom, look } */
  function stage(cv, opts = {}) {
    const gl = cv.getContext("webgl", { antialias: true, alpha: true, premultipliedAlpha: false, powerPreference: "high-performance" });
    if (!gl) return null;
    const u32 = !!gl.getExtension("OES_element_index_uint");
    const shape = program(gl, "attribute vec3 p;attribute vec3 q;attribute vec4 c;attribute vec4 d;attribute vec2 t;uniform mat4 m;uniform float k;varying vec4 vC;varying vec2 vT;"
      + "void main(){float e=distance(p,q)>180.0?step(.5,k):k;gl_Position=m*vec4(mix(p,q,e),1.0);vC=mix(c,d,e);vT=t;}",
      TEX + "uniform float pass;void main(){vec4 c=color();if(c.a<.02||(pass<.5?c.a<.97:c.a>=.97))discard;gl_FragColor=c;}", ["p", "q", "c", "d", "t"], ["m", "k", "pass", "atlas", "art", "cell", "mode"]);
    const skin = program(gl, "attribute vec3 p;attribute vec2 uv;attribute float l;uniform mat4 m;varying vec2 vU;varying float vL;void main(){gl_Position=m*vec4(p,1.0);vU=uv;vL=l;}",
      "precision mediump float;uniform sampler2D t;varying vec2 vU;varying float vL;void main(){vec4 c=texture2D(t,vU);if(c.a<.1)discard;gl_FragColor=vec4(c.rgb*vL,1.0);}", ["p", "uv", "l"], ["m", "t"]);
    // ein gemeinsamer Index fuer alle Vierecke (0 1 2 / 0 2 3)
    const ib = gl.createBuffer(); let quads = 0;
    function need(n) {
      if (n <= quads) return;
      quads = Math.max(n, 4096);
      if (!u32) quads = Math.min(quads, 16383);
      const a = u32 ? new Uint32Array(quads * 6) : new Uint16Array(quads * 6);
      for (let i = 0, o = 0, b = 0; i < quads; i++, b += 4) { a[o++] = b; a[o++] = b + 1; a[o++] = b + 2; a[o++] = b; a[o++] = b + 2; a[o++] = b + 3; }
      gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, a, gl.STATIC_DRAW);
    }
    const base = opts.base || 20, sway = opts.sway || 9; // Blickwinkel, zu dem die Figur zurueckkehrt
    const S = { rotY: base, rotX: 4, spin: !!opts.spin, items: new Map(), mx: innerWidth / 2, my: innerHeight / 3 };
    let drag = null, vel = 0, release = -1e9, hy = 0, hp = 0, tex = null, head = null, body = null, seen = true, raf = 0, last = 0;
    let atlas = null;
    picture("cosmetics/atlas.png").then((i) => { atlas = texture(gl, i); }, () => {});
    const t0 = performance.now(), cache = new Map();

    function buffer(data) { const b = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, b); gl.bufferData(gl.ARRAY_BUFFER, data, gl.STATIC_DRAW); return b; }
    S.setSkin = (img, slim) => {
      tex = tex || gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, img);
      for (const [k, v] of [[gl.TEXTURE_MIN_FILTER, gl.NEAREST], [gl.TEXTURE_MAG_FILTER, gl.NEAREST], [gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE], [gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE]]) gl.texParameteri(gl.TEXTURE_2D, k, v);
      const m = skinShape(slim, (img.naturalHeight || img.height) === 32);
      if (head) { gl.deleteBuffer(head.b); gl.deleteBuffer(body.b); }
      head = { b: buffer(m.head), n: m.head.length / 24 }; body = { b: buffer(m.body), n: m.body.length / 24 }; need(body.n);
    };
    S.setSkin(dummySkin(), false);

    /** Cosmetic laden (bleibt danach in der Grafikkarte). onHead = dreht sich mit dem Kopf. */
    S.wear = async (slot, id, onHead) => {
      const e = { id, onHead, it: null }; S.items.set(slot, e);
      if (!cache.has(id)) {
        cache.set(id, load("cosmetics/" + id + ".jxz").then(async (d) => ({ ms: d.ms, art: d.art ? texture(gl, await picture("cosmetics/" + id + ".webp")) : null, frames: d.frames.map((f) => ({ n: f.n, art: f.art, b: buffer(f.data) })), max: Math.max(...d.frames.map((f) => f.n)) })));
        if (cache.size > 40) { // aeltestes, das niemand traegt, wieder freigeben
          for (const [k, p] of cache) if (k !== id && ![...S.items.values()].some((x) => x.id === k)) { cache.delete(k); p.then((x) => { x.frames.forEach((f) => gl.deleteBuffer(f.b)); if (x.art) gl.deleteTexture(x.art); }, () => {}); break; }
        }
      }
      try { const it = await cache.get(id); need(it.max); e.it = it; } catch (err) { cache.delete(id); if (S.items.get(slot) === e) S.items.delete(slot); throw err; }
    };
    S.take = (slot) => S.items.delete(slot);
    S.clear = () => S.items.clear();

    if (opts.drag !== false) {
      cv.style.touchAction = "pan-y"; cv.style.cursor = "grab";
      cv.addEventListener("pointerdown", (e) => { drag = { x: e.clientX, y: e.clientY }; vel = 0; cv.setPointerCapture(e.pointerId); cv.style.cursor = "grabbing"; });
      cv.addEventListener("pointermove", (e) => { if (!drag) return; const dx = e.clientX - drag.x; S.rotY += dx * .5; vel = dx * .5; S.rotX = Math.max(-30, Math.min(35, S.rotX + (e.clientY - drag.y) * .3)); drag = { x: e.clientX, y: e.clientY }; });
      const up = () => { if (drag) { drag = null; release = performance.now(); cv.style.cursor = "grab"; } };
      cv.addEventListener("pointerup", up); cv.addEventListener("pointercancel", up);
    }
    addEventListener("pointermove", (e) => { S.mx = e.clientX; S.my = e.clientY; }, { passive: true });

    function skinPart(m, mat) {
      gl.uniformMatrix4fv(skin.u.m, false, mat); gl.bindBuffer(gl.ARRAY_BUFFER, m.b);
      gl.vertexAttribPointer(0, 3, gl.FLOAT, false, 24, 0); gl.vertexAttribPointer(1, 2, gl.FLOAT, false, 24, 12); gl.vertexAttribPointer(2, 1, gl.FLOAT, false, 24, 20);
      gl.drawElements(gl.TRIANGLES, m.n * 6, u32 ? gl.UNSIGNED_INT : gl.UNSIGNED_SHORT, 0);
    }
    function item(it, mat, now) {
      const f = (now - t0) / it.ms, n = it.frames.length, i = Math.floor(f) % n, a = it.frames[i], z = it.frames[(i + 1) % n], soft = a.n === z.n, b = soft ? z : a;
      if (!a.n) return;
      const type = u32 ? gl.UNSIGNED_INT : gl.UNSIGNED_SHORT, plain = Math.min(a.n - a.art, quads), k = f - Math.floor(f);
      gl.uniformMatrix4fv(shape.u.m, false, mat); gl.uniform1f(shape.u.k, soft ? f - Math.floor(f) : 0);
      gl.bindBuffer(gl.ARRAY_BUFFER, a.b); gl.vertexAttribPointer(0, 3, gl.SHORT, false, 12, 0); gl.vertexAttribPointer(2, 4, gl.UNSIGNED_BYTE, true, 12, 8); gl.vertexAttribPointer(4, 2, gl.UNSIGNED_BYTE, true, 12, 6);
      gl.bindBuffer(gl.ARRAY_BUFFER, b.b); gl.vertexAttribPointer(1, 3, gl.SHORT, false, 12, 0); gl.vertexAttribPointer(3, 4, gl.UNSIGNED_BYTE, true, 12, 8);
      if (plain > 0) { gl.uniform2f(shape.u.mode, 0, 0); gl.drawElements(gl.TRIANGLES, plain * 6, type, 0); }
      if (a.art && it.art) {
        gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, it.art); gl.activeTexture(gl.TEXTURE0);
        gl.uniform2f(shape.u.mode, 1, k); gl.uniform4f(shape.u.cell, ...cellOf(i), ...cellOf((i + 1) % n));
        gl.drawElements(gl.TRIANGLES, Math.min(a.art, quads - plain) * 6, type, plain * 6 * (u32 ? 4 : 2));
      }
    }
    let size = [0, 0];
    const measure = () => { const d = Math.min(2, devicePixelRatio || 1); size = [Math.max(1, Math.round(cv.clientWidth * d)), Math.max(1, Math.round(cv.clientHeight * d))]; };
    measure(); if ("ResizeObserver" in window) new ResizeObserver(measure).observe(cv); else addEventListener("resize", measure);

    function frame(now) {
      raf = seen && !document.hidden ? requestAnimationFrame(frame) : 0;
      const dt = Math.min(50, now - last) / 16.7; last = now;
      const [w, h] = size; if (cv.width !== w || cv.height !== h) { cv.width = w; cv.height = h; }
      const t = (now - t0) / 1000;
      if (!drag) {
        S.rotY += vel * dt; vel *= Math.pow(.93, dt); // laeuft nach dem Loslassen weich aus
        if (S.spin) S.rotY += .45 * dt;
        else if (now - release > 2600 && Math.abs(vel) < .05) { const g = S.rotY - (base + Math.sin(t * .5) * sway), d = ((g + 180) % 360 + 360) % 360 - 180; S.rotY -= d * (1 - Math.pow(.97, dt)); S.rotX += (4 - S.rotX) * (1 - Math.pow(.96, dt)); }
      }
      // Kopf schaut zur Maus; die Drehung des Koerpers wird herausgerechnet
      const r = cv.getBoundingClientRect(), look = Math.max(-60, Math.min(60, (S.mx - r.left - r.width / 2) / Math.max(300, r.width) * 90));
      const ty = Math.max(-70, Math.min(70, look - (((S.rotY + 180) % 360 + 360) % 360 - 180))), tp = Math.max(-25, Math.min(30, (S.my - r.top - r.height * .3) / Math.max(300, r.height) * 60)), e = 1 - Math.pow(.9, dt);
      hy += (ty - hy) * e; hp += (tp - hp) * e;
      const fl = 1 / Math.tan(15 * RAD), D = (opts.zoom || 108) * Math.max(1, .74 * h / w), n = 1, fa = 600;
      const P = [fl * h / w, 0, 0, 0, 0, fl, 0, 0, 0, 0, (fa + n) / (n - fa), -1, 0, 0, 2 * fa * n / (n - fa), 0];
      const V = mul(mul(mul(mul(P, [-1, 0, 0, 0, 0, 1, 0, 0, 0, 0, -1, 0, 0, 0, -D, 1]), rotX(S.rotX * RAD)), rotY(S.rotY * RAD)), trans(0, 5 + Math.sin(t * 2) * .22, 0));
      const H = mul(mul(mul(V, rotY(hy * RAD)), rotX(-hp * RAD)), rotZ(Math.sin(t * 1.3) * .045));
      gl.viewport(0, 0, w, h); gl.clearColor(0, 0, 0, 0); gl.depthMask(true); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.enable(gl.DEPTH_TEST); gl.disable(gl.BLEND); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, ib);
      for (let i = 0; i < 4; i++) gl.enableVertexAttribArray(i);
      gl.disableVertexAttribArray(3); gl.disableVertexAttribArray(4);
      gl.useProgram(skin.p); gl.bindTexture(gl.TEXTURE_2D, tex); skinPart(body, V); skinPart(head, H);
      if (!atlas) return;
      gl.enableVertexAttribArray(3); gl.enableVertexAttribArray(4); gl.useProgram(shape.p); gl.bindTexture(gl.TEXTURE_2D, atlas); gl.uniform1i(shape.u.atlas, 0); gl.uniform1i(shape.u.art, 1);
      const VU = mul(V, UNIT), HU = mul(H, UNIT);
      // erst alles Feste, dann Glas und Licht darueber (ohne sich gegenseitig zu verdecken)
      gl.uniform1f(shape.u.pass, 0); for (const x of S.items.values()) if (x.it) item(x.it, x.onHead ? HU : VU, now);
      gl.enable(gl.BLEND); gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false);
      gl.uniform1f(shape.u.pass, 1); for (const x of S.items.values()) if (x.it) item(x.it, x.onHead ? HU : VU, now);
    }
    const wake = () => { if (!raf && seen && !document.hidden) { last = performance.now(); raf = requestAnimationFrame(frame); } };
    if ("IntersectionObserver" in window) new IntersectionObserver((x) => { seen = x[0].isIntersecting; wake(); }, { rootMargin: "80px" }).observe(cv);
    document.addEventListener("visibilitychange", wake);
    wake();
    return S;
  }
  /** Skin eines Spielers laden (ueber den JenoXx-Server). -> true, wenn gefunden */
  async function playerSkin(st, name) {
    const r = await fetch("shop/skin?name=" + encodeURIComponent(name)).catch(() => null);
    if (!r || !r.ok) return false;
    const img = new Image(); img.src = URL.createObjectURL(await r.blob());
    try { await img.decode(); } catch (e) { return false; }
    let slim = r.headers.get("x-slim");
    if (slim == null) { // ohne Angabe: schmale Arme erkennt man an der leeren Spalte neben dem rechten Arm
      try { const c = document.createElement("canvas"); c.width = c.height = 64; const x = c.getContext("2d"); x.drawImage(img, 0, 0); slim = img.naturalHeight === 64 && x.getImageData(54, 20, 1, 1).data[3] === 0 ? "1" : "0"; } catch (e) { slim = "0"; }
    }
    // Alte Skins haben eine komplett gefuellte Hut-Flaeche; die zeigt auch Minecraft nicht an
    const c = document.createElement("canvas"); c.width = img.naturalWidth; c.height = img.naturalHeight;
    const g = c.getContext("2d", { willReadFrequently: true }); g.drawImage(img, 0, 0); const k = c.width / 64, d = g.getImageData(32 * k, 0, 32 * k, 16 * k).data;
    let full = true; for (let i = 3; i < d.length && full; i += 4) full = d[i] > 127; if (full) g.clearRect(32 * k, 0, 32 * k, 16 * k);
    st.setSkin(c, slim === "1"); st.own = true; st.skinImg = c;
    return true;
  }
  /** Steve (Standard-Skin von Minecraft, direkt von Mojangs Textur-Server), solange kein eigener Skin geladen ist */
  async function steve(st) {
    const img = new Image(); img.crossOrigin = "anonymous"; img.src = "https://textures.minecraft.net/texture/31f477eb1a7beee631c2ca64d06f8f68fa93a3386d04452ab27f43acdf1b60cb";
    try { await img.decode(); if (!st.own) st.setSkin(img, false); } catch (e) {}
  }
  return { decode, load, picture, texture, cellOf, TEX, stage, playerSkin, steve };
})();
