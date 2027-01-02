import { readFileSync, readdirSync, statSync } from 'node:fs';
import { dirname, join, sep } from 'node:path';
import { describe, expect, it } from 'vitest';
import { ROLE_PALETTES } from '@/features/accessibility/rolePalette';

/**
 * static guards for the theme system. the light-mode login button vanished
 * because tokens referenced variables that only existed inside an unused
 * theme block; these checks fail the build if that ever happens again.
 */

const SRC = join(__dirname, '..');
const tokens = readFileSync(join(SRC, 'styles/tokens.css'), 'utf8');
const remaps = readFileSync(join(SRC, 'styles/theme-remaps.css'), 'utf8');
const globals = readFileSync(join(SRC, 'app/globals.css'), 'utf8');
const tailwind = readFileSync(join(SRC, '../tailwind.config.ts'), 'utf8');

const stripComments = (css: string) => css.replace(/\/\*[\s\S]*?\*\//g, '');

/** declarations inside the first block whose selector list contains `selector`. */
function blockFor(css: string, selector: string): string {
  const clean = stripComments(css);
  const re = /([^{}]+)\{([^{}]*)\}/g;
  for (let m = re.exec(clean); m; m = re.exec(clean)) {
    const selectors = m[1].split(',').map((s) => s.trim());
    if (selectors.includes(selector)) return m[2];
  }
  throw new Error(`no block for ${selector}`);
}

const declared = (body: string) => new Set([...body.matchAll(/(--[\w-]+)\s*:/g)].map((m) => m[1]));

function sourceFiles(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const path = join(dir, name);
    if (statSync(path).isDirectory()) return sourceFiles(path);
    return /\.(tsx?|css)$/.test(name) && !name.endsWith('.test.ts') ? [path] : [];
  });
}

const SEMANTIC = [
  '--bg-primary',
  '--bg-secondary',
  '--bg-gradient',
  '--bg-card',
  '--bg-card-hover',
  '--border-color',
  '--border-strong',
  '--text-primary',
  '--text-secondary',
  '--text-muted',
  '--accent',
  '--accent-hover',
  '--accent-strong',
  '--accent-soft',
  '--accent-contrast',
  '--warm-accent',
  '--warm-accent-soft',
  '--focus-ring',
  '--ek-ok',
  '--ek-warn',
  '--ek-danger',
  '--ek-info',
  '--p50',
  '--p100',
  '--p200',
  '--p300',
  '--p400',
  '--p500',
  '--p600',
  '--p700',
  '--p900',
];

const HUES = ['050', '100', '200', '300', '400', '500', '600', '700', '800', '900', '950']
  .map((step) => `--hue-${step}`)
  .concat('--hue-fill', '--hue-fill-hover');

describe('theme tokens', () => {
  it.each(["[data-theme='dark']", "[data-theme='light']", "[data-theme='calm']"])(
    '%s defines every semantic token',
    (selector) => {
      const vars = declared(blockFor(tokens, selector));
      expect(SEMANTIC.filter((name) => !vars.has(name))).toEqual([]);
    },
  );

  it.each(ROLE_PALETTES.map((p) => `[data-role='${p}']`))('%s defines the whole hue ramp', (selector) => {
    const vars = declared(blockFor(tokens, selector));
    expect(HUES.filter((name) => !vars.has(name))).toEqual([]);
  });

  it('has a css block for every palette the app can set, and no extra ones', () => {
    const inCss = [...stripComments(tokens).matchAll(/\[data-role='([\w-]+)'\]/g)].map((m) => m[1]);
    expect([...new Set(inCss)].sort()).toEqual([...ROLE_PALETTES].sort());
  });

  it('never combines two values of the same attribute (such selectors can not match)', () => {
    const all = stripComments(tokens + remaps + globals);
    expect(all).not.toMatch(/\[data-theme=[^\]]+\]\[data-theme=/);
    expect(all).not.toMatch(/\[data-role=[^\]]+\]\[data-role=/);
  });

  it('only references css variables that resolve in every role and mode', () => {
    // a variable is always available only if a block that includes :root
    // declares it; one declared only inside a single theme or role block is
    // undefined everywhere else (the original light-mode bug).
    const available = new Set<string>();
    for (const css of [tokens, remaps, globals]) {
      const re = /([^{}]+)\{([^{}]*)\}/g;
      const clean = stripComments(css);
      for (let m = re.exec(clean); m; m = re.exec(clean)) {
        if (m[1].split(',').some((s) => s.trim() === ':root')) {
          for (const name of declared(m[2])) available.add(name);
        }
      }
    }
    // A feature's css module may declare its own variables, on a plain class so that
    // no theme lacks them. They count only inside that feature's folder.
    const files = sourceFiles(SRC).map((path) => ({ path, text: readFileSync(path, 'utf8') }));
    const local = files
      .filter((f) => f.path.endsWith('.module.css'))
      .map((f) => ({
        folder: dirname(f.path) + sep,
        names: new Set(
          [...stripComments(f.text).matchAll(/([^{}]+)\{([^{}]*)\}/g)]
            .filter((m) => /^\.[\w-]+$/.test(m[1].trim()))
            .flatMap((m) => [...declared(m[2])]),
        ),
      }));
    const shared = [tokens, remaps, globals, tailwind].map((text) => ({ path: '', text }));
    const missing = new Set<string>();
    for (const { path, text } of [...shared, ...files]) {
      const own = (name: string) => local.some((l) => path.startsWith(l.folder) && l.names.has(name));
      for (const m of stripComments(text).matchAll(/var\((--[\w-]+)/g)) {
        const name = m[1];
        // tailwind's own runtime variables are set by its utilities
        if (!name.startsWith('--tw-') && !available.has(name) && !own(name)) missing.add(name);
      }
    }
    expect([...missing].sort()).toEqual([]);
  });
});

it('never fades legacy text with transparency, which made small hints unreadable', () => {
  const faded = [...stripComments(remaps).matchAll(/\.text-purple-[^{]*\{[^}]*transparent[^}]*\}/g)].map((m) => m[0]);
  expect(faded).toEqual([]);
});

describe('status text', () => {
  const rgb = (hex: string) => [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16));
  const luminance = (colour: number[]) => {
    const [r, g, b] = colour.map((v) => (v / 255 <= 0.03928 ? v / 255 / 12.92 : ((v / 255 + 0.055) / 1.055) ** 2.4));
    return 0.2126 * r + 0.7152 * g + 0.0722 * b;
  };
  const contrast = (a: number[], b: number[]) => {
    const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x);
    return (light + 0.05) / (dark + 0.05);
  };
  // The fills behind messages: Tailwind green-600, red-600 and amber-500 at 20%.
  const fills = { '--ek-ok': '#16a34a', '--ek-danger': '#dc2626', '--ek-warn': '#f59e0b' };

  it.each(['light', 'calm'])('is readable on its own tint in %s', (theme) => {
    const block = blockFor(tokens, `[data-theme='${theme}']`);
    const value = (name: string) => rgb(new RegExp(`${name}:\\s*(#[0-9a-f]{6})`).exec(block)![1]);
    const card = value('--bg-card');
    for (const [name, fill] of Object.entries(fills)) {
      const tint = rgb(fill).map((v, i) => v * 0.2 + card[i] * 0.8);
      expect(contrast(value(name), tint), name).toBeGreaterThanOrEqual(4.5);
    }
  });
});
