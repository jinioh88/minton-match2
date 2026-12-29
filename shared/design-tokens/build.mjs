// tokens.json에서 웹용 CSS와 Flutter용 Dart를 만들고 글자 대비를 확인한다.
// 실행: node shared/design-tokens/build.mjs   (확인만: --check)
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const t = JSON.parse(readFileSync(join(here, 'tokens.json'), 'utf8'));
const kebab = (s) => s.replace(/[A-Z]/g, (c) => '-' + c.toLowerCase());
const cap = (s) => s[0].toUpperCase() + s.slice(1);

// 글자와 바탕의 대비. 글자는 4.5, 입력창 테두리 같은 표시는 3 이상이어야 한다.
const lum = (hex) => {
  const [r, g, b] = [1, 3, 5].map((i) => {
    const v = parseInt(hex.slice(i, i + 2), 16) / 255;
    return v <= 0.04045 ? v / 12.92 : ((v + 0.055) / 1.055) ** 2.4;
  });
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
};
const ratio = (a, b) => {
  const [x, y] = [lum(a), lum(b)].sort((p, q) => q - p);
  return (x + 0.05) / (y + 0.05);
};
const c = Object.fromEntries(Object.entries(t.color).map(([k, v]) => [k, v.value]));
const pairs = [
  ['text', 'background', 4.5], ['text', 'surface', 4.5], ['text', 'highlight', 4.5], ['text', 'highlightSubtle', 4.5],
  ['text', 'brandSubtle', 4.5], ['textSecondary', 'background', 4.5], ['textSecondary', 'surface', 4.5],
  ['textSecondary', 'highlightSubtle', 4.5], ['textSecondary', 'brandSubtle', 4.5], ['textOnBrand', 'brand', 4.5],
  ['textOnDark', 'brandStrong', 4.5], ['textOnDark', 'brandDeep', 4.5], ['textOnDark', 'text', 4.5], ['textOnDark', 'danger', 4.5],
  ['danger', 'background', 4.5], ['danger', 'dangerSubtle', 4.5],
  ['disabledText', 'disabled', 4.5], ['brandStrong', 'background', 4.5], ['brandStrong', 'surface', 4.5], ['brandStrong', 'brandSubtle', 4.5], ['control', 'background', 3], ['focus', 'background', 3],
].map(([a, b, min]) => [a, b, ratio(c[a], c[b]), min]);
for (const [k, g] of Object.entries(t.grade)) pairs.push([`grade.${k}.text`, `grade.${k}`, ratio(g.text, g.background), 4.5]);
const bad = pairs.filter((p) => p[2] < p[3]);
for (const [a, b, r, min] of pairs) console.log(`${r < min ? '미달' : '통과'} ${r.toFixed(1)} (기준 ${min}) ${a} / ${b}`);
if (bad.length) { console.error('글자 대비가 부족한 조합이 있습니다.'); process.exit(1); }

const head = 'tokens.json에서 자동으로 만든 파일. 직접 수정하지 않는다.';
let css = `/* ${head} */\n:root {\n`;
for (const [k, v] of Object.entries(c)) css += `  --color-${kebab(k)}: ${v};\n`;
for (const [k, g] of Object.entries(t.grade)) css += `  --grade-${k}: ${g.background};\n  --grade-${k}-text: ${g.text};\n`;
for (const group of ['space', 'radius', 'size']) for (const [k, v] of Object.entries(t[group])) css += `  --${group}-${kebab(k)}: ${v}px;\n`;
css += `  --font-family: "Pretendard Variable", Pretendard, "Apple SD Gothic Neo", "Noto Sans KR", sans-serif;\n`;
const fonts = Object.entries(t.font).filter(([k]) => k !== 'family');
for (const [k, f] of fonts) css += `  --font-${kebab(k)}: ${f.weight} ${f.size / 16}rem/${f.lineHeight} var(--font-family);\n`;
css += '}\n';

const color = (h) => { const x = h.slice(1); return `Color(0x${(x.length === 8 ? x.slice(6) + x.slice(0, 6) : 'ff' + x).toUpperCase()})`; };
let dart = `// ${head}\nimport 'package:flutter/widgets.dart';\n\nabstract final class AppColors {\n`;
for (const [k, v] of Object.entries(c)) dart += `  static const ${k} = ${color(v)};\n`;
dart += '}\n\nenum Grade {\n' + Object.entries(t.grade).sort((a, b) => a[1].order - b[1].order)
  .map(([k, g]) => `  ${k}('${g.label}', '${g.short}', ${g.order}, ${color(g.background)}, ${color(g.text)})`).join(',\n') +
  `;\n\n  const Grade(this.label, this.short, this.order, this.background, this.text);\n  final String label;\n  final String short;\n  final int order;\n  final Color background;\n  final Color text;\n}\n`;
for (const group of ['space', 'radius', 'size']) {
  dart += `\nabstract final class App${cap(group)} {\n`;
  for (const [k, v] of Object.entries(t[group])) dart += `  static const double ${k} = ${v};\n`;
  dart += '}\n';
}
dart += '\nabstract final class AppText {\n';
for (const [k, f] of fonts) dart += `  static const ${k} = TextStyle(fontFamily: '${t.font.family}', fontSize: ${f.size}, height: ${f.lineHeight}, fontWeight: FontWeight.w${f.weight});\n`;
dart += '}\n';

const pubspec = `# ${head}
name: minton_design_tokens
description: 민턴트립 디자인 값
publish_to: none
version: 0.0.1

environment:
  sdk: ">=3.5.0 <4.0.0"

dependencies:
  flutter:
    sdk: flutter
`;

const outputs = [
  [join(here, 'dist/tokens.css'), css],
  [join(here, 'dist/flutter/lib/tokens.dart'), dart],
  [join(here, 'dist/flutter/pubspec.yaml'), pubspec],
  [join(here, '../../docs/design/design-system/tokens.css'), css],
];
if (process.argv.includes('--check')) {
  const stale = outputs.filter(([p, s]) => !existsSync(p) || readFileSync(p, 'utf8') !== s);
  if (stale.length) { console.error('다시 생성해야 할 파일:\n' + stale.map((x) => x[0]).join('\n')); process.exit(1); }
} else for (const [p, s] of outputs) { mkdirSync(dirname(p), { recursive: true }); writeFileSync(p, s); }
