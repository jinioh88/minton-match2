// 통합 테스트용 가짜 카카오 서버. 백엔드가 카카오 대신 여기에 토큰을 확인한다.
//
//   dart run tool/fake_kakao.dart
//
// 토큰 `fake-<번호>`를 그 번호의 카카오 회원으로 답한다. 앱에는 들어가지 않는다.
import 'dart:convert';
import 'dart:io';

const _port = 18080;

/// 로컬 백엔드 설정(`application-local.yaml`)의 카카오 앱 번호.
const _appId = 1716564;

Future<void> main() async {
  final server = await HttpServer.bind(InternetAddress.loopbackIPv4, _port);
  stdout.writeln('가짜 카카오 서버: http://localhost:$_port');
  await for (final request in server) {
    final token = request.headers.value('authorization') ?? '';
    final id = RegExp(r'^Bearer fake-(\d+)$').firstMatch(token)?.group(1);
    final known = request.uri.path == '/v1/user/access_token_info';
    request.response
      ..statusCode = known && id != null ? 200 : 401
      ..headers.contentType = ContentType.json
      ..write(
        jsonEncode(
          known && id != null
              ? {'id': int.parse(id), 'app_id': _appId, 'expires_in': 3600}
              : {'code': -401, 'msg': 'invalid token'},
        ),
      );
    await request.response.close();
  }
}
