import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:minton_match/core/api/api_client.dart';
import 'package:minton_match/core/auth/credential_storage.dart';
import 'package:minton_match/core/auth/session.dart';
import 'package:minton_match/core/auth/tokens.dart';
import 'package:minton_match/core/korea_time.dart';
import 'package:minton_match/core/push/push_service.dart';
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
    DateTime Function()? clock,
    PushService push = const NoPush(),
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
        pushServiceProvider.overrideWithValue(push),
        clockProvider.overrideWithValue(clock ?? () => testNow),
      ],
    );
    return TestApp._(api, storage, login, container);
  }

  final FakeApi api;
  final MemoryCredentialStorage storage;
  final FakeKakao kakao;
  final ProviderContainer container;
}

/// 한국 시간으로 2026-12-30(수) 12:00.
final testNow = DateTime.utc(2026, 12, 30, 3);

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

/// 은평구, 12/31(목) 14:00~17:00. B~C 4자리와 D~초심 2자리.
Map<String, dynamic> meetupJson([Map<String, dynamic> changes = const {}]) => {
  'meetupId': 1,
  'type': 'PERSONAL',
  'status': 'OPEN',
  'startAt': '2026-12-31T05:00:00Z',
  'endAt': '2026-12-31T08:00:00Z',
  'area': {'code': '11380', 'name': '은평구', 'sido': '서울특별시'},
  'placeName': '한빛체육관',
  // API는 높은 급수부터 준다.
  'slots': [slotJson('C', 'B', 4), slotJson('BEGINNER', 'D', 2)],
  'composition': [
    {'skillLevel': 'B', 'count': 1},
    {'skillLevel': 'C', 'count': 3},
    {'skillLevel': 'D', 'count': 1},
  ],
  'beginnerWelcome': true,
  'beginnerSeatsLeft': 2,
  'forMe': null,
  'genderCondition': 'ANY',
  'matchTypes': <String>[],
  'feeWon': 8000,
  ...changes,
};

Map<String, dynamic> slotJson(
  String low,
  String high,
  int capacity, {
  int? seatsLeft,
  bool? forMe,
  bool? inRange,
}) => {
  'slotId': capacity,
  'minSkillLevel': low,
  'maxSkillLevel': high,
  'capacity': capacity,
  'takenCount': capacity - (seatsLeft ?? capacity),
  'seatsLeft': seatsLeft ?? capacity,
  'forMe': forMe,
  'myLevelInRange': inRange ?? forMe,
};

Map<String, dynamic> detailJson([Map<String, dynamic> changes = const {}]) => {
  ...meetupJson(),
  'description': '실내화만 챙겨 오세요',
  'myEligibility': {'applicable': false, 'reason': 'NOT_LOGGED_IN'},
  'createdAt': '2026-12-30T00:00:00Z',
  ...changes,
};

Map<String, dynamic> pageJson(
  List<Map<String, dynamic>> items, [
  String? nextCursor,
]) => {'items': items, 'nextCursor': nextCursor};

/// 셔틀콕이 아닌 신청자. 급수 C, B~C 구간.
Map<String, dynamic> applicantJson([
  Map<String, dynamic> changes = const {},
  Map<String, dynamic> stats = const {},
]) => {
  'applicationId': 7,
  'status': 'PENDING',
  'nickname': '유나',
  'gender': 'FEMALE',
  'appliedSkillLevel': 'C',
  'currentSkillLevel': 'C',
  'skillLevelUpdatedAt': null,
  'slot': slotJson('C', 'B', 4, seatsLeft: 2),
  'message': '은평구에 살아서 가까워요',
  'appliedAt': '2026-12-30T01:00:00Z',
  'careerMonths': null,
  'lessonMonths': null,
  'introduction': null,
  'stats': {
    'participationCount': 4,
    'noShowCount': 1,
    'playedTogetherCount': 2,
    'firstTime': false,
    'joinedAt': '2026-11-30T15:30:00Z',
    ...stats,
  },
  ...changes,
};

Map<String, dynamic> participantJson(
  String nickname, {
  String status = 'JOINED',
  bool late = false,
  String? reason,
}) => {
  'participantId': nickname.hashCode,
  'status': status,
  'nickname': nickname,
  'skillLevel': 'B',
  'slot': slotJson('C', 'B', 4),
  'joinedAt': '2026-12-30T01:00:00Z',
  'endedAt': null,
  'lateCancellation': late,
  'removalReason': ?reason,
};

/// [changed]가 있으면 신청할 때는 12/30(수) 10:00~12:00 마포구 옛체육관, 5,000원이었다.
Map<String, dynamic> applicationJson(
  String status, {
  List<String> changed = const [],
}) => {
  'appliedSnapshot': {
    'startAt': '2026-12-30T01:00:00Z',
    'endAt': '2026-12-30T03:00:00Z',
    'area': {'code': '11440', 'name': '마포구', 'sido': '서울특별시'},
    'placeName': '옛체육관',
    'feeWon': 5000,
  },
  'changedSinceApplied': changed,
  'applicationId': 7,
  'status': status,
  'slot': slotJson('C', 'B', 4),
  'message': null,
  'appliedAt': '2026-12-30T01:00:00Z',
  'decidedAt': null,
};

Map<String, dynamic> participationJson(
  String status, {
  String lateFrom = '2026-12-30T05:00:00Z',
  bool? exempt,
  String? reason,
}) => {
  'lateCancellationExempt': ?exempt,
  'removalReason': ?reason,
  'participantId': 9,
  'status': status,
  'slot': slotJson('C', 'B', 4),
  'joinedAt': '2026-12-30T01:00:00Z',
  'lateCancellationFrom': lateFrom,
};
