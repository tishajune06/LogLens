/* Animated background: drifting coloured lights, a mouse spotlight and floating dust. */
(() => {
  const cv = document.getElementById('bg'), g = cv.getContext('2d');
  let W, H, dpr, mx = .5, my = .4, smx = .5, smy = .4;
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;

  function resize() {
    dpr = Math.min(devicePixelRatio || 1, 1.5);
    W = innerWidth; H = innerHeight;
    cv.width = W * dpr; cv.height = H * dpr;
    g.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  addEventListener('resize', resize); resize();
  addEventListener('pointermove', e => { mx = e.clientX / W; my = e.clientY / H; });

  const palette = ['56,232,255', '139,123,255', '255,93,158', '61,245,176', '255,200,87', '80,120,255'];
  const lights = palette.map((c, i) => ({
    c, r: .26 + Math.random() * .2,
    fx: .00011 + Math.random() * .00022, fy: .00009 + Math.random() * .00022,
    px: Math.random() * 6.28, py: Math.random() * 6.28,
    ax: .22 + Math.random() * .26, ay: .18 + Math.random() * .26,
    a: i < 3 ? .30 : .20
  }));
  const dust = Array.from({ length: 70 }, () => ({
    x: Math.random(), y: Math.random(), z: .3 + Math.random(), s: .0000 + Math.random() * .00006, p: Math.random() * 6
  }));

  function draw(t) {
    g.globalCompositeOperation = 'source-over';
    g.fillStyle = '#060714'; g.fillRect(0, 0, W, H);
    g.globalCompositeOperation = 'lighter';
    smx += (mx - smx) * .04; smy += (my - smy) * .04;

    for (const l of lights) {
      const x = W * (.5 + Math.sin(t * l.fx + l.px) * l.ax + (smx - .5) * .06);
      const y = H * (.5 + Math.cos(t * l.fy + l.py) * l.ay + (smy - .5) * .06);
      const R = Math.min(W, H) * l.r * 1.7;
      const gr = g.createRadialGradient(x, y, 0, x, y, R);
      gr.addColorStop(0, `rgba(${l.c},${l.a})`);
      gr.addColorStop(.5, `rgba(${l.c},${l.a * .3})`);
      gr.addColorStop(1, `rgba(${l.c},0)`);
      g.fillStyle = gr; g.fillRect(x - R, y - R, R * 2, R * 2);
    }

    // sweeping light beam
    const bx = W * (.5 + Math.sin(t * .00018) * .6);
    const beam = g.createLinearGradient(bx - 260, 0, bx + 260, H);
    beam.addColorStop(0, 'rgba(255,255,255,0)');
    beam.addColorStop(.5, 'rgba(180,220,255,.045)');
    beam.addColorStop(1, 'rgba(255,255,255,0)');
    g.fillStyle = beam; g.fillRect(0, 0, W, H);

    // cursor spotlight
    const sx = smx * W, sy = smy * H, sr = 240;
    const sp = g.createRadialGradient(sx, sy, 0, sx, sy, sr);
    sp.addColorStop(0, 'rgba(150,200,255,.13)'); sp.addColorStop(1, 'rgba(150,200,255,0)');
    g.fillStyle = sp; g.fillRect(sx - sr, sy - sr, sr * 2, sr * 2);

    // dust
    for (const d of dust) {
      d.y -= d.s * 16; d.x += Math.sin(t * .0004 + d.p) * .00018;
      if (d.y < -.02) { d.y = 1.02; d.x = Math.random(); }
      const a = (.25 + .35 * Math.sin(t * .0016 + d.p)) * d.z;
      g.fillStyle = `rgba(210,230,255,${Math.max(a, .05)})`;
      g.beginPath(); g.arc(d.x * W, d.y * H, d.z * 1.4, 0, 6.283); g.fill();
    }

    // vignette
    g.globalCompositeOperation = 'source-over';
    const v = g.createRadialGradient(W / 2, H / 2, Math.min(W, H) * .45, W / 2, H / 2, Math.max(W, H) * .8);
    v.addColorStop(0, 'rgba(6,7,20,0)'); v.addColorStop(1, 'rgba(6,7,20,.75)');
    g.fillStyle = v; g.fillRect(0, 0, W, H);

    if (!reduce) requestAnimationFrame(draw);
  }
  requestAnimationFrame(draw);
})();
