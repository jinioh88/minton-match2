import 'dart:convert';

import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'tokens.dart';

/// 로그인 정보를 기기에 보관하는 곳.
abstract interface class CredentialStorage {
  Future<Credentials?> read();
  Future<void> write(Credentials credentials);
  Future<void> delete();
}

/// iOS 키체인과 Android 키스토어로 암호화해 보관한다.
class SecureCredentialStorage implements CredentialStorage {
  SecureCredentialStorage(this._preferences);

  static const _key = 'credentials';
  static const _installedKey = 'installed';

  final SharedPreferences _preferences;
  final _storage = const FlutterSecureStorage(
    iOptions: IOSOptions(
      accessibility: KeychainAccessibility.first_unlock_this_device,
    ),
  );

  @override
  Future<Credentials?> read() async {
    // iOS 키체인은 앱을 지워도 남는다. 새로 깐 앱이면 예전 로그인을 지운다.
    if (!_preferences.containsKey(_installedKey)) {
      await _storage.delete(key: _key);
      await _preferences.setBool(_installedKey, true);
      return null;
    }
    try {
      final json = await _storage.read(key: _key);
      if (json == null) return null;
      return Credentials.fromJson(jsonDecode(json) as Map<String, dynamic>);
    } on Object {
      // 읽을 수 없는 값이 남아 있으면 앱이 열리지 않는다. 지우고 다시 로그인하게 한다.
      await _storage.delete(key: _key);
      return null;
    }
  }

  @override
  Future<void> write(Credentials credentials) =>
      _storage.write(key: _key, value: jsonEncode(credentials.toJson()));

  @override
  Future<void> delete() => _storage.delete(key: _key);
}
