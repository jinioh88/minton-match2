import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../app_config.dart';
import '../auth/session.dart';
import '../auth/tokens.dart';
import 'api_exception.dart';

final dioProvider = Provider<Dio>((ref) {
  final dio = Dio(
    BaseOptions(
      baseUrl: AppConfig.apiBaseUrl,
      connectTimeout: const Duration(seconds: 10),
      sendTimeout: const Duration(seconds: 15),
      receiveTimeout: const Duration(seconds: 15),
    ),
  );
  ref.onDispose(dio.close);
  return dio;
});

final apiClientProvider = Provider<ApiClient>(
  (ref) =>
      ApiClient(ref.watch(dioProvider), ref.watch(sessionProvider.notifier)),
);

/// 서버를 부른다. 오류는 모두 [RequestException]으로 바꾼다.
class ApiClient {
  ApiClient(this._dio, this._session);

  static const _busyRetryDelays = [
    Duration(milliseconds: 300),
    Duration(seconds: 1),
  ];

  final Dio _dio;
  final Session _session;
  Future<void>? _refreshing;

  /// [authorized]면 접근 토큰을 붙이고, 만료됐으면 갱신한 뒤 한 번 더 보낸다.
  Future<Object?> request(
    String method,
    String path, {
    Object? body,
    Map<String, dynamic>? query,
    bool authorized = true,
  }) async {
    if (!authorized) return _send(method, path, body: body, query: query);

    final used = _session.current?.accessToken;
    try {
      return await _send(method, path, body: body, query: query, token: used);
    } on ApiException catch (error) {
      if (error.status != 401 || used == null) rethrow;
    }
    // 기다리는 동안 다른 요청이 이미 갱신했거나 로그아웃했으면 다시 갱신하지 않는다.
    if (_session.current?.accessToken == used) await refresh();
    return _send(
      method,
      path,
      body: body,
      query: query,
      token: _session.current?.accessToken,
    );
  }

  /// 갱신 토큰은 한 번 쓰면 버려지므로, 동시에 불러도 요청은 하나만 보낸다.
  Future<void> refresh() =>
      _refreshing ??= _refresh().whenComplete(() => _refreshing = null);

  Future<void> _refresh() async {
    final before = _session.current;
    if (before == null) return;
    final Object? response;
    try {
      response = await _send(
        'POST',
        '/api/v1/auth/token',
        body: {'refreshToken': before.refreshToken},
      );
    } on ApiException catch (error) {
      if (error.status == 401 && _isCurrent(before)) await _session.clear();
      rethrow;
    }
    // 갱신하는 사이에 로그아웃했으면 되살리지 않는다.
    final latest = _session.current;
    if (latest == null || !_isCurrent(before)) return;
    final json = response! as Map<String, dynamic>;
    await _session.save(
      latest.copyWith(
        accessToken: json['accessToken'] as String,
        refreshToken: json['refreshToken'] as String,
      ),
    );
  }

  bool _isCurrent(Credentials credentials) =>
      _session.current?.refreshToken == credentials.refreshToken;

  /// 서버가 몰려 처리하지 못했으면(`SERVICE_BUSY`) 잠깐 쉬고 같은 요청을 다시 보낸다.
  Future<Object?> _send(
    String method,
    String path, {
    Object? body,
    Map<String, dynamic>? query,
    String? token,
  }) async {
    for (final delay in _busyRetryDelays) {
      try {
        return await _sendOnce(
          method,
          path,
          body: body,
          query: query,
          token: token,
        );
      } on ApiException catch (error) {
        if (error.code != 'SERVICE_BUSY') rethrow;
      }
      await Future<void>.delayed(delay);
    }
    return _sendOnce(method, path, body: body, query: query, token: token);
  }

  Future<Object?> _sendOnce(
    String method,
    String path, {
    Object? body,
    Map<String, dynamic>? query,
    String? token,
  }) async {
    try {
      final response = await _dio.request<Object?>(
        path,
        data: body,
        queryParameters: query,
        options: Options(
          method: method,
          headers: {if (token != null) 'Authorization': 'Bearer $token'},
        ),
      );
      return response.data;
    } on DioException catch (error) {
      final response = error.response;
      if (response?.statusCode case final status?) {
        throw ApiException.fromResponse(status, response?.data);
      }
      throw const NetworkException();
    }
  }
}
