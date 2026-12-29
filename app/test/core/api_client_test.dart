import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/core/api/api_client.dart';
import 'package:minton_match/core/api/api_exception.dart';
import 'package:minton_match/core/app_config.dart';
import 'package:minton_match/core/auth/session.dart';

import '../support/fake_api.dart';

const _me = 'GET /api/v1/members/me';
const _token = 'POST /api/v1/auth/token';

/// 새 접근 토큰만 받아 주는 서버.
Future<Reply> _onlyFresh(FakeRequest request) async =>
    request.token == 'access-2'
    ? (200, profileJson())
    : (401, {'code': 'UNAUTHORIZED', 'message': '로그인이 필요해요'});

const _newTokens = {'accessToken': 'access-2', 'refreshToken': 'refresh-2'};

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  Future<(TestApp, ApiClient)> create(Map<String, Handler> handlers) async {
    final app = await TestApp.create(
      handlers: handlers,
      credentials: memberCredentials,
    );
    addTearDown(app.container.dispose);
    return (app, app.container.read(apiClientProvider));
  }

  test('동시에 만료된 요청들이 갱신 한 번으로 모두 성공한다', () async {
    final (app, client) = await create({
      _me: _onlyFresh,
      _token: (request) async {
        await Future<void>.delayed(const Duration(milliseconds: 20));
        return (200, _newTokens);
      },
    });

    await Future.wait([
      for (var i = 0; i < 5; i++) client.request('GET', '/api/v1/members/me'),
    ]);

    expect(app.api.of(_token), hasLength(1));
    expect(app.api.of(_token).single.body, {'refreshToken': 'refresh-1'});
    expect(app.storage.value?.refreshToken, 'refresh-2');
  });

  test('늦게 401을 받은 요청은 이미 바뀐 토큰을 쓴다', () async {
    final late = Completer<void>();
    var calls = 0;
    final (app, client) = await create({
      _me: (request) async {
        if (++calls == 1) await late.future;
        return _onlyFresh(request);
      },
      _token: FakeApi.reply(200, _newTokens),
    });

    final slow = client.request('GET', '/api/v1/members/me');
    await client.request('GET', '/api/v1/members/me');
    late.complete();
    await slow;

    expect(app.api.of(_token), hasLength(1));
  });

  test('갱신 토큰이 만료됐으면 로그아웃 상태가 된다', () async {
    final (app, client) = await create({
      _me: _onlyFresh,
      _token: FakeApi.error(401, 'REFRESH_TOKEN_INVALID', '다시 로그인해 주세요'),
    });

    await expectLater(
      client.request('GET', '/api/v1/members/me'),
      throwsA(
        isA<ApiException>().having(
          (error) => error.code,
          'code',
          'REFRESH_TOKEN_INVALID',
        ),
      ),
    );
    expect(app.container.read(sessionStatusProvider), SessionStatus.guest);
    expect(app.storage.value, isNull);
  });

  test('갱신 중 연결이 끊겨도 로그아웃되지 않는다', () async {
    final (app, client) = await create({
      _me: _onlyFresh,
      _token: FakeApi.offline(),
    });

    await expectLater(
      client.request('GET', '/api/v1/members/me'),
      throwsA(isA<NetworkException>()),
    );
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
    expect(app.storage.value?.refreshToken, 'refresh-1');
  });

  final busy = FakeApi.error(503, 'SERVICE_BUSY', '잠시 후 다시 시도해 주세요');

  test('갱신이 몰려 503을 받으면 같은 토큰으로 다시 보낸다', () async {
    var calls = 0;
    final (app, client) = await create({
      _me: _onlyFresh,
      _token: (request) =>
          ++calls < 3 ? busy(request) : FakeApi.reply(200, _newTokens)(request),
    });

    await client.request('GET', '/api/v1/members/me');

    expect(app.api.of(_token).map((request) => request.body), [
      for (var i = 0; i < 3; i++) {'refreshToken': 'refresh-1'},
    ]);
    expect(app.storage.value?.refreshToken, 'refresh-2');
  });

  test('503이 이어져도 로그아웃되지 않는다', () async {
    final (app, client) = await create({_me: _onlyFresh, _token: busy});

    await expectLater(
      client.request('GET', '/api/v1/members/me'),
      throwsA(isA<ApiException>().having((e) => e.status, 'status', 503)),
    );
    expect(app.api.of(_token), hasLength(3));
    expect(app.container.read(sessionStatusProvider), SessionStatus.member);
    expect(app.storage.value?.refreshToken, 'refresh-1');
  });

  test('503 뒤에 이미 쓴 토큰이라고 하면 로그아웃된다', () async {
    var calls = 0;
    final (app, client) = await create({
      _me: _onlyFresh,
      _token: (request) => ++calls == 1
          ? busy(request)
          : FakeApi.error(401, 'REFRESH_TOKEN_INVALID', '다시 로그인해 주세요')(request),
    });

    await expectLater(
      client.request('GET', '/api/v1/members/me'),
      throwsA(isA<ApiException>()),
    );
    expect(app.container.read(sessionStatusProvider), SessionStatus.guest);
  });

  test('이유를 모르는 503은 다시 보내지 않는다', () async {
    final (app, client) = await create({_me: FakeApi.reply(503)});

    await expectLater(
      client.request('GET', '/api/v1/members/me'),
      throwsA(isA<ApiException>()),
    );
    expect(app.api.of(_me), hasLength(1));
  });

  test('갱신하는 사이에 로그아웃하면 되살아나지 않는다', () async {
    final refreshed = Completer<Reply>();
    final (app, client) = await create({_token: (_) => refreshed.future});

    final refreshing = client.refresh();
    await app.container.read(sessionProvider.notifier).clear();
    refreshed.complete((200, _newTokens));
    await refreshing;

    expect(app.container.read(sessionStatusProvider), SessionStatus.guest);
    expect(app.storage.value, isNull);
  });

  test('오류 형식을 읽고, 형식이 다르면 기본 문구를 쓴다', () {
    final error = ApiException.fromResponse(400, {
      'code': 'INVALID_REQUEST',
      'message': '입력한 내용을 다시 확인해 주세요',
      'fields': [
        {'field': 'nickname', 'message': '닉네임은 2~12자로 적어 주세요'},
      ],
    });
    expect(error.code, 'INVALID_REQUEST');
    expect(error.fields, {'nickname': '닉네임은 2~12자로 적어 주세요'});

    final broken = ApiException.fromResponse(502, '<html>');
    expect(broken.message, '잠시 후 다시 시도해 주세요');
  });

  test('출시용 빌드는 http 주소를 거부한다', () {
    expect(
      () => AppConfig.validate(baseUrl: 'http://a.kr', isRelease: true),
      throwsStateError,
    );
    AppConfig.validate(baseUrl: 'https://a.kr', isRelease: true);
    AppConfig.validate(baseUrl: 'http://localhost:8080', isRelease: false);
  });
}
