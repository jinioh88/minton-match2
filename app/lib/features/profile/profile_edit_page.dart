import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_text_field.dart';
import '../../components/app_toast.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/app_config.dart';
import '../../core/auth/session.dart';
import '../../core/reference/reference_data.dart';
import 'nickname_checker.dart';
import 'profile.dart';
import 'profile_fields.dart';
import 'profile_repository.dart';

/// 프로필 수정.
class ProfileEditPage extends ConsumerWidget {
  const ProfileEditPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // 로그인이 만료되면 저장할 수 없다. 내 정보의 가입 안내로 돌아간다.
    ref.listen(sessionStatusProvider, (_, status) {
      if (status != SessionStatus.member) context.go(AppRoutes.me);
    });
    return switch (ref.watch(myProfileProvider)) {
      AsyncValue(:final value?) => _EditForm(before: value),
      AsyncError(:final error) => PageLayout(
        title: '프로필 수정',
        children: [
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(myProfileProvider),
          ),
        ],
      ),
      _ => const PageLayout(
        title: '프로필 수정',
        children: [
          Center(child: CircularProgressIndicator(semanticsLabel: '불러오는 중')),
        ],
      ),
    };
  }
}

class _EditForm extends ConsumerStatefulWidget {
  const _EditForm({required this.before});

  final Profile before;

  @override
  ConsumerState<_EditForm> createState() => _EditFormState();
}

class _EditFormState extends ConsumerState<_EditForm> {
  late final Profile _before = widget.before;
  late final _nickname = TextEditingController(text: _before.nickname);
  late final _introduction = TextEditingController(text: _before.introduction);
  late final _career = _PeriodController(_before.careerMonths);
  late final _lesson = _PeriodController(_before.lessonMonths);
  late final _checker = NicknameChecker(
    ref.read(profileRepositoryProvider).checkNickname,
    original: _before.nickname,
  );
  late Gender _gender = _before.gender;
  late Grade _grade = _before.grade;
  late Set<String> _areas = {for (final area in _before.areas) area.code};
  bool _loading = false;
  String? _error;
  String? _introductionError;

  /// 선택 정보 저장에 동의한다고 표시했는지. 서버에 기록이 있으면 묻지 않는다.
  bool _consented = false;

  @override
  void dispose() {
    _nickname.dispose();
    _introduction.dispose();
    _career.dispose();
    _lesson.dispose();
    _checker.dispose();
    super.dispose();
  }

  Map<String, dynamic> get _changes {
    final introduction = _introduction.text.trim();
    return ProfileInput(
      nickname: _nickname.text,
      gender: _gender,
      grade: _grade,
      areaCodes: _areas,
      // 잘못 적은 기간도 바뀐 것으로 봐야 저장을 눌러 이유를 볼 수 있다.
      careerMonths: _career.value.error == null ? _career.value.months : -1,
      lessonMonths: _lesson.value.error == null ? _lesson.value.months : -1,
      introduction: introduction.isEmpty ? null : introduction,
    ).changesFrom(_before);
  }

  void _changed() => setState(() {
    _error = null;
    _introductionError = null;
  });

  Future<void> _save() async {
    if (_career.value.error != null || _lesson.value.error != null) {
      setState(() => _error = '구력과 레슨 기간을 확인해 주세요');
      return;
    }
    final changes = _changes;
    final needsConsent =
        !_before.optionalInfoConsented && writesOptionalInfo(changes);
    if (needsConsent && !_consented) {
      setState(() => _error = '선택 정보를 저장하려면 동의해 주세요');
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      if (!await _checker.validate(_nickname.text)) {
        if (mounted) setState(() => _error = '닉네임을 확인해 주세요');
        return;
      }
      await ref.read(myProfileProvider.notifier).change({
        ...changes,
        if (needsConsent)
          'optionalInfoConsent': {'version': AppConfig.optionalInfoVersion},
      });
      if (!mounted) return;
      showAppToast(context, '프로필을 저장했어요');
      context.pop();
    } on Object catch (error) {
      if (mounted) _showError(error);
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  void _showError(Object error) {
    if (error is ApiException) {
      final nickname = error.code == 'NICKNAME_DUPLICATED'
          ? error.message
          : error.fields['nickname'];
      if (nickname != null) _checker.reject(nickname);
      _introductionError = error.fields['introduction'];
    }
    setState(() => _error = errorMessage(error));
  }

  Future<void> _close() async {
    if (_loading) return;
    if (_changes.isNotEmpty) {
      final leave = await showConfirmSheet(
        context,
        title: '저장하지 않고 나갈까요?',
        message: '고친 내용이 사라져요.',
        confirmLabel: '나가기',
      );
      if (!leave || !mounted) return;
    }
    context.pop();
  }

  Future<void> _pickGrade() async {
    final grade = await showAppBottomSheet<Grade>(
      context,
      title: '급수를 골라 주세요',
      builder: (context) => GradePicker(
        selected: _grade,
        onSelected: (grade) => Navigator.pop(context, grade),
      ),
    );
    if (grade == null || !mounted) return;
    _grade = grade;
    _changed();
  }

  Future<void> _pickAreas() async {
    var draft = _areas;
    final areas = await showAppBottomSheet<Set<String>>(
      context,
      title: '주로 어디서 치나요?',
      builder: (context) => StatefulBuilder(
        builder: (context, setSheetState) => AreaPicker(
          selected: draft,
          onChanged: (areas) => setSheetState(() => draft = areas),
        ),
      ),
      footerBuilder: (context) => AppButton(
        label: '고르기',
        onPressed: () => Navigator.pop(context, draft),
      ),
    );
    if (areas == null || !mounted) return;
    if (areas.isEmpty) {
      setState(() => _error = '동네를 한 곳 이상 골라 주세요');
      return;
    }
    _areas = areas;
    _changed();
  }

  String get _areaLabels {
    final known = {
      for (final area in _before.areas) area.code: area.label,
      for (final area in ref.watch(areasProvider).value ?? const <Area>[])
        area.code: area.label,
    };
    return _areas.map((code) => known[code] ?? code).join(', ');
  }

  @override
  Widget build(BuildContext context) {
    final changed = _changes.isNotEmpty;
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _close();
      },
      child: PageLayout(
        title: '프로필 수정',
        onBack: _close,
        error: _error,
        footer: AppButton(
          label: '저장하기',
          loading: _loading,
          disabledReason: '바뀐 내용이 없어요',
          onPressed: changed ? _save : null,
        ),
        children: [
          ListenableBuilder(
            listenable: _nickname,
            builder: (context, _) =>
                NicknameField(controller: _nickname, checker: _checker),
          ),
          const SizedBox(height: AppSpace.xl),
          _PickRow(
            label: '급수 (자가 신고)',
            value: _grade.label,
            leading: ExcludeSemantics(child: GradeBadge(_grade)),
            onTap: _pickGrade,
          ),
          const SizedBox(height: AppSpace.xl),
          _PickRow(label: '선호 동네', value: _areaLabels, onTap: _pickAreas),
          const SizedBox(height: AppSpace.xl),
          GenderPicker(
            selected: _gender,
            onSelected: (gender) {
              _gender = gender;
              _changed();
            },
          ),
          const Divider(color: AppColors.divider, height: AppSpace.xxxl),
          _OptionalNotice(
            consented: _consented,
            onChanged: _before.optionalInfoConsented
                ? null
                : (consented) {
                    _consented = consented;
                    _changed();
                  },
          ),
          const SizedBox(height: AppSpace.lg),
          _PeriodField(label: '구력', controller: _career, onChanged: _changed),
          const SizedBox(height: AppSpace.xl),
          _PeriodField(
            label: '레슨 기간',
            helper: '받은 적이 없으면 0으로 적어 주세요',
            controller: _lesson,
            onChanged: _changed,
          ),
          const SizedBox(height: AppSpace.xl),
          AppTextField(
            label: '소개',
            controller: _introduction,
            maxLength: maxIntroductionLength,
            maxLines: 4,
            error: _introductionError,
            onChanged: (_) => _changed(),
          ),
        ],
      ),
    );
  }

  @override
  void initState() {
    super.initState();
    _nickname.addListener(_changed);
  }
}

/// 선택 정보의 목적, 항목, 보관 기간을 알리고 동의를 받는다
/// (`docs/product/legal/README.md`의 L3, L10).
class _OptionalNotice extends StatelessWidget {
  const _OptionalNotice({required this.consented, required this.onChanged});

  final bool consented;

  /// 서버에 동의 기록이 있으면 `null`이다. 이때는 안내만 보여준다.
  final ValueChanged<bool>? onChanged;

  @override
  Widget build(BuildContext context) {
    final onChanged = this.onChanged;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const Text('선택 정보', style: AppText.section),
        const SizedBox(height: AppSpace.xs),
        Text(
          '구력, 레슨 기간, 소개는 상대가 함께 칠 사람을 알아보는 데 써요. '
          '탈퇴할 때까지 보관하고, 언제든 고치거나 지울 수 있어요. '
          '적지 않아도 서비스를 이용할 수 있어요.',
          style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
        ),
        if (onChanged != null)
          MergeSemantics(
            child: InkWell(
              onTap: () => onChanged(!consented),
              child: Row(
                children: [
                  Checkbox(
                    value: consented,
                    activeColor: AppColors.brandStrong,
                    onChanged: (value) => onChanged(value ?? false),
                  ),
                  const Expanded(
                    child: Text('선택 정보를 저장하는 데 동의해요', style: AppText.body),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}

class _PickRow extends StatelessWidget {
  const _PickRow({
    required this.label,
    required this.value,
    required this.onTap,
    this.leading,
  });

  final String label;
  final String value;
  final VoidCallback onTap;
  final Widget? leading;

  @override
  Widget build(BuildContext context) {
    final radius = BorderRadius.circular(AppRadius.md);
    return MergeSemantics(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Text(label, style: AppText.section),
          const SizedBox(height: AppSpace.sm),
          Semantics(
            button: true,
            child: Material(
              color: AppColors.background,
              shape: RoundedRectangleBorder(
                borderRadius: radius,
                side: const BorderSide(color: AppColors.control),
              ),
              child: InkWell(
                onTap: onTap,
                borderRadius: radius,
                child: Padding(
                  padding: const EdgeInsets.all(AppSpace.md),
                  child: Row(
                    children: [
                      if (leading != null) ...[
                        leading!,
                        const SizedBox(width: AppSpace.md),
                      ],
                      Expanded(child: Text(value, style: AppText.body)),
                      Text(
                        '바꾸기',
                        style: AppText.bodySmall.copyWith(
                          color: AppColors.brandStrong,
                        ),
                      ),
                    ],
                  ),
                ),
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _PeriodController {
  _PeriodController(int? months)
    : years = TextEditingController(
        text: months == null ? '' : '${months ~/ 12}',
      ),
      months = TextEditingController(
        text: months == null ? '' : '${months % 12}',
      );

  final TextEditingController years;
  final TextEditingController months;

  ({int? months, String? error}) get value =>
      parsePeriod(years.text, months.text);

  void dispose() {
    years.dispose();
    months.dispose();
  }
}

class _PeriodField extends StatelessWidget {
  const _PeriodField({
    required this.label,
    required this.controller,
    required this.onChanged,
    this.helper,
  });

  final String label;
  final String? helper;
  final _PeriodController controller;
  final VoidCallback onChanged;

  @override
  Widget build(BuildContext context) {
    final error = controller.value.error;
    Widget field(String unit, TextEditingController controller) => Expanded(
      child: AppTextField(
        label: '$label ($unit)',
        controller: controller,
        suffix: unit,
        keyboardType: TextInputType.number,
        inputFormatters: [
          FilteringTextInputFormatter.digitsOnly,
          LengthLimitingTextInputFormatter(2),
        ],
        onChanged: (_) => onChanged(),
      ),
    );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          crossAxisAlignment: CrossAxisAlignment.end,
          children: [
            field('년', controller.years),
            const SizedBox(width: AppSpace.sm),
            field('개월', controller.months),
          ],
        ),
        if (error != null || helper != null)
          const SizedBox(height: AppSpace.xs),
        if (error != null)
          ErrorText(error)
        else if (helper case final helper?)
          Text(
            helper,
            style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
          ),
      ],
    );
  }
}
