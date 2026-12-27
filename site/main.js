// Skald · web: formas de Material 3 Expressive, portada con scroll, parallax, entradas y el selector de dispositivo.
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
    const k = svg.dataset.shape;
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

  // El encabezado puede quedar fijo, así que sus entradas no esperan al scroll (la última no saldría).
  requestAnimationFrame(() => $$('.hero .reveal').forEach((el) => el.classList.add('in')));

  // ── Parallax y giro con el scroll, suavizado (lerp) para que se sienta fluido
  const movers = $$('[data-depth],[data-spin]');
  const hero = $('.hero');
  let smooth = scrollY, running = false;

  // Al empezar a bajar el encabezado se queda fijo: el arco gira y la portada del centro cambia tres
  // veces (música, audiolibros, pódcast). Después la página sigue bajando.
  const pin = $('.hero-pin');
  const orbit = $('.orbit');
  const tiles = $$('.tile');
  const now = $('.now>img');
  const playBtn = $('.p1');
  const wide = matchMedia('(min-width: 1101px)');
  // x (% desde el centro), y, giro
  const ARC = [[-62, 640, 8], [-47, 456, 24], [-38, 236, 44], [-24, 90, -20], [24, 106, 22], [38, 252, -38], [47, 472, -22], [62, 656, -6]];
  const SEQ = [
    ['img/covers/al-tidewater.jpg', 'La mer', 'Claude Debussy', 'Lossless audio', 'FLAC straight from your server'],
    ['img/covers/bk-oz.jpg', 'The Wonderful Wizard of Oz', 'L. Frank Baum', 'Chapters', 'bookmarks and speed for each book'],
    ['img/covers/bk-moby.jpg', 'Moby-Dick', 'Herman Melville', 'Sleep timer', 'shake to keep listening'],
    ['img/covers/pc-harbour.jpg', 'Harbour Lights', 'Podcast', 'Podcasts', 'progress saved to your server'],
  ];
  SEQ.forEach(([src]) => { new Image().src = src; });
  let step = 0, run = 0;
  const show = (k) => {
    step = k;
    const [src, title, artist, tag, note] = SEQ[k];
    now.src = src;
    $('b', playBtn).textContent = title; $('small', playBtn).textContent = artist;
    $('.p2 b').textContent = tag; $('.p2 small').textContent = note;
    playBtn.setAttribute('aria-pressed', 'false');
    now.classList.remove('swap'); void now.offsetWidth; now.classList.add('swap');
  };
  // Solo se fija si el encabezado cabe entero en la ventana; si no, se cortaría por abajo.
  const measure = () => {
    const fits = !reduce && hero.offsetHeight <= innerHeight * 1.12;
    pin.classList.toggle('pinned', fits);
    run = fits ? Math.round(innerHeight * 1.05) : hero.offsetHeight * 0.6;
    pin.style.setProperty('--run', run + 'px');
    pin.style.setProperty('--top', Math.min(pin.getBoundingClientRect().top + scrollY, innerHeight - hero.offsetHeight) + 'px');
  };
  const wheel = () => {
    const p = Math.min(1, Math.max(0, smooth / run));
    const k = Math.round(p * (SEQ.length - 1));
    if (k !== step) show(k);
    orbit.style.setProperty('--p', p.toFixed(3));
    tiles.forEach((tile, i) => {
      if (!wide.matches) return ['--x', '--y', '--r'].forEach((v, n) => tile.style.setProperty(v, ARC[i + 1][n] + ['', 'px', 'deg'][n]));
      const at = (i + 1 + p * (SEQ.length - 1)) % (ARC.length - 1);
      const n = Math.floor(at), f = at - n;
      const [x, y, r] = ARC[n].map((v, m) => v + (ARC[n + 1][m] - v) * f);
      tile.style.setProperty('--x', x.toFixed(2));
      tile.style.setProperty('--y', y.toFixed(1) + 'px');
      tile.style.setProperty('--r', r.toFixed(1) + 'deg');
    });
  };

  const frame = () => {
    smooth += (scrollY - smooth) * 0.14;
    wheel();
    const vh = innerHeight;
    for (const el of movers) {
      const depth = parseFloat(el.dataset.depth || 0), spin = parseFloat(el.dataset.spin || 0);
      const r = el.getBoundingClientRect();
      const off = r.top + r.height / 2 + (scrollY - smooth) - vh / 2; // posición suavizada respecto al centro
      let t = `translate3d(0,${(-off * depth).toFixed(1)}px,0)`;
      if (spin) t += ` rotate(${(smooth * spin).toFixed(2)}deg)`;
      el.style.transform = t;
    }
    const still = Math.abs(scrollY - smooth) < 0.3;
    running = !still;
    if (running) requestAnimationFrame(frame);
  };
  const kick = () => { if (!running) { running = true; requestAnimationFrame(frame); } };

  addEventListener('scroll', () => {
    bar.classList.toggle('scrolled', scrollY > 8);
    spy();
    if (!reduce) kick();
  }, { passive: true });
  addEventListener('resize', () => { measure(); spy(); if (!reduce) kick(); });
  measure();
  if (!reduce) kick();
  spy();

  // ── Portada: tocar una portada la pone a sonar; el ratón mueve el arco
  for (const tile of $$('.tile')) {
    tile.addEventListener('click', () => {
      const img = $('img', tile), title = $('b', playBtn), artist = $('small', playBtn);
      const playing = now.getAttribute('src');
      now.src = img.getAttribute('src'); img.src = playing;
      const was = [title.textContent, artist.textContent];
      title.textContent = tile.dataset.title; artist.textContent = tile.dataset.artist;
      [tile.dataset.title, tile.dataset.artist] = was;
      tile.setAttribute('aria-label', `Play ${was[0]} by ${was[1]}`);
      playBtn.setAttribute('aria-pressed', 'false');
      SEQ[step] = [now.getAttribute('src'), title.textContent, artist.textContent, SEQ[step][3], SEQ[step][4]];
      if (!reduce) { now.classList.remove('swap'); void now.offsetWidth; now.classList.add('swap'); }
    });
  }
  const toggle = (b) => b.addEventListener('click', () => b.setAttribute('aria-pressed', b.getAttribute('aria-pressed') !== 'true'));
  toggle(playBtn); toggle($('.heart'));
  if (!reduce && matchMedia('(pointer: fine)').matches) {
    hero.addEventListener('pointermove', (e) => {
      const r = hero.getBoundingClientRect();
      orbit.style.setProperty('--mx', ((e.clientX - r.left) / r.width - 0.5).toFixed(3));
      orbit.style.setProperty('--my', ((e.clientY - r.top) / r.height - 0.5).toFixed(3));
    });
    hero.addEventListener('pointerleave', () => { orbit.style.setProperty('--mx', 0); orbit.style.setProperty('--my', 0); });
  }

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
  document.fonts?.ready.then(() => { measure(); placeSeg($('[aria-selected=true]', seg)); spy(); });

  // ── El archivo para este dispositivo, marcado
  const ua = navigator.userAgent;
  const kind = /Android/i.test(ua) ? (/\bTV\b|AFT|BRAVIA|MiTV|Chromecast|GoogleTV|Android TV/i.test(ua) ? 'tv' : 'phone') : null;
  if (kind) $(`.file[data-kind=${kind}]`)?.classList.add('best');
})();
