import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:shared_preferences/shared_preferences.dart';

import 'app/minton_app.dart';
import 'core/app_config.dart';
import 'core/auth/credential_storage.dart';
import 'core/auth/session.dart';
import 'core/push/firebase_push.dart';
import 'core/push/push_service.dart';
import 'features/auth/auth_repository.dart';

Future<void> main() => startApp();

/// 통합 테스트는 [overrides]로 카카오 로그인을 바꾸고, [push]로 푸시를 끈다.
Future<void> startApp({
  List<Override> overrides = const [],
  PushService? push,
}) async {
  WidgetsFlutterBinding.ensureInitialized();
  AppConfig.validate();
  LicenseRegistry.addLicense(() async* {
    final license = await rootBundle.loadString('assets/fonts/OFL.txt');
    yield LicenseEntryWithLineBreaks(['Pretendard'], license);
  });

  final preferences = await SharedPreferences.getInstance();
  final storage = SecureCredentialStorage(preferences);
  final credentials = await storage.read();
  final pushService = push ?? await createPushService();
  runApp(
    ProviderScope(
      // 실패하면 화면의 `다시 불러오기`로 다시 시도한다.
      retry: (_, _) => null,
      overrides: [
        sharedPreferencesProvider.overrideWithValue(preferences),
        credentialStorageProvider.overrideWithValue(storage),
        initialCredentialsProvider.overrideWithValue(credentials),
        pushServiceProvider.overrideWithValue(pushService),
        ...overrides,
      ],
      child: const MintonApp(),
    ),
  );
}
