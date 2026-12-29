import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_button.dart';
import '../../components/app_toast.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import 'nickname_checker.dart';
import 'profile.dart';
import 'profile_fields.dart';
import 'profile_repository.dart';

/// 프로필 입력(A05). 닉네임과 성별, 급수, 동네의 세 단계다.
class ProfileSetupPage extends ConsumerStatefulWidget {
  const ProfileSetupPage({required this.from, super.key});

  final String from;

  @override
  ConsumerState<ProfileSetupPage> createState() => _ProfileSetupPageState();
}

class _ProfileSetupPageState extends ConsumerState<ProfileSetupPage> {
  static const _steps = 3;

  final _nickname = TextEditingController();
  final _scroll = ScrollController();
  late final _checker = NicknameChecker(
    ref.read(profileRepositoryProvider).checkNickname,
  );
  int _step = 0;
  Gender? _gender;
  Grade? _grade;
  Set<String> _areas = {};
  bool _loading = false;
  String? _error;

  @override
  void dispose() {
    _nickname.dispose();
    _scroll.dispose();
    _checker.dispose();
    super.dispose();
  }

  void _goTo(int step, {String? error}) {
    setState(() {
      _step = step;
      _error = error;
    });
    if (_scroll.hasClients) _scroll.jumpTo(0);
  }

  void _back() {
    if (_loading) return;
    if (_step > 0) {
      _goTo(_step - 1);
    } else if (context.canPop()) {
      context.pop();
    } else {
      context.go(AppRoutes.find);
    }
  }

  Future<void> _next() async {
    setState(() => _error = null);
    switch (_step) {
      case 0:
        setState(() => _loading = true);
        final valid = await _checker.validate(_nickname.text);
        if (!mounted) return;
        setState(() => _loading = false);
        if (_gender == null) {
          setState(() => _error = '성별을 골라 주세요');
        } else if (valid) {
          _goTo(1);
        }
      case 1:
        if (_grade == null) {
          setState(() => _error = '급수를 골라 주세요');
        } else {
          _goTo(2);
        }
      default:
        if (_areas.isEmpty) {
          setState(() => _error = '동네를 한 곳 이상 골라 주세요');
        } else {
          await _submit();
        }
    }
  }

  Future<void> _submit() async {
    setState(() => _loading = true);
    try {
      await ref
          .read(profileRepositoryProvider)
          .complete(
            ProfileInput(
              nickname: _nickname.text,
              gender: _gender!,
              grade: _grade!,
              areaCodes: _areas,
            ),
          );
      if (!mounted) return;
      showAppToast(context, '가입을 마쳤어요');
      context.go(widget.from);
    } on Object catch (error) {
      if (!mounted) return;
      setState(() => _loading = false);
      // 다시 로그인해야 하면 저장된 로그인은 이미 지워졌다.
      if (ref.read(sessionProvider) == null) {
        context.go(AppRoutes.withFrom(AppRoutes.login, widget.from));
        return;
      }
      _showError(error);
    }
  }

  /// 잘못된 항목이 있는 단계로 돌아가 이유를 보여준다. 입력한 값은 그대로 둔다.
  void _showError(Object error) {
    if (error is ApiException) {
      final nickname = error.code == 'NICKNAME_DUPLICATED'
          ? error.message
          : error.fields['nickname'];
      if (nickname != null) {
        _checker.reject(nickname);
        _goTo(0);
        return;
      }
      if (error.fields['gender'] case final message?) {
        _goTo(0, error: message);
        return;
      }
      if (error.fields['skillLevel'] case final message?) {
        _goTo(1, error: message);
        return;
      }
    }
    setState(() => _error = errorMessage(error));
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _back();
      },
      child: PageLayout(
        title: '프로필 만들기',
        onBack: _back,
        scrollController: _scroll,
        error: _error,
        footer: AppButton(
          label: _step < _steps - 1 ? '다음' : '가입 마치기',
          loading: _loading,
          onPressed: _next,
        ),
        children: [
          Semantics(
            label: '$_steps단계 중 ${_step + 1}단계',
            child: LinearProgressIndicator(
              value: (_step + 1) / _steps,
              minHeight: AppSpace.xs,
              borderRadius: BorderRadius.circular(AppRadius.full),
              color: AppColors.brandStrong,
              backgroundColor: AppColors.divider,
            ),
          ),
          const SizedBox(height: AppSpace.xl),
          ...switch (_step) {
            0 => [
              const Text('어떻게 불러 드릴까요?', style: AppText.display),
              const SizedBox(height: AppSpace.xl),
              NicknameField(controller: _nickname, checker: _checker),
              const SizedBox(height: AppSpace.lg),
              GenderPicker(
                selected: _gender,
                onSelected: (gender) => setState(() {
                  _gender = gender;
                  _error = null;
                }),
              ),
            ],
            1 => [
              const Text('급수를 골라 주세요', style: AppText.display),
              const SizedBox(height: AppSpace.sm),
              GradePicker(
                selected: _grade,
                onSelected: (grade) => setState(() {
                  _grade = grade;
                  _error = null;
                }),
              ),
            ],
            _ => [
              const Text('주로 어디서 치나요?', style: AppText.display),
              const SizedBox(height: AppSpace.sm),
              AreaPicker(
                selected: _areas,
                onChanged: (areas) => setState(() {
                  _areas = areas;
                  _error = null;
                }),
              ),
            ],
          },
        ],
      ),
    );
  }
}
