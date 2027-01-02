import 'dart:async';

import 'package:app_settings/app_settings.dart';
import 'package:firebase_core/firebase_core.dart';
import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';

import '../app_config.dart';
import 'push_service.dart';

/// 설정한 값으로 Firebase에 연결한다. 값이 없거나 실패하면 푸시만 끈다.
Future<PushService> createPushService() async {
  final (appId, apiKey) = switch (defaultTargetPlatform) {
    TargetPlatform.android => (
      AppConfig.firebaseAndroidAppId,
      AppConfig.firebaseAndroidApiKey,
    ),
    TargetPlatform.iOS => (
      AppConfig.firebaseIosAppId,
      AppConfig.firebaseIosApiKey,
    ),
    _ => ('', ''),
  };
  const projectId = AppConfig.firebaseProjectId;
  const senderId = AppConfig.firebaseSenderId;
  if ([appId, apiKey, projectId, senderId].any((value) => value.isEmpty)) {
    return const NoPush();
  }
  try {
    if (Firebase.apps.isEmpty) {
      await Firebase.initializeApp(
        options: FirebaseOptions(
          apiKey: apiKey,
          appId: appId,
          messagingSenderId: senderId,
          projectId: projectId,
        ),
      );
    }
    final service = FirebasePush._(FirebaseMessaging.instance);
    await service._createChannels();
    return service;
  } on Object catch (error) {
    debugPrint('푸시를 켜지 못함: ${error.runtimeType}');
    return const NoPush();
  }
}

/// 기기를 Firebase 설치 ID로 구분한다. 예전의 등록 토큰과 섞어 쓰지 않는다.
class FirebasePush implements PushService {
  FirebasePush._(this._messaging);

  static const _registerTimeout = Duration(seconds: 10);

  /// Android에만 있다. `MainActivity`가 받는다.
  static const _channel = MethodChannel('com.mintontrip.app/push');
  static bool get _android => defaultTargetPlatform == TargetPlatform.android;

  final FirebaseMessaging _messaging;

  Future<void> _createChannels() async {
    if (_android) await _channel.invokeMethod<void>('createChannels');
  }

  @override
  Future<PushPermission> permission() async =>
      _read(await _messaging.getNotificationSettings());

  @override
  Future<PushPermission> ask() async =>
      _read(await _messaging.requestPermission());

  Future<PushPermission> _read(NotificationSettings settings) async {
    switch (settings.authorizationStatus) {
      case AuthorizationStatus.authorized || AuthorizationStatus.provisional:
        return PushPermission.granted;
      case AuthorizationStatus.deniedPermanently:
        return PushPermission.blocked;
      case AuthorizationStatus.notDetermined:
        return PushPermission.askable;
      case AuthorizationStatus.denied:
        // iPhone은 한 번 거절하면, Android 12 이하는 처음부터 권한 창이 없다.
        final hasDialog =
            _android &&
            await _channel.invokeMethod<bool>('hasPermissionDialog') == true;
        return hasDialog ? PushPermission.askable : PushPermission.blocked;
    }
  }

  @override
  Future<String?> register() async {
    final id = Completer<String?>();
    final subscription = registered.listen((value) {
      if (!id.isCompleted) id.complete(value);
    });
    try {
      await _messaging.register().timeout(_registerTimeout);
      return await id.future.timeout(_registerTimeout, onTimeout: () => null);
    } finally {
      await subscription.cancel();
    }
  }

  @override
  Future<void> unregister() =>
      _messaging.unregister().timeout(_registerTimeout);

  @override
  Stream<String> get registered => _messaging.onRegistered;

  @override
  Future<PushMessage?> initialMessage() async =>
      switch (await _messaging.getInitialMessage()) {
        null => null,
        final message => _convert(message),
      };

  @override
  Stream<PushMessage> get opened =>
      FirebaseMessaging.onMessageOpenedApp.map(_convert);

  @override
  Stream<PushMessage> get received => FirebaseMessaging.onMessage.map(_convert);

  static PushMessage _convert(RemoteMessage message) => PushMessage(
    id: message.messageId,
    title: message.notification?.title ?? '',
    body: message.notification?.body ?? '',
    data: message.data,
  );

  @override
  Future<void> clearDelivered() async {
    if (_android) await _channel.invokeMethod<void>('clearDelivered');
  }

  @override
  Future<void> openSettings() =>
      AppSettings.openAppSettings(type: AppSettingsType.notification);
}
