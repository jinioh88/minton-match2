import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:minton_match/core/auth/credential_storage.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../support/fake_api.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  Future<SecureCredentialStorage> create(Map<String, Object> values) async {
    SharedPreferences.setMockInitialValues(values);
    return SecureCredentialStorage(await SharedPreferences.getInstance());
  }

  test('저장한 로그인 정보를 다시 읽는다', () async {
    FlutterSecureStorage.setMockInitialValues({});
    final storage = await create({'installed': true});

    await storage.write(memberCredentials);
    final read = await storage.read();

    expect(read?.toJson(), memberCredentials.toJson());
  });

  test('새로 깐 앱은 키체인에 남은 예전 로그인을 지운다', () async {
    FlutterSecureStorage.setMockInitialValues({'credentials': '{}'});
    final storage = await create({});

    expect(await storage.read(), isNull);
    expect(await const FlutterSecureStorage().readAll(), isEmpty);
  });

  test('읽을 수 없는 값이면 지우고 비회원으로 시작한다', () async {
    FlutterSecureStorage.setMockInitialValues({'credentials': '깨진 값'});
    final storage = await create({'installed': true});

    expect(await storage.read(), isNull);
    expect(await const FlutterSecureStorage().readAll(), isEmpty);
  });
}
