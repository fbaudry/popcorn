export function start() {
  const element = id => document.getElementById(id);
  const page = document.querySelector('main');
  const tv = element('tv'), nav = element('switch'), panel = element('privacy');
  const offline = element('offline');
  const demo = element('demo'), real = element('real'), mask = element('mask'), reveal = element('reveal');
  const footer = document.querySelector('footer');
  const label = element('state'), notice = element('notice'), fps = element('fps');
  let token = page.dataset.view, mode = page.dataset.mode || 'demo';
  let session, busy = false;

  function suspend() {
    session?.abort();
    session = null;
    tv.hidden = footer.hidden = mask.hidden = panel.hidden = offline.hidden = true;
    // Reset the backing store as well as hiding the last decoded picture.
    tv.width = tv.width;
    if (document.fullscreenElement) document.exitFullscreen().catch(() => {});
    label.classList.remove('live');
    label.textContent = 'En pause';
    fps.textContent = notice.textContent = '';
  }

  function expired() {
    suspend();
    nav.hidden = true;
    busy = true;
    notice.textContent = 'Session interrompue. Recharge la page pour reprendre la main.';
  }

  function display() {
    offline.hidden = true;
    demo.setAttribute('aria-pressed', String(mode === 'demo'));
    real.setAttribute('aria-pressed', String(mode !== 'demo'));
    mask.hidden = mode !== 'real';
    if (mode === 'private') {
      label.textContent = 'Mode privé';
      panel.hidden = false;
      return;
    }
    tv.hidden = footer.hidden = false;
    label.textContent = 'Connexion…';
    session = new AbortController();
    play(session.signal, token, expired, () => {
      if (mode === 'real') return select('private');
      suspend();
      label.textContent = 'Hors ligne';
      offline.hidden = false;
    });
  }

  async function select(next) {
    if (busy || next === mode) return;
    busy = true;
    suspend();
    try {
      const response = await fetch('./select', {
        method: 'POST', headers: {'X-Popcorn-View': token, 'X-Popcorn-Mode': next},
        signal: AbortSignal.timeout(9000), keepalive: next === 'private'
      });
      if (response.status === 503 && next === 'real') {
        notice.textContent = 'Émulateur Réel indisponible. Vérifie la fenêtre Android de ton Mac.';
      } else {
        if (!response.ok) return expired();
        token = await response.text();
        if (!token) return expired();
        mode = next;
      }
      busy = false;
      if (mode === 'real' && document.hidden) return select('private');
      display();
    } catch {
      expired();
    }
  }

  if (token) {
    nav.hidden = false;
    element('retry').onclick = () => { if (!offline.hidden && !busy) display(); };
    demo.onclick = () => select('demo');
    real.onclick = () => { if (mode === 'demo') select('private'); };
    mask.onclick = () => select('private');
    reveal.onclick = event => {
      if (event.isTrusted && mode === 'private' && !document.hidden) select('real');
    };
    document.addEventListener('visibilitychange', () => {
      if (document.hidden && mode === 'real') select('private');
    });
    window.addEventListener('pagehide', () => {
      if (mode === 'real') select('private');
    });
  }
  if (mode === 'private') suspend();
  display();
}

function play(signal, token, expired, unavailable) {
  // Every request belongs to one immutable viewer. Even completions already
  // in the renderer's task queue must ignore a revoked viewer.
  async function request(url, options) {
    const response = await fetch(url, {
      ...options,
      headers: token ? {...options.headers, 'X-Popcorn-View': token} : options.headers,
      signal: AbortSignal.any([signal, options.signal])
    });
    if (response.status === 403 && !signal.aborted) expired();
    if (response.status === 409 && !signal.aborted) unavailable();
    return response;
  }
  const tv = document.getElementById('tv');
  const label = document.getElementById('state');
  const notice = document.getElementById('notice');
  const full = document.getElementById('full');
  full.onclick = () => {
    tv.focus({preventScroll: true});
    tv.requestFullscreen().catch(() => { notice.textContent = 'Plein écran indisponible.'; });
  };

  const keys = new Map([
    ['ArrowLeft', 'left'], ['ArrowUp', 'up'], ['ArrowDown', 'down'], ['ArrowRight', 'right'],
    ['Enter', 'ok'], ['Backspace', 'back'], ['Escape', 'back'], [' ', 'play']
  ]);
  const pending = [];
  let sending = false;
  async function sendKeys() {
    if (sending) return;
    sending = true;
    try {
      while (pending.length) {
        const response = await request('./key', {
          method: 'POST', headers: {'X-Popcorn-Key': pending.shift()},
          signal: AbortSignal.timeout(3000)
        });
        if (signal.aborted) return;
        if (!response.ok) throw Error();
        notice.textContent = '';
        if (wakePng) wakePng();
      }
    } catch {
      pending.length = 0;
      if (signal.aborted) return;
      notice.textContent = 'Commande non envoyée. Vérifie que l’émulateur est actif.';
    } finally {
      sending = false;
    }
  }

  window.addEventListener('keydown', event => {
    const key = keys.get(event.key);
    if (!key || event.defaultPrevented || event.isComposing || event.metaKey || event.ctrlKey ||
        event.altKey || event.shiftKey || document.hidden) return;
    if (event.key === 'Escape' && document.fullscreenElement) return;
    if (event.target.tagName === 'BUTTON' && (key === 'ok' || key === 'play')) return;
    event.preventDefault();
    if (!label.classList.contains('live')) return;
    // Keep rapid taps in order. Never queue a backlog when an arrow is held.
    if (event.repeat && (!event.key.startsWith('Arrow') || sending)) return;
    if (pending.length >= 4) return;
    if (event.target.tagName === 'BUTTON') tv.focus({preventScroll: true});
    const cap = document.getElementById(key);
    cap.classList.add('pressed');
    clearTimeout(cap.release);
    cap.release = setTimeout(() => cap.classList.remove('pressed'), 160);
    pending.push(key);
    sendKeys();
  }, {signal});
  window.addEventListener('blur', () => { pending.length = 0; }, {signal});
  document.addEventListener('visibilitychange', () => { pending.length = 0; }, {signal});
  tv.focus({preventScroll: true});

  const context = tv.getContext('2d', {alpha: false, desynchronized: true});
  const fps = document.getElementById('fps');
  let mode = 'waiting', received = 0, decoded = 0, since = performance.now(), wakePng;
  function show(next) {
    if (signal.aborted || mode === next) return;
    mode = next;
    label.classList.toggle('live', mode !== 'waiting');
    label.textContent = {h264: 'En direct · H.264', png: 'En direct · PNG', waiting: 'En attente'}[mode];
    if (mode === 'waiting') pending.length = 0;
  }
  function draw(image, source) {
    if (signal.aborted) return;
    const w = image.displayWidth || image.width, h = image.displayHeight || image.height;
    if (tv.width !== w || tv.height !== h) {
      tv.width = w;
      tv.height = h;
    }
    context.drawImage(image, 0, 0);
    decoded++;
    show(source);
  }
  const stats = setInterval(() => {
    const now = performance.now();
    const rate = value => Math.min(999, Math.round(value * 1000 / (now - since)));
    const input = rate(received), output = rate(decoded);
    fps.textContent = input + ' reçues · ' + output + ' décodées/s';
    since = now;
    received = decoded = 0;
    request('./stats', {
      method: 'POST', headers: {'X-Popcorn-Stats': [mode, input, output].join(',')},
      signal: AbortSignal.timeout(950)
    }).catch(() => {});
  }, 1000);
  signal.addEventListener('abort', () => {
    clearInterval(stats);
    pending.length = 0;
    full.onclick = null;
    if (wakePng) wakePng();
  }, {once: true});

  async function png() {
    try {
      const response = await request('./frame', {cache: 'no-store', signal: AbortSignal.timeout(6000)});
      if (!response.ok) throw Error();
      const blob = await response.blob();
      received++;
      const image = await createImageBitmap(blob);
      try { draw(image, 'png'); } finally { image.close(); }
    } catch {
      show('waiting');
    }
    if (signal.aborted) return;
    await new Promise(resolve => {
      const timer = setTimeout(resolve, mode === 'png' ? 140 : 1200);
      wakePng = () => { clearTimeout(timer); resolve(); };
    });
    wakePng = null;
  }

  async function watch() {
    const video = typeof VideoDecoder !== 'undefined' && typeof EncodedVideoChunk !== 'undefined';
    let failures = 0;
    while (!signal.aborted) {
      if (video) {
        const played = await stream(() => received++, frame => draw(frame, 'h264'), request).catch(() => false);
        if (signal.aborted) return;
        if (played) {
          failures = 0;
          continue;
        }
        show('waiting');
        if (++failures < 2) {
          await new Promise(resolve => setTimeout(resolve, 650));
          continue;
        }
      }
      const retryAt = performance.now() + 15000;
      do { await png(); } while (!signal.aborted && (!video || performance.now() < retryAt));
    }
  }
  watch();
}

// A pipe read can split a start code or contain several pictures. Keep only the
// incomplete access unit. The caller consumes each view before the next write.
export class AnnexB {
  constructor(emit) {
    this.emit = emit;
    this.bytes = new Uint8Array(65536);
    this.reset();
  }

  reset() {
    this.offset = 2;
    this.length = 0;
    this.picture = false;
  }

  push(chunk) {
    const length = this.length + chunk.length;
    if (length > 4 * 1024 * 1024) throw Error('Image H.264 trop volumineuse');
    if (length > this.bytes.length) {
      const bytes = new Uint8Array(Math.max(length, this.bytes.length * 2));
      bytes.set(this.bytes);
      this.bytes = bytes;
    }
    const bytes = this.bytes;
    bytes.set(chunk, this.length);
    let start = 0, i = this.offset;
    for (; i + 4 < length; i++) {
      if (bytes[i] !== 1 || bytes[i - 1] || bytes[i - 2]) continue;
      const type = bytes[i + 1] & 31;
      const slice = type === 1 || type === 5;
      // The leading bit of first_mb_in_slice is 1 for the first slice (ue(0)).
      if (this.picture && (!slice || (bytes[i + 2] & 128))) {
        const end = i - (i >= 3 && !bytes[i - 3] ? 3 : 2);
        this.emit(bytes.subarray(start, end), this.key, this.codec);
        start = end;
        this.picture = false;
      }
      if (type === 7) {
        this.codec = 'avc1.' + Array.from(bytes.subarray(i + 2, i + 5),
          n => n.toString(16).padStart(2, '0')).join('');
      }
      if (slice) {
        this.picture = true;
        this.key = type === 5;
      }
    }
    if (start) bytes.copyWithin(0, start, length);
    this.offset = i - start;
    this.length = length - start;
  }

  flush() {
    if (!this.picture) return;
    this.emit(this.bytes.subarray(0, this.length), this.key, this.codec);
    this.reset();
  }
}

export async function stream(receive, draw, transport = fetch) {
  const request = new AbortController();
  const stop = () => request.abort();
  let idle, played = false, last = performance.now(), timestamp = 0;
  const decoder = new VideoDecoder({
    output(frame) {
      try {
        draw(frame);
        played = true;
        last = performance.now();
      } catch {
        stop();
      } finally {
        frame.close();
      }
    },
    error: stop
  });
  const units = new AnnexB((data, key, codec) => {
    receive();
    if (decoder.state === 'unconfigured') {
      if (!key || !codec) return;
      decoder.configure({codec, optimizeForLatency: true});
    }
    // Dropping an arbitrary P picture would break its successors. Start a new
    // stream at an IDR instead of displaying an ever-growing backlog.
    if (decoder.decodeQueueSize >= 8) return stop();
    decoder.decode(new EncodedVideoChunk({type: key ? 'key' : 'delta', timestamp: timestamp++, data}));
  });
  const watchdog = setInterval(() => {
    if (performance.now() - last > 5500) stop();
  }, 500);
  try {
    const response = await transport('./video', {cache: 'no-store', signal: request.signal});
    if (!response.ok) return false;
    const reader = response.body.getReader();
    while (!request.signal.aborted) {
      const {value, done} = await reader.read();
      clearTimeout(idle);
      if (done) {
        units.flush();
        break;
      }
      units.push(value);
      // A still Android screen may not produce a following picture.
      idle = setTimeout(() => {
        try { units.flush(); } catch { stop(); }
      }, 100);
    }
  } catch {
    // Reconnect on screenrecord's time limit, lost transport or decoder errors.
  } finally {
    clearInterval(watchdog);
    clearTimeout(idle);
    stop();
    if (decoder.state !== 'closed') decoder.close();
  }
  return played;
}

if (typeof document !== 'undefined') start();
