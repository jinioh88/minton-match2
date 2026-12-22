# 디자인 토큰

앱과 웹이 함께 쓰는 색상, 글꼴, 간격, 크기 값이다. 사용 기준은 [디자인 시스템](../../docs/design/02-design-system.md)에 있다.

| 파일 | 내용 |
|---|---|
| [tokens.json](tokens.json) | 원본. 값은 여기서만 바꾼다 |
| [build.mjs](build.mjs) | 웹과 앱용 파일 생성, 글자 대비 확인 |
| [dist/tokens.css](dist/tokens.css) | 웹용 CSS 변수 |
| [dist/tokens.dart](dist/tokens.dart) | Flutter용 상수 |

값을 바꾼 뒤 저장소 루트에서 실행한다. 글자 대비가 부족하면 실패한다.

```bash
node shared/design-tokens/build.mjs
```

`dist/`의 파일은 직접 고치지 않는다. 웹과 앱은 `dist/` 파일을 가져다 쓰고 값을 코드에 따로 적지 않는다.
