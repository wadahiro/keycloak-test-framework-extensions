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
      differ: (percent, allowed) => percent + ' of pixels differ (allowed ' + allowed + ')',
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
      help: ['check', 'changed region', 'view', 'boxes on/off', 'fit / 100%', 'this help']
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
      differ: (percent, allowed) => percent + ' のピクセルが不一致(許容 ' + allowed + ')',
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
      help: ['チェックの移動', '変化箇所の移動', '比較方法', '枠の表示/非表示', '幅合わせ / 100%', 'このヘルプ']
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

  const state = { filter: null, item: null, mode: 'swipe', boxes: true, actualSize: false, region: -1, timer: null };
  let view = null;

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
    if (item.status === 'MISMATCH') parts.push(t.differ(item.percent, item.allowed));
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
    const item = state.item;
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
      stage.replaceChildren(pane(t.diffCaption + (outside.length ? t.diffOutside : ''),
        frame(item, c, layer(item.diff, c, c, t.differences), ...outside)));
    }
  }

  function setMode(mode) {
    if (!comparable(state.item) || (mode === 'diff' && !state.item.diff)) return;
    state.mode = mode;
    renderStage();
  }

  function focusRegion(step) {
    const count = state.item.regions.length;
    if (!count) return;
    state.region = state.region < 0 ? (step > 0 ? 0 : count - 1) : (state.region + step + count) % count;
    state.boxes = true;
    applyToggles();
    const region = state.item.regions[state.region];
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

  function select(item) {
    clearInterval(state.timer);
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
      type: 'button', role: 'tab', title: t.key(i + 1), disabled: mode === 'diff' && !item.diff, onclick: () => setMode(mode)
    }, t.modes[mode])]) : [];
    const stage = el('div', { class: 'stage' });
    const position = el('span', {}, '– / ' + item.regions.length);
    const boxesButton = item.regions.length ? el('button', {
      type: 'button', title: t.key('D'), onclick: () => { state.boxes = !state.boxes; applyToggles(); }
    }, t.boxes) : null;
    const zoom = el('button', { type: 'button', title: t.key('Space'), onclick: () => { state.actualSize = !state.actualSize; applyToggles(); } });
    view = { root: detail, stage: stage, tabs: tabs, position: position, boxes: boxesButton, zoom: zoom, slider: null };

    detail.replaceChildren(
      el('h2', {}, item.name + ' ', el('span', { class: 'tag' }, item.runtime), badge(item.status)),
      el('p', { class: 'headline' }, headline(item)),
      el('div', { class: 'toolbar' },
        tabs.length ? el('div', { class: 'group', role: 'tablist', 'aria-label': t.view }, ...tabs.map(t => t[1])) : null,
        item.regions.length ? el('div', { class: 'group' },
          el('button', { type: 'button', title: t.key('K'), 'aria-label': t.previousRegion, onclick: () => focusRegion(-1) }, '‹'),
          position,
          el('button', { type: 'button', title: t.key('J'), 'aria-label': t.nextRegion, onclick: () => focusRegion(1) }, '›'),
          boxesButton) : null,
        zoom),
      stage,
      el('div', { class: 'actions' },
        copyRow(t.baseline, item.baseline),
        item.update ? copyRow(t.update, item.update) : null,
        item.message ? el('details', {}, el('summary', {}, t.message), el('pre', {}, item.message)) : null));
    applyToggles();
    renderStage();
    detail.scrollTop = 0;
    // scrolls only when the biggest change is out of sight, to keep the headline on screen
    const box = stage.querySelector('.box[data-region="0"]');
    if (box && box.getBoundingClientRect().bottom > detail.getBoundingClientRect().bottom) box.scrollIntoView({ block: 'center' });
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
    const keys = [['↑', '↓'], ['J', 'K'], ['1–5'], ['D'], ['Space'], ['?']];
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
    if (tag === 'SELECT') return;
    if (event.key === '?') toggleHelp();
    else if (!state.item) return;
    else if ((event.key === 'ArrowUp' || event.key === 'ArrowDown') && tag !== 'INPUT') move(event.key === 'ArrowUp' ? -1 : 1);
    else if (event.key === 'j' || event.key === 'J') focusRegion(1);
    else if (event.key === 'k' || event.key === 'K') focusRegion(-1);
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
