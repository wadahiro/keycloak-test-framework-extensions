(function () {
  'use strict';
  const data = JSON.parse(document.getElementById('data').textContent);

  // The failure message comes from the test run and stays as it is.
  const TEXT = {
    en: {
      title: 'Visual report', filter: 'Filter by status', checks: 'Checks', language: 'Language',
      status: { SIZE_MISMATCH: 'Size changed', MISMATCH: 'Changed', MISSING_BASELINE: 'No baseline', ENVIRONMENT_MISMATCH: 'Other environment', BASELINE_WRITTEN: 'Baseline written' },
      modes: { side: 'Side by side', swipe: 'Swipe', onion: 'Onion skin', blink: 'Blink', diff: 'Diff' },
      themes: { auto: 'system', light: 'light', dark: 'dark' }, theme: name => 'Theme: ' + name,
      all: n => 'All ' + n, matched: n => n + ' matched', skipped: n => n + ' captured but not compared', separator: ', ',
      regions: n => n + (n === 1 ? ' region' : ' regions'), noChecks: 'No checks to review',
      allPassed: 'Every listed check passed on retry. There is nothing to review.',
      sizeChanged: (from, to, deltas) => 'Size changed ' + from + ' → ' + to + ' (' + deltas + ')',
      width: d => 'width ' + d + ' px', height: d => 'height ' + d + ' px',
      changedRegions: (total, shown, size, at) => total + (total === 1 ? ' changed region' : ' changed regions')
        + (total > shown ? ' (' + shown + ' largest shown)' : '') + ', largest ' + size + ' at ' + at,
      differ: (percent, tolerance, allowed) => percent + ' of pixels differ at tolerance ' + tolerance + ' (allowed ' + allowed + ')',
      comparedAt: tolerance => 'compared at tolerance ' + tolerance,
      preview: (tolerance, percent, delta) => 'Preview at ' + tolerance + ': ' + percent + ' of pixels differ (' + delta + ' px than the check)',
      wouldPass: 'would pass', wouldFail: 'would still fail', loosening: 'a looser tolerance can hide pale changes',
      grey: levels => 'Grey levels up to ' + levels + ' of 255 apart count as equal (approximate for colours)',
      reset: 'Back to the check', curve: 'Differing pixels by tolerance', number: 'Tolerance value',
      unavailable: 'Previewing other tolerances is not available in this browser.',
      property: 'For every check, in the test configuration', option: 'For this call only', notApplied: 'The verdict changes only when the tests run again.',
      more: (count, tolerance, percent) => count + (count === 1 ? ' more pixel differs' : ' more pixels differ') + ' at tolerance ' + tolerance + ' (' + percent + ' in total)',
      show: 'Show', tolerance: 'Tolerance',
      missingBaseline: 'There is no baseline yet. Review this capture before recording it.',
      otherEnvironment: (recorded, current) => 'Not compared. Baselines: ' + recorded + '. This run: ' + current + '.',
      replaced: 'The baseline was replaced.', recorded: 'A new baseline was recorded.',
      expected: 'Expected', actual: 'Actual', oldBaseline: 'Old baseline', newBaseline: 'New baseline',
      capturedImage: 'Captured image', differences: 'Differences',
      divider: (a, b) => 'Divider between ' + a + ' and ' + b, opacity: name => 'Opacity of ' + name,
      showing: 'Showing: ', switchManually: 'Switch manually',
      diffCaption: 'Differences in red, forgiven anti-aliasing in yellow', diffOutside: ', hatched where only one image has pixels',
      view: 'Comparison view', key: k => 'Key ' + k, previousRegion: 'Previous changed region', nextRegion: 'Next changed region',
      boxes: 'Highlight boxes', fitWidth: 'Fit width', actualSize: 'Show 100%',
      baseline: 'Baseline', update: 'If the change is intended, rerun on the reference environment with', message: 'Failure message',
      copy: 'Copy', copied: 'Copied', selectAndCopy: 'Select and copy',
      keyboard: 'Keyboard shortcuts',
      help: ['check', 'changed region', 'view', 'boxes on/off', 'fit / 100%', 'tolerance', 'back to the check', 'this help']
    },
    ja: {
      title: 'ビジュアルレポート', filter: '状態で絞り込む', checks: 'チェック一覧', language: '言語',
      status: { SIZE_MISMATCH: 'サイズ変化', MISMATCH: '差分あり', MISSING_BASELINE: 'ベースラインなし', ENVIRONMENT_MISMATCH: '環境の不一致', BASELINE_WRITTEN: 'ベースライン更新' },
      modes: { side: '左右に並べる', swipe: 'スワイプ', onion: '重ねて透過', blink: '点滅', diff: '差分' },
      themes: { auto: 'システム設定', light: 'ライト', dark: 'ダーク' }, theme: name => 'テーマ: ' + name,
      all: n => 'すべて ' + n, matched: n => '一致 ' + n + '件', skipped: n => '撮影のみ(比較なし) ' + n + '件', separator: '、',
      regions: n => n + '箇所', noChecks: '確認が必要なチェックはありません',
      allPassed: '一覧にあったチェックは再実行ですべて成功しました。確認するものはありません。',
      sizeChanged: (from, to, deltas) => 'サイズが ' + from + ' → ' + to + ' に変化(' + deltas + ')',
      width: d => '幅 ' + d + 'px', height: d => '高さ ' + d + 'px',
      changedRegions: (total, shown, size, at) => '変化した箇所は' + total + 'つ'
        + (total > shown ? '(大きい順に' + shown + 'つを表示)' : '') + '、最大は ' + at + ' の ' + size,
      differ: (percent, tolerance, allowed) => '許容値 ' + tolerance + ' で ' + percent + ' のピクセルが不一致(許容割合 ' + allowed + ')',
      comparedAt: tolerance => '許容値 ' + tolerance + ' で比較',
      preview: (tolerance, percent, delta) => '許容値 ' + tolerance + ' でのプレビュー: ' + percent + ' のピクセルが不一致(判定時より ' + delta + ' ピクセル)',
      wouldPass: '合格になる', wouldFail: '不合格のまま', loosening: '緩めると淡い変更を見逃すことがあります',
      grey: levels => '明るさ ' + levels + '/255 の差までは同一とみなします(色の差は目安)',
      reset: '判定値に戻す', curve: '許容値ごとの不一致ピクセル数', number: '許容値の数値',
      unavailable: 'このブラウザでは別の許容値のプレビューができません。',
      property: 'すべてのチェックに適用(テストの設定)', option: 'この呼び出しだけに適用', notApplied: '判定が変わるのはテストを再実行したときです。',
      more: (count, tolerance, percent) => '許容値 ' + tolerance + ' では、さらに ' + count + ' ピクセルが不一致(合計 ' + percent + ')',
      show: '表示する', tolerance: '許容値',
      missingBaseline: 'ベースラインがまだありません。内容を確認してから記録してください。',
      otherEnvironment: (recorded, current) => '比較していません。ベースラインの環境: ' + recorded + ' / 今回の環境: ' + current,
      replaced: 'ベースラインを置き換えました。', recorded: '新しいベースラインを記録しました。',
      expected: '期待', actual: '実際', oldBaseline: '旧ベースライン', newBaseline: '新ベースライン',
      capturedImage: '撮影した画像', differences: '差分',
      divider: (a, b) => a + 'と' + b + 'の境界', opacity: name => name + 'の不透明度',
      showing: '表示中: ', switchManually: '手動で切り替える',
      diffCaption: '赤は差分、黄は無視したアンチエイリアス', diffOutside: '、斜線は片方の画像にしかない部分',
      view: '比較方法', key: k => 'キー ' + k, previousRegion: '前の変化箇所', nextRegion: '次の変化箇所',
      boxes: '変化箇所の枠', fitWidth: '幅に合わせる', actualSize: '100%表示',
      baseline: 'ベースライン', update: '意図した変更なら、基準環境で次を指定して再実行', message: '失敗メッセージ',
      copy: 'コピー', copied: 'コピーしました', selectAndCopy: '選択してコピーしてください',
      keyboard: 'キーボード操作',
      help: ['チェックの移動', '変化箇所の移動', '比較方法', '枠の表示/非表示', '幅合わせ / 100%', '許容値', '判定値に戻す', 'このヘルプ']
    }
  };
  const ICONS = {
    auto: ['M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z', 'M12 3v18a9 9 0 0 0 0-18z'],
    light: ['M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0-8z', 'M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2'],
    dark: ['M20 14.5A8.5 8.5 0 0 1 9.500 4a8.500 8.500 0 1 0 10.500 10.500z']
  };

  const STATUS = {
    SIZE_MISMATCH: { icon: '⇕', tone: 'bad', rank: 0 },
    MISMATCH: { icon: '≠', tone: 'bad', rank: 1 },
    MISSING_BASELINE: { icon: '?', tone: 'warn', rank: 2 },
    ENVIRONMENT_MISMATCH: { icon: '!', tone: 'warn', rank: 3 },
    BASELINE_WRITTEN: { icon: '✓', tone: 'ok', rank: 4 }
  };
  const MODES = ['side', 'swipe', 'onion', 'blink', 'diff'];
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');

  // The choice is remembered where the browser allows storage for a local file.
  function load(key, allowed, fallback) {
    let value = null;
    try { value = localStorage.getItem('visual-report-' + key); } catch (ignored) { /* storage is blocked */ }
    return allowed.includes(value) ? value : fallback;
  }
  function save(key, value) {
    try { localStorage.setItem('visual-report-' + key, value); } catch (ignored) { /* not remembered */ }
  }

  const browserLanguage = ((navigator.languages && navigator.languages[0]) || navigator.language || '').toLowerCase();
  let language = load('language', Object.keys(TEXT), browserLanguage.startsWith('ja') ? 'ja' : 'en');
  let t = TEXT[language];

  const base = name => name.slice(name.lastIndexOf('/') + 1);
  const id = item => item.runtime + '/' + item.name;
  // within one status, variants of one page (ja/login, dark/login) end up next to each other
  const items = data.items.slice().sort((a, b) => a.runtime.localeCompare(b.runtime)
    || STATUS[a.status].rank - STATUS[b.status].rank || base(a.name).localeCompare(base(b.name)) || a.name.localeCompare(b.name));

  const state = { filter: null, item: null, mode: 'swipe', boxes: true, actualSize: false, region: -1, tolerance: null, values: null, loading: null, frame: 0, timer: null };
  let view = null;

  // the previewed tolerance stays while moving from check to check; null is each check's own one
  const CHIPS = [0.01, 0.03, 0.05, 0.1];
  const SVG = 'http://www.w3.org/2000/svg';

  const previewing = () => state.tolerance !== null && state.values !== null && state.tolerance !== state.item.tolerance;

  // Same result as VisualEngine.percent.
  const percentText = value => value > 0 && value < 0.01 ? '<0.01%' : value.toFixed(2) + '%';

  // The selected check as seen at the previewed tolerance.
  function shown() {
    if (!previewing()) return state.item;
    const values = state.values;
    const step = Math.floor(state.tolerance * 1000 + 1e-9);
    if (values.cache.step !== step) {
      const pixels = values.above[Math.min(step, 1000)];
      values.cache = { step: step, pixels: pixels, percent: percentText(100 * pixels / values.m.length), ...regionsAt(values, step) };
    }
    return { ...state.item, ...values.cache, tolerance: state.tolerance };
  }

  // Reads the threshold map; see PerceptualComparer.thresholds for its encoding.
  async function decode(map) {
    const image = new Image();
    image.src = map.src;
    await image.decode();
    const surface = document.createElement('canvas');
    surface.width = image.naturalWidth;
    surface.height = image.naturalHeight;
    const context = surface.getContext('2d', { willReadFrequently: true });
    context.drawImage(image, 0, 0);
    const data = context.getImageData(0, 0, surface.width, surface.height).data;
    const count = surface.width * surface.height;
    const m = new Uint16Array(count), aa = new Uint8Array(count), histogram = new Int32Array(1002);
    let stepSum = 0, forgiven = 0;
    for (let i = 0; i < count; i++) {
      m[i] = data[i * 4] << 8 | data[i * 4 + 1];
      aa[i] = data[i * 4 + 2];
      stepSum += m[i];
      forgiven += aa[i];
      if (m[i] && !aa[i]) histogram[Math.min(m[i], 1001)]++;
    }
    // some privacy settings alter what a canvas returns
    if (stepSum !== map.stepSum || forgiven !== map.antialiased) throw new Error('The threshold map was altered');
    const above = new Int32Array(1001);
    for (let k = 1000, sum = 0; k >= 0; k--) above[k] = sum += histogram[k + 1];
    return { w: surface.width, h: surface.height, m: m, aa: aa, above: above, cache: {} };
  }

  // The same grouping as DiffRegions.find, which the report is verified against.
  function regionsAt(values, step) {
    const CELL = 8, PADDING = 4, LIMIT = 20;
    const { w: width, h: height, m, aa } = values;
    const cols = Math.ceil(width / CELL), rows = Math.ceil(height / CELL);
    const cells = new Array(cols * rows);
    for (let y = 0, i = 0; y < height; y++) {
      for (let x = 0; x < width; x++, i++) {
        if (m[i] <= step || aa[i]) continue;
        const at = Math.floor(y / CELL) * cols + Math.floor(x / CELL);
        const c = cells[at] || (cells[at] = [x, y, x, y, 0]);
        c[0] = Math.min(c[0], x);
        c[2] = Math.max(c[2], x);
        c[3] = y;
        c[4]++;
      }
    }
    const around = (i, visit) => {
      const cx = i % cols, cy = Math.floor(i / cols);
      for (let y = Math.max(cy - 1, 0); y <= Math.min(cy + 1, rows - 1); y++) {
        for (let x = Math.max(cx - 1, 0); x <= Math.min(cx + 1, cols - 1); x++) visit(y * cols + x);
      }
    };
    const grown = new Uint8Array(cols * rows);
    cells.forEach((c, i) => around(i, at => { grown[at] = 1; }));
    const boxes = [];
    for (let start = 0; start < grown.length; start++) {
      if (!grown[start]) continue;
      grown[start] = 0;
      const queue = [start];
      let minX = width, minY = height, maxX = -1, maxY = -1, pixels = 0;
      for (let head = 0; head < queue.length; head++) {
        const c = cells[queue[head]];
        if (c) {
          minX = Math.min(minX, c[0]);
          minY = Math.min(minY, c[1]);
          maxX = Math.max(maxX, c[2]);
          maxY = Math.max(maxY, c[3]);
          pixels += c[4];
        }
        around(queue[head], at => { if (grown[at]) { grown[at] = 0; queue.push(at); } });
      }
      const x = Math.max(minX - PADDING, 0), y = Math.max(minY - PADDING, 0);
      boxes.push({ x: x, y: y, w: Math.min(maxX + 1 + PADDING, width) - x, h: Math.min(maxY + 1 + PADDING, height) - y, pixels: pixels });
    }
    for (let merged = true; merged;) {
      merged = false;
      for (let i = 0; i < boxes.length; i++) {
        for (let j = boxes.length - 1; j > i; j--) {
          const a = boxes[i], b = boxes[j];
          if (a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h) {
            const x = Math.min(a.x, b.x), y = Math.min(a.y, b.y);
            boxes[i] = { x: x, y: y, w: Math.max(a.x + a.w, b.x + b.w) - x, h: Math.max(a.y + a.h, b.y + b.h) - y, pixels: a.pixels + b.pixels };
            boxes.splice(j, 1);
            merged = true;
          }
        }
      }
    }
    boxes.sort((a, b) => b.w * b.h - a.w * a.h || a.y - b.y || a.x - b.x);
    return { regions: boxes.slice(0, LIMIT), regionsTotal: boxes.length };
  }

  function el(tag, attributes, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(attributes || {})) {
      if (key.startsWith('on')) node.addEventListener(key.slice(2), value);
      else if (value !== null && value !== undefined && value !== false) node.setAttribute(key, value === true ? '' : value);
    }
    node.append(...children.filter(child => child !== null && child !== undefined && child !== false));
    return node;
  }

  const statusText = status => STATUS[status].icon + ' ' + t.status[status];
  const badge = status => el('span', { class: STATUS[status].tone }, statusText(status));
  const visible = () => items.filter(item => !state.filter || item.status === state.filter);
  const comparable = item => item.expected && item.actual;
  const size = image => image.w + '×' + image.h;

  function renderChips() {
    const chips = document.getElementById('chips');
    const statuses = Object.keys(STATUS).filter(status => data.counts[status]);
    const chip = (status, text) => el('button', {
      type: 'button', 'aria-pressed': String(state.filter === status),
      onclick: () => {
        state.filter = status;
        renderChips();
        if (state.item && visible().includes(state.item)) renderList();
        else select(visible()[0]);
      }
    }, text);
    chips.replaceChildren(chip(null, t.all(items.length)),
      ...statuses.map(s => chip(s, statusText(s) + ' ' + data.counts[s])));
    const others = [['MATCH', t.matched], ['SKIPPED', t.skipped]]
      .filter(([status]) => data.counts[status]).map(([status, text]) => text(data.counts[status]));
    document.getElementById('totals').textContent = others.join(t.separator);
  }

  function renderList() {
    const list = document.getElementById('list');
    const nodes = [];
    let runtime = null;
    for (const item of visible()) {
      if (item.runtime !== runtime) nodes.push(el('h3', {}, runtime = item.runtime));
      const variant = item.name.includes('/') ? item.name.slice(0, item.name.lastIndexOf('/')) : null;
      const figure = item.status === 'MISMATCH' ? item.percent
        : item.status === 'SIZE_MISMATCH' ? size(item.expected) + ' → ' + size(item.actual) : null;
      nodes.push(el('button', { type: 'button', 'aria-current': String(item === state.item), onclick: () => select(item) },
        el('div', { class: 'name' }, variant && el('span', { class: 'tag' }, variant), base(item.name)),
        el('div', { class: 'sub' }, badge(item.status), figure && el('span', {}, figure),
          item.regionsTotal > 0 && el('span', {}, t.regions(item.regionsTotal)))));
    }
    list.replaceChildren(...(nodes.length ? nodes : [el('h3', {}, t.noChecks)]));
    const current = list.querySelector('[aria-current=true]');
    if (current) current.scrollIntoView({ block: 'nearest' });
  }

  // Always about the check itself; a preview never changes it.
  function headline(item) {
    const parts = [];
    if (item.status === 'SIZE_MISMATCH') {
      const delta = (text, value) => value ? text((value > 0 ? '+' : '') + value) : null;
      parts.push(t.sizeChanged(size(item.expected), size(item.actual),
        [delta(t.width, item.actual.w - item.expected.w), delta(t.height, item.actual.h - item.expected.h)].filter(Boolean).join(t.separator)));
    }
    if (item.regionsTotal > 0) {
      const largest = item.regions[0];
      parts.push(t.changedRegions(item.regionsTotal, item.regions.length, largest.w + '×' + largest.h, '(' + largest.x + ', ' + largest.y + ')'));
    }
    if (item.status === 'MISMATCH') parts.push(t.differ(item.percent, item.tolerance, item.allowed));
    else if (comparable(item)) parts.push(t.comparedAt(item.tolerance));
    if (item.status === 'MISSING_BASELINE') parts.push(t.missingBaseline);
    if (item.status === 'ENVIRONMENT_MISMATCH') parts.push(t.otherEnvironment(item.recordedEnvironment, item.currentEnvironment));
    if (item.status === 'BASELINE_WRITTEN') parts.push(item.expected ? t.replaced : t.recorded);
    return parts.join(' · ');
  }

  function labels(item) {
    return item.status === 'BASELINE_WRITTEN' ? [t.oldBaseline, t.newBaseline] : [t.expected, t.actual];
  }

  function boxes(item, w, h) {
    return item.regions.map((r, i) => el('div', {
      class: 'box' + (i === state.region ? ' current' : ''), 'data-region': i,
      style: 'left:' + 100 * r.x / w + '%;top:' + 100 * r.y / h + '%;width:' + 100 * r.w / w + '%;height:' + 100 * r.h / h + '%'
    }));
  }

  // Every view shares one canvas size, so that a pixel is at the same place in all of them.
  function canvas(item) {
    const images = [item.expected, item.actual].filter(Boolean);
    return { w: Math.max(...images.map(i => i.w)), h: Math.max(...images.map(i => i.h)) };
  }

  function layer(src, image, c, alt) {
    return el('div', { class: 'layer' }, el('img', {
      src: src, alt: alt, style: 'width:' + 100 * image.w / c.w + '%;height:' + 100 * image.h / c.h + '%'
    }));
  }

  function frame(item, c, ...children) {
    return el('div', { class: 'frame', style: 'aspect-ratio:' + c.w + '/' + c.h }, ...children, ...boxes(item, c.w, c.h));
  }

  function pane(title, content) {
    return el('figure', { class: 'pane' }, el('figcaption', {}, title), content);
  }

  // Where the swipe divider starts for a region: its centre, but beside a narrow one, which the line would cover.
  const dividerFor = (region, width) => 100 * (region.w < 24 ? Math.max(region.x - 2, 0) : region.x + region.w / 2) / width;

  // A larger canvas than one of the images: the diff image pads it with blank pixels, which compare equal to white.
  function missing(item, c) {
    const w = Math.min(item.expected.w, item.actual.w), h = Math.min(item.expected.h, item.actual.h);
    return [
      w < c.w && el('div', { class: 'missing', style: 'left:' + 100 * w / c.w + '%;top:0;right:0;bottom:0' }),
      h < c.h && el('div', { class: 'missing', style: 'left:0;top:' + 100 * h / c.h + '%;right:0;bottom:0' })
    ].filter(Boolean);
  }

  function slider(label, value, apply) {
    const input = el('input', { type: 'range', class: 'slider', min: 0, max: 100, step: 0.1, value: value, 'aria-label': label });
    input.addEventListener('input', () => apply(Number(input.value)));
    apply(Number(input.value));
    return input;
  }

  function renderStage() {
    clearInterval(state.timer);
    const item = shown();
    const stage = view.stage;
    const c = canvas(item);
    const [before, after] = labels(item);
    stage.style.setProperty('--w', c.w + 'px');
    for (const [mode, button] of view.tabs) button.setAttribute('aria-selected', String(mode === state.mode));

    if (!comparable(item)) {
      stage.replaceChildren(pane(item.status === 'BASELINE_WRITTEN' ? t.newBaseline : t.actual,
        frame(item, c, layer(item.actual.src, item.actual, c, t.capturedImage))));
      return;
    }
    const expected = () => layer(item.expected.src, item.expected, c, before);
    const actual = () => layer(item.actual.src, item.actual, c, after);
    const sides = el('div', { class: 'sides' });
    if (state.mode === 'side') {
      stage.replaceChildren(el('div', { class: 'panes' },
        pane(before + ' ' + size(item.expected), frame(item, c, expected())),
        pane(after + ' ' + size(item.actual), frame(item, c, actual()))));
    } else if (state.mode === 'swipe') {
      const top = actual();
      const divider = el('div', { class: 'divider' });
      sides.append(el('span', {}, '← ' + before), el('span', {}, after + ' →'));
      const holder = frame(item, c, expected(), top, divider);
      // start on the biggest change: a divider in the middle of the page can miss a small one completely
      const focus = item.regions[Math.max(state.region, 0)];
      const input = slider(t.divider(before, after), focus ? dividerFor(focus, c.w) : 50, value => {
        top.style.clipPath = 'inset(0 0 0 ' + value + '%)';
        divider.style.left = value + '%';
      });
      view.slider = input;
      stage.replaceChildren(sides, holder, input);
    } else if (state.mode === 'onion') {
      const top = actual();
      sides.append(el('span', {}, before), el('span', {}, after));
      stage.replaceChildren(sides, frame(item, c, expected(), top), slider(t.opacity(after), 50, value => { top.style.opacity = value / 100; }));
    } else if (state.mode === 'blink') {
      const top = actual();
      const caption = el('strong', { 'aria-live': 'off' });
      let shown = true;
      const show = () => {
        top.style.visibility = shown ? 'visible' : 'hidden';
        caption.textContent = shown ? after : before;
      };
      const flip = () => { shown = !shown; show(); };
      const toggle = el('button', { type: 'button', onclick: () => { clearInterval(state.timer); flip(); } }, t.switchManually);
      show();
      if (!reducedMotion.matches) state.timer = setInterval(flip, 500);
      stage.replaceChildren(el('div', { class: 'group' }, t.showing, caption, toggle), frame(item, c, expected(), top));
    } else {
      const outside = missing(item, c);
      // the diff image is the check's own; any other tolerance is drawn from the map over the faded capture
      let layers;
      if (item.diff && !previewing()) layers = [layer(item.diff, c, c, t.differences)];
      else if (state.values) {
        const faded = actual();
        faded.classList.add('faded');
        layers = [faded, el('div', { class: 'layer marks' }, marks(state.values, previewing() ? state.values.cache.step : Math.floor(item.tolerance * 1000 + 1e-9)))];
      } else layers = [actual()]; // replaced by the diff once the map is read
      stage.replaceChildren(pane(t.diffCaption + (outside.length ? t.diffOutside : ''), frame(item, c, ...layers, ...outside)));
    }
  }

  function marks(values, step) {
    const surface = el('canvas', { width: values.w, height: values.h, role: 'img', 'aria-label': t.differences });
    const context = surface.getContext('2d');
    const image = context.createImageData(values.w, values.h);
    for (let i = 0; i < values.m.length; i++) {
      if (values.m[i] <= step) continue;
      image.data.set(values.aa[i] ? [255, 255, 0, 255] : [255, 0, 0, 255], i * 4);
    }
    context.putImageData(image, 0, 0);
    return surface;
  }

  const hasDiff = item => Boolean(item.diff || item.map);

  function setMode(mode) {
    if (!comparable(state.item) || (mode === 'diff' && !hasDiff(state.item))) return;
    state.mode = mode;
    renderStage();
  }

  function focusRegion(step) {
    const count = shown().regions.length;
    if (!count) return;
    state.region = state.region < 0 ? (step > 0 ? 0 : count - 1) : (state.region + step + count) % count;
    state.boxes = true;
    applyToggles();
    const region = shown().regions[state.region];
    if (state.mode === 'swipe' && view.slider) {
      view.slider.value = dividerFor(region, canvas(state.item).w);
      view.slider.dispatchEvent(new Event('input'));
    }
    view.position.textContent = (state.region + 1) + ' / ' + count;
    view.stage.querySelectorAll('.box').forEach(box => {
      const current = Number(box.dataset.region) === state.region;
      box.classList.toggle('current', current);
      box.classList.remove('flash');
      if (current) {
        void box.offsetWidth; // restarts the animation
        box.classList.add('flash');
      }
    });
    const first = view.stage.querySelector('.box.current');
    // the toolbar sticks to the top and wraps in narrow windows
    view.root.style.setProperty('--toolbar', view.root.querySelector('.toolbar').offsetHeight + 'px');
    if (first) first.scrollIntoView({ block: 'nearest', inline: 'nearest' });
  }

  function applyToggles() {
    view.root.classList.toggle('noboxes', !state.boxes);
    view.root.classList.toggle('actualsize', state.actualSize);
    if (view.boxes) view.boxes.setAttribute('aria-pressed', String(state.boxes));
    view.zoom.textContent = state.actualSize ? t.fitWidth : t.actualSize;
  }

  function copy(text) {
    const button = el('button', { type: 'button' }, t.copy);
    button.addEventListener('click', () => {
      // file:// pages may not have the clipboard; the text stays selectable either way
      const done = ok => { button.textContent = ok ? t.copied : t.selectAndCopy; };
      if (navigator.clipboard) navigator.clipboard.writeText(text).then(() => done(true), () => done(false));
      else done(false);
    });
    return button;
  }

  function copyRow(label, text) {
    return el('div', { class: 'copy' }, el('span', {}, label), el('code', {}, text), copy(text));
  }

  // Everything that depends on the previewed tolerance, except the views: rebuilding those would move the sliders.
  function refresh() {
    const item = shown();
    const preview = previewing();
    state.region = -1;
    view.root.classList.toggle('previewing', preview);
    view.position.textContent = '– / ' + item.regions.length;
    if (view.regions) view.regions.hidden = !item.regions.length;
    if (state.mode === 'diff') renderStage();
    else {
      const c = canvas(state.item);
      view.stage.querySelectorAll('.frame').forEach(holder => {
        holder.querySelectorAll('.box').forEach(box => box.remove());
        holder.append(...boxes(item, c.w, c.h));
      });
    }
    if (!state.item.map) return;
    renderStatus(item, preview);
    syncControls();
  }

  // The line below the headline: the hint at the check's tolerance, or what a preview would mean.
  function renderStatus(item, preview) {
    const check = state.item;
    view.copies.replaceChildren();
    if (!preview) {
      view.status.className = 'status';
      view.status.replaceChildren();
      if (check.hint && state.values) {
        view.status.append(t.more(check.hint.pixels - check.pixels, check.hint.tolerance, check.hint.percent) + ' ',
          el('button', { type: 'button', onclick: () => { setTolerance(check.hint.tolerance); view.number.focus(); } }, t.show));
      }
      return;
    }
    const delta = item.pixels - check.pixels;
    const parts = [t.preview(item.tolerance, item.percent, (delta > 0 ? '+' : '') + delta)];
    if (check.status === 'MISMATCH') {
      const passes = 100 * item.pixels / state.values.m.length <= check.maxPercent;
      parts.push(passes ? t.wouldPass : t.wouldFail);
      if (passes && item.tolerance > check.tolerance) parts.push(t.loosening);
    }
    view.status.className = 'status preview';
    view.status.replaceChildren(parts.join(' · ') + ' ',
      el('button', { type: 'button', onclick: () => setTolerance(null) }, t.reset));
    view.copies.append(
      copyRow(t.property, '-Dkctf.visual.pixelTolerance=' + item.tolerance),
      copyRow(t.option, 'VisualOptions.defaults().pixelTolerance(' + item.tolerance + ')'),
      el('div', {}, t.notApplied));
  }

  function syncControls() {
    const value = state.tolerance === null ? state.item.tolerance : state.tolerance;
    view.range.value = value;
    if (document.activeElement !== view.number) view.number.value = value;
    view.grey.textContent = t.grey(Math.min(Math.floor(264 * value + 1e-9), 255));
    const apart = Math.min(Math.floor(264 * value + 1e-9), 255), from = Math.floor((255 - apart) / 2);
    view.swatches.forEach((swatch, i) => {
      const level = from + i * apart;
      swatch.style.background = 'rgb(' + level + ',' + level + ',' + level + ')';
    });
    view.chips.forEach((button, i) => button.setAttribute('aria-pressed', String(CHIPS[i] === value)));
  }

  function setTolerance(value) {
    state.tolerance = value === null || value === state.item.tolerance ? null : value;
    cancelAnimationFrame(state.frame);
    state.frame = requestAnimationFrame(refresh);
  }

  function drawCurve() {
    const values = state.values, max = Number(view.range.max);
    const top = Math.sqrt(values.above[0]) || 1;
    let d = 'M0 28';
    for (let k = 0; k <= Math.round(max * 1000); k++) d += ' L' + (k / (max * 1000) * 200).toFixed(1) + ' ' + (28 - Math.sqrt(values.above[k]) / top * 26).toFixed(1);
    view.curve.setAttribute('d', d + ' L200 28 Z');
  }

  function toleranceControl(item) {
    const max = Math.max(0.2, item.tolerance);
    const range = el('input', { type: 'range', min: 0, max: max, step: 0.001, 'aria-label': t.tolerance });
    range.addEventListener('input', () => setTolerance(Number(range.value)));
    const number = el('input', { type: 'number', min: 0, max: 1, step: 0.001, 'aria-label': t.number });
    number.addEventListener('input', () => {
      const value = Number(number.value);
      if (number.value !== '' && value >= 0 && value <= 1) setTolerance(value);
    });
    number.addEventListener('blur', () => syncControls());
    const svg = document.createElementNS(SVG, 'svg');
    const curve = document.createElementNS(SVG, 'path');
    svg.setAttribute('viewBox', '0 0 200 28');
    svg.setAttribute('preserveAspectRatio', 'none');
    svg.setAttribute('aria-hidden', 'true');
    svg.append(curve);
    // the thumb travels between half a thumb from either end, and the curve and marker must line up with it
    const marker = el('span', { class: 'check-mark', title: t.comparedAt(item.tolerance),
      style: 'left:calc(8px + (100% - 16px) * ' + item.tolerance / max + ')' }, '▲');
    const chips = CHIPS.map(value => el('button', { type: 'button', onclick: () => setTolerance(value) }, String(value)));
    view.range = range;
    view.number = number;
    view.curve = curve;
    view.chips = chips;
    return el('div', { class: 'group tolerance', role: 'group', 'aria-label': t.tolerance, title: t.curve },
      t.tolerance, el('div', { class: 'track' }, svg, range, marker), number, ...chips);
  }

  function select(item) {
    clearInterval(state.timer);
    state.values = null;
    state.item = item || null;
    state.region = -1;
    const detail = document.getElementById('detail');
    renderList();
    if (!item) {
      detail.replaceChildren(el('p', {}, t.allPassed));
      return;
    }
    history.replaceState(null, '', '#' + id(item));
    state.mode = item.status === 'SIZE_MISMATCH' ? 'side' : 'swipe';

    const tabs = comparable(item) ? MODES.map((mode, i) => [mode, el('button', {
      type: 'button', role: 'tab', title: t.key(i + 1), disabled: mode === 'diff' && !hasDiff(item), onclick: () => setMode(mode)
    }, t.modes[mode])]) : [];
    const stage = el('div', { class: 'stage' });
    const position = el('span', {});
    // another tolerance can find regions where the check's own one found none
    const hasRegions = item.regions.length || item.map;
    const boxesButton = hasRegions ? el('button', {
      type: 'button', title: t.key('D'), onclick: () => { state.boxes = !state.boxes; applyToggles(); }
    }, t.boxes) : null;
    const zoom = el('button', { type: 'button', title: t.key('Space'), onclick: () => { state.actualSize = !state.actualSize; applyToggles(); } });
    const regions = hasRegions ? el('div', { class: 'group' },
      el('button', { type: 'button', title: t.key('K'), 'aria-label': t.previousRegion, onclick: () => focusRegion(-1) }, '‹'),
      position,
      el('button', { type: 'button', title: t.key('J'), 'aria-label': t.nextRegion, onclick: () => focusRegion(1) }, '›'),
      boxesButton) : null;
    const summary = el('p', { class: 'headline' });
    const status = el('p', { class: 'status' });
    const copies = el('div', { class: 'actions' });
    view = { root: detail, stage: stage, tabs: tabs, position: position, boxes: boxesButton, zoom: zoom, slider: null,
      regions: regions, status: status, copies: copies };
    const tolerance = item.map ? toleranceControl(item) : null;
    view.grey = el('span', {});
    view.swatches = [el('span', { class: 'swatch' }), el('span', { class: 'swatch' })];
    summary.textContent = headline(item);

    detail.replaceChildren(
      el('h2', {}, item.name + ' ', el('span', { class: 'tag' }, item.runtime), badge(item.status)),
      summary,
      item.map ? el('div', { class: 'meaning' }, ...view.swatches, view.grey) : null,
      item.map ? status : null,
      el('div', { class: 'toolbar' },
        tabs.length ? el('div', { class: 'group', role: 'tablist', 'aria-label': t.view }, ...tabs.map(t => t[1])) : null,
        regions,
        zoom,
        tolerance),
      stage,
      copies,
      el('div', { class: 'actions' },
        copyRow(t.baseline, item.baseline),
        item.update ? copyRow(t.update, item.update) : null,
        item.message ? el('details', {}, el('summary', {}, t.message), el('pre', {}, item.message)) : null));
    applyToggles();
    renderStage();
    refresh();
    if (item.map) readMap(item);
    detail.scrollTop = 0;
    // scrolls only when the biggest change is out of sight, to keep the headline on screen
    const box = stage.querySelector('.box[data-region="0"]');
    if (box && box.getBoundingClientRect().bottom > detail.getBoundingClientRect().bottom) box.scrollIntoView({ block: 'center' });
  }

  function readMap(item) {
    decode(item.map).then(values => {
      if (state.item !== item) return; // another check was selected meanwhile
      state.values = values;
      drawCurve();
      if (state.mode === 'diff') renderStage();
      refresh();
    }).catch(error => {
      console.warn(error);
      if (state.item !== item) return;
      view.status.textContent = t.unavailable;
      view.root.querySelector('.tolerance').remove();
    });
  }

  function move(step) {
    const list = visible();
    if (!list.length) return;
    const index = list.indexOf(state.item);
    select(list[Math.min(Math.max(index + step, 0), list.length - 1)]);
  }

  function toggleHelp() {
    const help = document.getElementById('help');
    help.hidden = !help.hidden;
    document.getElementById('help-button').setAttribute('aria-expanded', String(!help.hidden));
  }

  // Auto follows the system.
  const THEMES = ['auto', 'light', 'dark'];
  const themeButton = document.getElementById('theme');
  let theme = load('theme', THEMES, 'auto');

  function icon(paths) {
    const ns = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(ns, 'svg');
    for (const [name, value] of Object.entries({ viewBox: '0 0 24 24', fill: 'none', stroke: 'currentColor', 'stroke-width': '2', 'stroke-linecap': 'round', 'aria-hidden': 'true' })) {
      svg.setAttribute(name, value);
    }
    paths.forEach((d, i) => {
      const path = document.createElementNS(ns, 'path');
      path.setAttribute('d', d);
      // the second half of the "system" icon is filled
      if (theme === 'auto' && i === 1) path.setAttribute('fill', 'currentColor');
      svg.append(path);
    });
    return svg;
  }

  function label(node, text) {
    node.setAttribute('title', text);
    node.setAttribute('aria-label', text);
  }

  function applyTheme() {
    if (theme === 'auto') delete document.documentElement.dataset.theme;
    else document.documentElement.dataset.theme = theme;
    themeButton.replaceChildren(icon(ICONS[theme]));
    label(themeButton, t.theme(t.themes[theme]));
  }

  themeButton.addEventListener('click', () => {
    theme = THEMES[(THEMES.indexOf(theme) + 1) % THEMES.length];
    save('theme', theme);
    applyTheme();
  });

  // The texts that are not rebuilt with a check.
  function applyLanguage() {
    t = TEXT[language];
    document.documentElement.lang = language;
    document.title = t.title;
    document.getElementById('title').textContent = t.title;
    document.getElementById('chips').setAttribute('aria-label', t.filter);
    document.getElementById('list').setAttribute('aria-label', t.checks);
    label(document.getElementById('language'), t.language);
    label(document.getElementById('help-button'), t.keyboard);
    const keys = [['↑', '↓'], ['J', 'K'], ['1–5'], ['D'], ['Space'], ['[', ']'], ['0'], ['?']];
    document.getElementById('help').replaceChildren(...keys.flatMap((group, i) =>
      [i > 0 ? ' · ' : '', ...group.map(key => el('kbd', {}, key)), ' ' + t.help[i]]));
    applyTheme();
    renderChips();
  }

  const languageSelect = document.getElementById('language');
  languageSelect.value = language;
  languageSelect.addEventListener('change', () => {
    language = languageSelect.value;
    save('language', language);
    applyLanguage();
    const mode = state.mode;
    select(state.item);
    if (state.item && mode !== state.mode) setMode(mode);
  });

  document.getElementById('help-button').addEventListener('click', toggleHelp);
  document.addEventListener('keydown', event => {
    if (event.ctrlKey || event.metaKey || event.altKey) return;
    const tag = event.target.tagName;
    if (tag === 'SELECT' || event.target.type === 'number') return;
    if (event.key === '?') toggleHelp();
    else if (!state.item) return;
    else if ((event.key === 'ArrowUp' || event.key === 'ArrowDown') && tag !== 'INPUT') move(event.key === 'ArrowUp' ? -1 : 1);
    else if (event.key === 'j' || event.key === 'J') focusRegion(1);
    else if (event.key === 'k' || event.key === 'K') focusRegion(-1);
    else if ((event.key === '[' || event.key === ']') && state.values) {
      const value = (state.tolerance === null ? state.item.tolerance : state.tolerance) + (event.key === ']' ? 0.005 : -0.005);
      setTolerance(Math.round(Math.min(Math.max(value, 0), 1) * 1000) / 1000);
    } else if (event.key === '0' && state.values) setTolerance(null);
    else if (event.key === 'd' || event.key === 'D') { state.boxes = !state.boxes; applyToggles(); }
    else if (event.key >= '1' && event.key <= String(MODES.length)) setMode(MODES[Number(event.key) - 1]);
    else if (event.key === ' ' && !['INPUT', 'BUTTON', 'SUMMARY'].includes(tag)) { state.actualSize = !state.actualSize; applyToggles(); }
    else return;
    event.preventDefault();
  });
  window.addEventListener('hashchange', () => {
    const item = items.find(i => '#' + id(i) === decodeURIComponent(location.hash));
    if (!item || item === state.item) return;
    if (!visible().includes(item)) { state.filter = null; renderChips(); }
    select(item);
  });

  applyLanguage();
  select(items.find(i => '#' + id(i) === decodeURIComponent(location.hash)) || items[0]);
})();
