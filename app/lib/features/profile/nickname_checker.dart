import 'dart:async';

import 'package:flutter/foundation.dart';

import 'profile.dart';

/// 닉네임의 형식과 중복을 확인한다. 입력을 멈춘 뒤에만 서버에 묻는다.
class NicknameChecker extends ChangeNotifier {
  NicknameChecker(this._check, {this.original});

  static const debounce = Duration(milliseconds: 400);

  /// 쓸 수 없으면 이유를, 쓸 수 있으면 `null`을 돌려준다.
  final Future<String?> Function(String nickname) _check;

  /// 지금 쓰는 내 닉네임. 중복으로 보지 않는다.
  final String? original;

  Timer? _timer;
  String _text = '';
  String? _checkedText;
  bool _disposed = false;

  String? get error => _error;
  String? _error;

  /// 서버에서 쓸 수 있다고 확인했는지.
  bool get available => _error == null && _checkedText == _text;

  void onChanged(String text) {
    _text = text;
    _checkedText = null;
    _timer?.cancel();
    // 쓰는 중에는 짧다고 재촉하지 않고, 쓸 수 없는 글자만 바로 알린다.
    _error = text.length < 2 ? null : validateNickname(text);
    if (_error == null && text.length >= 2 && text != original) {
      _timer = Timer(debounce, () => unawaited(_ask(text)));
    }
    notifyListeners();
  }

  /// 다음으로 넘어가도 되는지. 서버에 닿지 못하면 넘어가고, 저장할 때 다시 확인된다.
  Future<bool> validate(String text) async {
    _text = text;
    _timer?.cancel();
    if (validateNickname(text) case final error?) {
      _checkedText = null;
      _error = error;
      notifyListeners();
      return false;
    }
    if (text != original && _checkedText != text) await _ask(text);
    return _error == null && _text == text;
  }

  /// 저장할 때 서버가 알려준 오류를 보여준다.
  void reject(String error) {
    _checkedText = null;
    _error = error;
    notifyListeners();
  }

  Future<void> _ask(String text) async {
    final String? error;
    try {
      error = await _check(text);
    } on Object {
      return;
    }
    // 기다리는 동안 글자가 바뀌었으면 버린다.
    if (_disposed || _text != text) return;
    _checkedText = text;
    _error = error;
    notifyListeners();
  }

  @override
  void dispose() {
    _disposed = true;
    _timer?.cancel();
    super.dispose();
  }
}
