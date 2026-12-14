// Skald · web: formas de Material 3 Expressive, parallax suavizado, entradas y el selector de dispositivo.
(() => {
  const reduce = matchMedia('(prefers-reduced-motion: reduce)').matches;
  const $ = (s, el = document) => el.querySelector(s);
  const $$ = (s, el = document) => [...el.querySelectorAll(s)];

  // ── Formas: un círculo con ondas suaves (galleta, trébol, sol, hexágono redondeado)
  const SHAPES = {
    cookie: { n: 9, a: 0.085, rot: 0 },
    clover: { n: 4, a: 0.2, rot: 45 },
    sunny: { n: 12, a: 0.04, rot: 0 },
    hex: { n: 6, a: 0.11, rot: 30 },
  };
  const STEPS = 240;
  const radii = (k) => {
    const { n, a } = SHAPES[k];
    return Array.from({ length: STEPS }, (_, i) => 0.5 - a * (1 - Math.cos(n * (i / STEPS) * 2 * Math.PI)) / 2);
  };
  const R = Object.fromEntries(Object.keys(SHAPES).map((k) => [k, radii(k)]));
  const path = (r, rot = 0) => {
    let d = '';
    for (let i = 0; i < STEPS; i++) {
      const t = (i / STEPS) * 2 * Math.PI + (rot * Math.PI) / 180;
      d += (i ? 'L' : 'M') + (50 + 100 * r[i] * Math.cos(t)).toFixed(2) + ',' + (50 + 100 * r[i] * Math.sin(t)).toFixed(2);
    }
    return d + 'Z';
  };
  for (const svg of $$('svg.shape')) {
    svg.setAttribute('viewBox', '0 0 100 100');
    const p = document.createElementNS('http://www.w3.org/2000/svg', 'path');
    const k = svg.dataset.shape || svg.dataset.from;
    p.setAttribute('d', path(R[k], SHAPES[k].rot));
    svg.appendChild(p);
  }

  // ── Barra: fondo al bajar; pestañas que siguen la sección visible
  const bar = $('.bar');
  const tabs = $('.tabs');
  const ind = $('.tabs-ind');
  const moveInd = (a) => {
    if (!a) { tabs.classList.remove('has-ind'); return; }
    tabs.classList.add('has-ind');
    ind.style.width = a.offsetWidth + 'px';
    ind.style.transform = `translateX(${a.offsetLeft}px)`;
  };
  const links = $$('.tabs a');
  const sections = links.map((a) => $(a.getAttribute('href')));
  const spy = () => {
    const y = innerHeight * 0.35;
    let cur = null;
    sections.forEach((s, i) => { const r = s.getBoundingClientRect(); if (r.top < y && r.bottom > y) cur = links[i]; });
    links.forEach((a) => (a === cur ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current')));
    moveInd(cur);
  };

  // ── Entradas escalonadas
  const io = new IntersectionObserver((es) => es.forEach((e) => {
    if (!e.isIntersecting) return;
    e.target.classList.add('in');
    io.unobserve(e.target);
  }), { rootMargin: '0px 0px -8% 0px' });
  for (const sec of $$('section, footer')) {
    $$('.reveal', sec).forEach((el, i) => { el.style.setProperty('--d', Math.min(i, 8) * 70 + 'ms'); io.observe(el); });
  }

  // ── Parallax y giro con el scroll, suavizado (lerp) para que se sienta fluido
  const movers = $$('[data-depth],[data-spin]');
  const morph = $('svg.morph');
  const morphPath = morph && morph.querySelector('path');
  const hero = $('.hero');
  const phone = $('[data-tilt]');
  let tx = 0, ty = 0, tiltX = 0, tiltY = 0;
  let smooth = scrollY, running = false;

  const frame = () => {
    smooth += (scrollY - smooth) * 0.14;
    tiltX += (tx - tiltX) * 0.1; tiltY += (ty - tiltY) * 0.1;
    const vh = innerHeight;
    for (const el of movers) {
      const depth = parseFloat(el.dataset.depth || 0), spin = parseFloat(el.dataset.spin || 0);
      const r = el.getBoundingClientRect();
      const off = r.top + r.height / 2 + (scrollY - smooth) - vh / 2; // posición suavizada respecto al centro
      let t = `translate3d(0,${(-off * depth).toFixed(1)}px,0)`;
      if (spin) t += ` rotate(${(smooth * spin).toFixed(2)}deg)`;
      if (el === phone) t += ` perspective(900px) rotateX(${tiltY.toFixed(2)}deg) rotateY(${tiltX.toFixed(2)}deg)`;
      el.style.transform = t;
    }
    if (morphPath) {
      const p = Math.min(1, Math.max(0, smooth / (hero.offsetHeight * 0.9)));
      const a = R[morph.dataset.from], b = R[morph.dataset.to];
      const e = p * p * (3 - 2 * p);
      const mix = a.map((v, i) => v + (b[i] - v) * e);
      morphPath.setAttribute('d', path(mix, SHAPES[morph.dataset.from].rot * (1 - e) + SHAPES[morph.dataset.to].rot * e));
    }
    const still = Math.abs(scrollY - smooth) < 0.3 && Math.abs(tx - tiltX) < 0.02 && Math.abs(ty - tiltY) < 0.02;
    running = !still;
    if (running) requestAnimationFrame(frame);
  };
  const kick = () => { if (!running) { running = true; requestAnimationFrame(frame); } };

  addEventListener('scroll', () => {
    bar.classList.toggle('scrolled', scrollY > 8);
    spy();
    if (!reduce) kick();
  }, { passive: true });
  addEventListener('resize', () => { spy(); if (!reduce) kick(); });
  if (!reduce && phone && matchMedia('(pointer: fine)').matches) {
    hero.addEventListener('pointermove', (e) => {
      const r = hero.getBoundingClientRect();
      tx = ((e.clientX - r.left) / r.width - 0.5) * 14;
      ty = -((e.clientY - r.top) / r.height - 0.5) * 10;
      kick();
    });
    hero.addEventListener('pointerleave', () => { tx = 0; ty = 0; kick(); });
  }
  if (!reduce) kick();
  spy();

  // ── Selector Phone · Tablet · TV (pestañas accesibles, con flechas)
  const seg = $('.seg');
  const segInd = $('.seg-ind');
  const btns = $$('[role=tab]', seg);
  const placeSeg = (b) => { segInd.style.width = b.offsetWidth + 'px'; segInd.style.transform = `translateX(${b.offsetLeft}px)`; };
  const select = (b, focus) => {
    btns.forEach((x) => {
      const on = x === b;
      x.setAttribute('aria-selected', on);
      x.tabIndex = on ? 0 : -1;
      const icon = x.querySelector('.ms');
      icon.dataset.icon ??= icon.textContent;
      icon.textContent = on ? 'check' : icon.dataset.icon;
      const panel = document.getElementById(x.getAttribute('aria-controls'));
      panel.hidden = !on;
      if (on && !reduce) { panel.classList.remove('enter'); void panel.offsetWidth; panel.classList.add('enter'); }
    });
    placeSeg(b);
    if (focus) b.focus();
  };
  btns.forEach((b, i) => {
    b.addEventListener('click', () => select(b));
    b.addEventListener('keydown', (e) => {
      const d = e.key === 'ArrowRight' ? 1 : e.key === 'ArrowLeft' ? -1 : 0;
      if (d) { e.preventDefault(); select(btns[(i + d + btns.length) % btns.length], true); }
    });
  });
  select($('[aria-selected=true]', seg));
  addEventListener('resize', () => placeSeg($('[aria-selected=true]', seg)));
  document.fonts?.ready.then(() => { placeSeg($('[aria-selected=true]', seg)); spy(); });

  // ── El archivo para este dispositivo, marcado
  const ua = navigator.userAgent;
  const kind = /Android/i.test(ua) ? (/\bTV\b|AFT|BRAVIA|MiTV|Chromecast|GoogleTV|Android TV/i.test(ua) ? 'tv' : 'phone') : null;
  if (kind) $(`.file[data-kind=${kind}]`)?.classList.add('best');
})();
