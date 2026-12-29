import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:minton_match/core/api/api_client.dart';
import 'package:minton_match/core/auth/credential_storage.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/features/auth/auth_repository.dart';
import 'package:minton_match/features/auth/social_login.dart';
import 'package:shared_preferences/shared_preferences.dart';

typedef Reply = (int status, Object? body);
typedef Handler = Future<Reply> Function(FakeRequest request);

class FakeRequest {
  FakeRequest(this.options);

  final RequestOptions options;

  String get route => '${options.method} ${options.path}';
  Map<String, dynamic> get body => options.data as Map<String, dynamic>;
  String? get token => (options.headers['Authorization'] as String?)
      ?.replaceFirst('Bearer ', '');
}

/// 명세대로 답하는 가짜 서버. 정하지 않은 주소를 부르면 테스트가 실패한다.
class FakeApi implements HttpClientAdapter {
  FakeApi([Map<String, Handler> handlers = const {}])
    : handlers = {...reference, ...handlers};

  final Map<String, Handler> handlers;
  final requests = <FakeRequest>[];

  Iterable<FakeRequest> of(String route) =>
      requests.where((request) => request.route == route);

  static Handler reply(int status, [Object? body]) =>
      (_) async => (status, body);

  static Handler offline() =>
      (request) async => throw DioException.connectionError(
        requestOptions: request.options,
        reason: 'offline',
      );

  static Handler error(
    int status,
    String code,
    String message, [
    Map<String, String> fields = const {},
  ]) => reply(status, {
    'code': code,
    'message': message,
    if (fields.isNotEmpty)
      'fields': [
        for (final entry in fields.entries)
          {'field': entry.key, 'message': entry.value},
      ],
  });

  static final reference = <String, Handler>{
    'GET /api/v1/skill-levels': reply(200, [
      for (final (index, level) in [
        'BEGINNER',
        'D',
        'C',
        'B',
        'A',
        'S',
      ].indexed)
        {
          'level': level,
          'order': index + 1,
          'label': level == 'BEGINNER' ? '초심' : level,
          'description': '$level 설명',
        },
    ]),
    'GET /api/v1/areas': reply(200, [
      {
        'sido': '서울특별시',
        'areas': [
          {'code': '11380', 'name': '은평구'},
          {'code': '11440', 'name': '마포구'},
          {'code': '11410', 'name': '서대문구'},
        ],
      },
      {
        'sido': '경기도 고양시',
        'areas': [
          {'code': '41281', 'name': '덕양구'},
        ],
      },
    ]),
  };

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    final request = FakeRequest(options);
    requests.add(request);
    final handler = handlers[request.route];
    if (handler == null) throw StateError('정하지 않은 요청: ${request.route}');
    final (status, body) = await handler(request);
    return ResponseBody.fromString(
      body == null ? '' : jsonEncode(body),
      status,
      headers: {
        if (body != null) Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

class MemoryCredentialStorage implements CredentialStorage {
  Credentials? value;

  @override
  Future<Credentials?> read() async => value;

  @override
  Future<void> write(Credentials credentials) async => value = credentials;

  @override
  Future<void> delete() async => value = null;
}

class FakeKakao implements SocialLogin {
  FakeKakao({this.token = 'kakao-token', this.error});

  /// `null`이면 이용자가 취소한 것이다.
  String? token;
  Object? error;
  int signOuts = 0;

  @override
  Future<String?> signIn() async {
    if (error case final error?) throw error;
    return token;
  }

  @override
  Future<void> signOut() async => signOuts++;
}

/// 가짜 서버와 저장소로 앱을 띄우는 데 필요한 것들.
class TestApp {
  TestApp._(this.api, this.storage, this.kakao, this.container);

  static Future<TestApp> create({
    Map<String, Handler> handlers = const {},
    Credentials? credentials,
    FakeKakao? kakao,
    Map<String, Object> preferences = const {},
  }) async {
    SharedPreferences.setMockInitialValues(preferences);
    final api = FakeApi(handlers);
    final storage = MemoryCredentialStorage()..value = credentials;
    final login = kakao ?? FakeKakao();
    final container = ProviderContainer(
      retry: (_, _) => null,
      overrides: [
        sharedPreferencesProvider.overrideWithValue(
          await SharedPreferences.getInstance(),
        ),
        dioProvider.overrideWithValue(
          Dio(BaseOptions(baseUrl: 'http://test'))..httpClientAdapter = api,
        ),
        credentialStorageProvider.overrideWithValue(storage),
        initialCredentialsProvider.overrideWithValue(credentials),
        kakaoLoginProvider.overrideWithValue(login),
      ],
    );
    return TestApp._(api, storage, login, container);
  }

  final FakeApi api;
  final MemoryCredentialStorage storage;
  final FakeKakao kakao;
  final ProviderContainer container;
}

const memberCredentials = Credentials(
  accessToken: 'access-1',
  refreshToken: 'refresh-1',
  status: MemberStatus.active,
);

const profileRequiredCredentials = Credentials(
  accessToken: 'access-0',
  refreshToken: 'refresh-0',
  status: MemberStatus.profileRequired,
);

Map<String, dynamic> profileJson([Map<String, dynamic> changes = const {}]) => {
  'memberId': 1,
  'status': 'ACTIVE',
  'nickname': '셔틀콕',
  'gender': 'FEMALE',
  'skillLevel': 'C',
  'skillLevelSelfReported': true,
  'areas': [
    {'code': '11380', 'name': '은평구', 'sido': '서울특별시'},
    {'code': '41281', 'name': '덕양구', 'sido': '경기도 고양시'},
  ],
  'careerMonths': null,
  'lessonMonths': null,
  'introduction': null,
  'joinedAt': '2026-12-31T15:30:00Z',
  ...changes,
};

Map<String, dynamic> loginJson(String status, {String suffix = '1'}) => {
  'result': 'LOGIN',
  'member': {'memberId': 1, 'status': status, 'nickname': null},
  'tokens': {
    'accessToken': 'access-$suffix',
    'accessTokenExpiresIn': 1800,
    'refreshToken': 'refresh-$suffix',
    'refreshTokenExpiresIn': 2592000,
  },
};
