# 0001. 기술 스택

- 상태: 승인
- 날짜: 2026-12-22

## 배경

혼자 개발하고 Claude Code로 백엔드, 웹, 앱 세션을 나눈다. 직접 읽고 판단할 수 있는 기술이 필요하다.

## 결정

백엔드는 Spring Boot(Java), 앱은 Flutter, 웹은 Next.js(TypeScript)를 사용한다. 세 프로젝트는 OpenAPI 명세로 연결한다.

## 검토한 대안

- **백엔드도 TypeScript:** 웹과 언어를 통일하고 메모리를 덜 쓰지만, 가장 익숙한 것은 Spring이다.
- **React Native:** 웹과 언어를 통일할 수 있지만 Flutter를 선호한다.
- **Kotlin:** Spring에서 똑같이 쓸 수 있다. 특별한 선호가 없으면 Java로 시작한다.

## 결과

언어가 세 가지(Java, Dart, TypeScript)라 코드를 공유할 수 없다. 대신 API 명세에서 타입을 생성하고, 규칙 검증은 백엔드를 기준으로 한다.
