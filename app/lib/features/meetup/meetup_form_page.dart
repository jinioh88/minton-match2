import 'dart:convert';

import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/app_chip.dart';
import '../../components/app_pick_field.dart';
import '../../components/app_stepper.dart';
import '../../components/app_text_field.dart';
import '../../components/app_toast.dart';
import '../../components/area_chips.dart';
import '../../components/grade_badge.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/auth/session.dart';
import '../../core/korea_time.dart';
import '../../core/reference/reference_data.dart';
import '../auth/member_gate.dart';
import '../profile/profile.dart';
import '../profile/profile_repository.dart';
import '../push/push_guide_page.dart';
import '../push/push_registration.dart';
import 'meetup.dart';
import 'meetup_action.dart';
import 'meetup_calendar.dart';
import 'meetup_card.dart';
import 'meetup_draft.dart';
import 'meetup_edit_page.dart';
import 'meetup_repository.dart';
import 'slot_editor.dart';

/// 모임 열기를 시작한다. 회원이 아니면 바로 가입으로 보내고, 마치면 이 화면으로 온다.
void openMeetupForm(BuildContext context, WidgetRef ref) {
  switch (ref.read(sessionStatusProvider)) {
    case SessionStatus.member:
      context.go(AppRoutes.meetupNew);
    case SessionStatus.guest:
      context.push(AppRoutes.withFrom(AppRoutes.login, AppRoutes.meetupNew));
    case SessionStatus.profileRequired:
      context.push(
        AppRoutes.withFrom(AppRoutes.profileSetup, AppRoutes.meetupNew),
      );
  }
}

/// 모임 열기(A08). 일시와 장소, 급수와 인원, 비용과 조건의 세 단계다.
class MeetupFormPage extends ConsumerWidget {
  const MeetupFormPage({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // 적는 중에 로그인이 풀리면 가입 안내로 바뀐다. 적던 내용은 남는다.
    if (ref.watch(sessionStatusProvider) != SessionStatus.member) {
      return const MemberGate(
        title: '모임 열기',
        from: AppRoutes.meetupNew,
        child: SizedBox(),
      );
    }
    return switch (ref.watch(myProfileProvider)) {
      AsyncValue(:final value?) => MeetupForm(
        me: value,
        draft: ref.read(meetupDraftProvider),
      ),
      AsyncError(:final error) => PageLayout(
        title: '모임 열기',
        children: [
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(myProfileProvider),
          ),
        ],
      ),
      _ => const PageLayout(title: '모임 열기', children: [AppLoading()]),
    };
  }
}

/// 모임 열기와 모집 글 수정이 함께 쓰는 입력 화면.
class MeetupForm extends ConsumerStatefulWidget {
  const MeetupForm({required this.me, required this.draft, super.key});

  final Profile me;

  /// 올린 글을 고치는 중이면 [MeetupDraft.original]이 있다.
  final MeetupDraft draft;

  @override
  ConsumerState<MeetupForm> createState() => _MeetupFormState();
}

class _MeetupFormState extends ConsumerState<MeetupForm> {
  static const _steps = 3;

  late final MeetupDraft _draft = widget.draft;
  late final MeetupOriginal? _original = _draft.original;
  late final _place = TextEditingController(text: _draft.place);
  late final _fee = TextEditingController(text: _draft.fee);
  late final _description = TextEditingController(text: _draft.description);
  final _scroll = ScrollController();
  bool _loading = false;
  String? _error;
  String? _placeError;
  String? _feeError;

  DateTime get _now => toKorea(ref.read(clockProvider)());
  Area? get _area => _draft.area ?? widget.me.areas.firstOrNull;

  @override
  void dispose() {
    _place.dispose();
    _fee.dispose();
    _description.dispose();
    _scroll.dispose();
    super.dispose();
  }

  void _change([VoidCallback? change]) => setState(() {
    change?.call();
    _error = null;
  });

  void _goTo(int step, {String? error}) {
    FocusScope.of(context).unfocus();
    setState(() {
      _draft.step = step;
      _error = error;
    });
    if (_scroll.hasClients) _scroll.jumpTo(0);
  }

  Future<void> _back() async {
    if (_loading) return;
    if (_draft.step > 0) {
      _goTo(_draft.step - 1);
      return;
    }
    if (_original != null) {
      if (_draft.changes.isNotEmpty) {
        final leave = await showConfirmSheet(
          context,
          title: '수정을 그만둘까요?',
          message: '바꾼 내용이 저장되지 않아요.',
          confirmLabel: '나가기',
        );
        if (!leave || !mounted) return;
      }
      _closeEdit();
      return;
    }
    if (!_draft.isEmpty) {
      final leave = await showConfirmSheet(
        context,
        title: '모임 열기를 그만둘까요?',
        message: '적은 내용이 사라져요.',
        confirmLabel: '나가기',
      );
      if (!leave || !mounted) return;
    }
    ref.invalidate(meetupDraftProvider);
    context.go(AppRoutes.find);
  }

  void _next() {
    switch (_draft.step) {
      case 0:
        final error = _draft.scheduleError(_now, _area);
        final placeError = _draft.placeError;
        if (error == null && placeError == null) {
          _goTo(1);
        } else {
          setState(() {
            _error = error ?? placeError;
            _placeError = placeError;
          });
        }
      case 1:
        final error = _draft.slotError(strict: true);
        if (error == null) {
          _goTo(2);
        } else {
          setState(() => _error = error);
        }
      default:
        if (_draft.feeError case final error?) {
          setState(() {
            _error = error;
            _feeError = error;
          });
        } else if (_original case final original?) {
          _save(original);
        } else {
          _submit();
        }
    }
  }

  Future<void> _submit() async {
    // 미리보기를 보는 동안 시작 시각이 지났을 수 있다.
    if (_draft.scheduleError(_now, _area) case final error?) {
      _goTo(0, error: error);
      return;
    }
    FocusScope.of(context).unfocus();
    setState(() {
      _loading = true;
      _error = null;
    });
    final body = _draft.toJson(_area!);
    try {
      final id = await ref.read(meetupRepositoryProvider).create(body);
      if (mounted) _finish(id, created: true);
    } on NetworkException catch (error) {
      // 서버는 받았는데 답만 놓쳤을 수 있다.
      _draft.unconfirmed = jsonEncode(body);
      if (mounted) setState(() => _error = error.message);
    } on ApiException catch (error) {
      if (!mounted) return;
      if (error.body['meetupId'] case final int id
          when error.code == 'MEETUP_DUPLICATED') {
        await _openExisting(
          id,
          sameContent: _draft.unconfirmed == jsonEncode(body),
        );
      } else {
        _showError(error);
      }
    } on Object catch (error) {
      if (mounted) setState(() => _error = errorMessage(error));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  /// 고치던 내용을 지우고 모임 관리로 돌아간다.
  void _closeEdit() {
    _draft.closed = true;
    // 답을 놓친 수정이 서버에는 저장됐을 수 있다.
    if (_draft.unconfirmed != null) refreshMeetup(ref, _original!.id);
    context.pop();
  }

  Future<void> _save(MeetupOriginal original) async {
    if (_draft.scheduleError(_now, _area) case final error?) {
      _goTo(0, error: error);
      return;
    }
    FocusScope.of(context).unfocus();
    final update = _draft.update;
    if (update.isEmpty) {
      setState(() => _error = '바꾼 내용이 없어요');
      return;
    }
    if (!await _confirmNotice(original, _draft.changes) || !mounted) return;
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await ref
          .read(meetupRepositoryProvider)
          .update(original.id, original.version, update);
      if (!mounted) return;
      refreshMeetup(ref, original.id);
      showAppToast(context, '모집 글을 수정했어요');
      _closeEdit();
    } on NetworkException catch (error) {
      _draft.unconfirmed = jsonEncode(update);
      if (mounted) setState(() => _error = error.message);
    } on ApiException catch (error) {
      if (error.status >= 500) _draft.unconfirmed = jsonEncode(update);
      if (mounted) await _showEditError(original, error);
    } on Object catch (error) {
      if (mounted) setState(() => _error = errorMessage(error));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  /// 일시나 장소가 바뀌면 신청자와 참가자에게 알림이 가므로 먼저 확인받는다.
  Future<bool> _confirmNotice(
    MeetupOriginal original,
    Map<String, dynamic> changes,
  ) async {
    final changed = [
      if (changes.containsKey('startAt') || changes.containsKey('endAt')) '일시',
      if (changes.containsKey('areaCode') || changes.containsKey('placeName'))
        '장소',
    ].join('와 ');
    final people = [
      if (original.applicants > 0) '기다리는 신청자 ${original.applicants}명',
      if (original.participants > 0) '참가자 ${original.participants}명',
    ].join('과 ');
    if (changed.isEmpty || people.isEmpty) return true;
    return showConfirmSheet(
      context,
      title: '$changed를 바꿀까요?',
      message:
          '$people에게 알려요. 바뀌기 전에 신청한 사람은 '
          '참가를 취소해도 늦은 취소로 기록되지 않아요',
      confirmLabel: '수정하기',
      confirmKind: AppButtonKind.primary,
    );
  }

  Future<void> _showEditError(
    MeetupOriginal original,
    ApiException error,
  ) async {
    switch (error.code) {
      case 'MEETUP_VERSION_MISMATCH':
        setState(() => _loading = false);
        await showNoticeSheet(
          context,
          title: '그사이 글이 바뀌었어요',
          message: '지금 글을 다시 불러올게요. 고치던 내용은 저장되지 않아요',
        );
        if (!mounted) return;
        refreshMeetup(ref, original.id);
        final edit = ref.read(meetupEditProvider.notifier);
        if (error.body['meetup'] case final Map<String, dynamic> latest) {
          edit.start(
            MeetupDetail.fromJson(latest),
            memberId: original.memberId,
          );
        } else {
          ref.invalidate(meetupEditSourceProvider(original.id));
          edit.clear();
        }
      case 'MEETUP_ALREADY_STARTED' ||
          'MEETUP_CANCELED' ||
          'MEETUP_NOT_FOUND' ||
          'NOT_HOST':
        setState(() => _loading = false);
        await showNoticeSheet(
          context,
          title: '수정하지 못했어요',
          message: error.message,
        );
        if (!mounted) return;
        refreshMeetup(ref, original.id);
        _closeEdit();
      case 'MEETUP_DUPLICATED':
        _goTo(0, error: '같은 시각, 같은 장소에 연 모임이 이미 있어요');
      case 'SLOT_IN_USE' || 'SLOT_CAPACITY_BELOW_TAKEN':
        _goTo(1, error: error.message);
      default:
        _showError(error);
    }
  }

  /// 같은 시각과 장소에 이미 올린 글이 있다. 앞서 보낸 것이 올라가 있던 것이면 바로 연다.
  Future<void> _openExisting(int id, {required bool sameContent}) async {
    if (!sameContent) {
      setState(() => _loading = false);
      final confirmed = await showNoticeSheet(
        context,
        title: '이미 연 모임이 있어요',
        message:
            '같은 시각, 같은 장소에 연 모임이 이미 있어요. '
            '그 모임을 보여 드릴게요. 지금 적은 내용은 저장되지 않아요.',
        buttonLabel: '모임 보기',
      );
      if (!confirmed || !mounted) return;
    }
    _finish(id, created: sameContent);
  }

  void _finish(int id, {required bool created}) {
    ref
      ..invalidate(meetupDraftProvider)
      ..invalidate(meetupListProvider);
    if (created) showAppToast(context, '모임을 열었어요');
    final router = GoRouter.of(context);
    final guide = created && ref.read(pushProvider.notifier).takeGuide();
    context.go(AppRoutes.meetup(id));
    if (!guide) return;
    // 상세로 옮긴 뒤에 얹어야 뒤로 갔을 때 상세가 나온다.
    WidgetsBinding.instance.addPostFrameCallback(
      (_) => router.push(PushGuideReason.hosted.route),
    );
  }

  /// 고칠 항목이 있는 단계로 돌아가 이유를 보여준다. 적은 내용은 그대로 둔다.
  void _showError(ApiException error) {
    final field = error.fields.entries.firstOrNull;
    final message = field?.value ?? error.message;
    bool about(List<String> names) =>
        field != null && names.any((name) => field.key.startsWith(name));

    if (error.fields['placeName'] case final placeError?) {
      _placeError = placeError;
    }
    if (error.fields['feeWon'] case final feeError?) _feeError = feeError;

    if (about(['type', 'startAt', 'endAt', 'areaCode', 'placeName']) ||
        const {
          'AREA_NOT_FOUND',
          'MEETUP_DATE_OUT_OF_RANGE',
          'MEETUP_DURATION_INVALID',
          'MEETUP_TIME_UNIT_INVALID',
        }.contains(error.code)) {
      _goTo(0, error: message);
    } else if (about(['slots', 'reservedMembers']) ||
        error.code.startsWith('SLOT_RANGE_')) {
      _goTo(1, error: message);
    } else {
      setState(() => _error = message);
    }
  }

  @override
  Widget build(BuildContext context) {
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (didPop, _) {
        if (!didPop) _back();
      },
      child: PageLayout(
        title: _original == null ? '모임 열기' : '모집 글 수정',
        onBack: _back,
        scrollController: _scroll,
        error: _error,
        footer: AppButton(
          label: _draft.step < _steps - 1
              ? '다음'
              : _original == null
              ? '모집 시작하기'
              : '수정하기',
          loading: _loading,
          onPressed: _next,
        ),
        children: [
          StepProgress(step: _draft.step, count: _steps),
          const SizedBox(height: AppSpace.xl),
          ...switch (_draft.step) {
            0 => _schedule(),
            1 => _people(),
            _ => _conditions(),
          },
        ],
      ),
    );
  }

  // 1단계: 언제, 어디서

  List<Widget> _schedule() {
    final day = _draft.day;
    return [
      if (_original?.detail.meetup.status == MeetupStatus.closed) ...[
        const _Help('모집을 마감한 글이에요. 고쳐도 다시 모집하지는 않아요'),
        const SizedBox(height: AppSpace.lg),
      ],
      const Text('언제, 어디서 치나요?', style: AppText.display),
      const SizedBox(height: AppSpace.lg),
      _Chips(
        children: [
          for (final type in MeetupType.values)
            AppChip(
              label: type.label,
              selected: _draft.type == type,
              onTap: () => _change(() => _draft.type = type),
            ),
        ],
      ),
      const SizedBox(height: AppSpace.sm),
      _Help(_draft.type.description),
      const SizedBox(height: AppSpace.xl),
      AppPickField(
        label: '날짜',
        value: day == null
            ? null
            : '${day.month}월 ${day.day}일 (${weekdayLabel(day)})',
        hint: '날짜를 골라 주세요',
        onTap: _pickDay,
      ),
      const SizedBox(height: AppSpace.xl),
      Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Expanded(
            child: AppPickField(
              label: '시작',
              value: _draft.start == null ? null : minuteLabel(_draft.start!),
              hint: '고르기',
              onTap: _pickStart,
            ),
          ),
          const SizedBox(width: AppSpace.sm),
          Expanded(
            child: AppPickField(
              label: '종료',
              value: _draft.end == null ? null : minuteLabel(_draft.end!),
              hint: '고르기',
              onTap: _pickEnd,
            ),
          ),
        ],
      ),
      const SizedBox(height: AppSpace.xl),
      AppPickField(
        label: '지역',
        value: _area?.label,
        hint: '동네를 골라 주세요',
        onTap: _pickArea,
      ),
      const SizedBox(height: AppSpace.xl),
      AppTextField(
        label: '체육관과 코트',
        controller: _place,
        maxLength: maxPlaceLength,
        hint: '예: 한빛체육관 2번 코트',
        error: _placeError,
        onChanged: (text) => _change(() {
          _draft.place = text;
          _placeError = null;
        }),
      ),
    ];
  }

  Future<void> _pickDay() async {
    final now = _now;
    final day = await showAppBottomSheet<DateTime>(
      context,
      title: '날짜 선택',
      builder: (context) => Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          MeetupCalendar(
            today: dayOf(now),
            selected: _draft.day,
            onSelected: (day) => Navigator.pop(context, day),
          ),
          const SizedBox(height: AppSpace.md),
          const _Help('오늘부터 $maxMeetupDays일 뒤까지 고를 수 있어요.'),
        ],
      ),
    );
    if (day != null && mounted) _change(() => _draft.pickDay(day, _now));
  }

  Future<void> _pickStart() async {
    final options = _draft.startOptions(_now);
    if (options.isEmpty) {
      setState(() => _error = '오늘은 남은 시각이 없어요. 다른 날을 골라 주세요');
      return;
    }
    final minute = await showOptionSheet<int>(
      context,
      title: '시작 시각',
      options: options,
      selected: _draft.start,
      scrollTo: 9 * 60,
      labelOf: minuteLabel,
    );
    if (minute != null && mounted) _change(() => _draft.pickStart(minute));
  }

  Future<void> _pickEnd() async {
    if (_draft.start == null) {
      setState(() => _error = '시작 시각을 먼저 골라 주세요');
      return;
    }
    final minute = await showOptionSheet<int>(
      context,
      title: '종료 시각',
      options: _draft.endOptions,
      selected: _draft.end,
      labelOf: minuteLabel,
    );
    if (minute != null && mounted) _change(() => _draft.end = minute);
  }

  Future<void> _pickArea() async {
    final area = await showAppBottomSheet<Area>(
      context,
      title: '어느 동네에서 치나요?',
      builder: (context) => AreaChips(
        selected: {?_area?.code},
        onTap: (area) => Navigator.pop(context, area),
      ),
    );
    if (area != null && mounted) _change(() => _draft.area = area);
  }

  // 2단계: 급수와 인원

  List<Widget> _people() {
    final slotError = _draft.slotError();
    return [
      const Text('어떤 급수가\n몇 명 필요한가요?', style: AppText.display),
      const SizedBox(height: AppSpace.sm),
      const _Help('급수별로 자리를 나누면 비슷한 실력끼리 재미있게 칠 수 있어요.'),
      for (final (index, slot) in _draft.slots.indexed)
        SlotEditor(
          key: ObjectKey(slot),
          index: index,
          slot: slot,
          onChanged: _change,
          onRemove: _draft.slots.length == 1
              ? null
              : () => _change(() => _draft.slots.remove(slot)),
        ),
      // 버튼을 누르기 전에도 바로 알린다.
      if (slotError != null) ...[
        const SizedBox(height: AppSpace.sm),
        ErrorText(slotError),
      ],
      const SizedBox(height: AppSpace.md),
      if (_draft.slots.length < maxSlots)
        AppButton(
          label: '급수 구간 추가',
          kind: AppButtonKind.secondary,
          onPressed: () => _change(() => _draft.slots.add(SlotDraft())),
        ),
      const SizedBox(height: AppSpace.xxl),
      const Text('이미 함께하기로 한 사람', style: AppText.section),
      const SizedBox(height: AppSpace.xs),
      _Help('나(${widget.me.grade.label})는 자동으로 포함돼요. 자리 수에는 들어가지 않아요.'),
      for (final grade in Grade.values.reversed)
        Padding(
          padding: const EdgeInsets.only(top: AppSpace.sm),
          child: Row(
            children: [
              ExcludeSemantics(child: GradeBadge(grade)),
              const SizedBox(width: AppSpace.md),
              Expanded(
                child: ExcludeSemantics(
                  child: Text(grade.label, style: AppText.body),
                ),
              ),
              AppStepper(
                label: '${grade.label} 급수',
                value: _draft.reserved[grade] ?? 0,
                min: 0,
                max: maxReserved,
                onChanged: (count) =>
                    _change(() => _draft.reserved[grade] = count),
              ),
            ],
          ),
        ),
    ];
  }

  // 3단계: 비용과 조건

  List<Widget> _conditions() => [
    const Text('마지막으로 확인해요', style: AppText.display),
    const SizedBox(height: AppSpace.lg),
    Row(
      crossAxisAlignment: CrossAxisAlignment.end,
      children: [
        Expanded(
          child: AppTextField(
            label: '1인 참가비',
            controller: _fee,
            suffix: '원',
            enabled: !_draft.free,
            keyboardType: TextInputType.number,
            inputFormatters: [
              FilteringTextInputFormatter.digitsOnly,
              LengthLimitingTextInputFormatter(7),
            ],
            onChanged: (text) => _change(() {
              _draft.fee = text;
              _feeError = null;
            }),
          ),
        ),
        const SizedBox(width: AppSpace.sm),
        AppChip(
          label: '무료',
          selected: _draft.free,
          onTap: () => _change(() {
            _draft.free = !_draft.free;
            _draft.fee = '';
            _fee.clear();
            _feeError = null;
          }),
        ),
      ],
    ),
    const SizedBox(height: AppSpace.xs),
    if (_feeError case final error?)
      ErrorText(error)
    else if (!_draft.free)
      const _Help("비워 두면 '참가비 미입력'으로 보여요"),
    const SizedBox(height: AppSpace.xl),
    const Text('성별 조건', style: AppText.section),
    const SizedBox(height: AppSpace.sm),
    _Chips(
      children: [
        for (final gender in GenderCondition.values)
          AppChip(
            label: gender.label,
            selected: _draft.gender == gender,
            onTap: () => _change(() => _draft.gender = gender),
          ),
      ],
    ),
    const SizedBox(height: AppSpace.xl),
    const Text('경기 종류 (선택)', style: AppText.section),
    const SizedBox(height: AppSpace.sm),
    _Chips(
      children: [
        for (final type in MatchType.values)
          AppChip(
            label: type.label,
            selected: _draft.matchTypes.contains(type),
            onTap: () => _change(() {
              if (!_draft.matchTypes.remove(type)) _draft.matchTypes.add(type);
            }),
          ),
      ],
    ),
    const SizedBox(height: AppSpace.xl),
    AppTextField(
      label: '한마디 (선택)',
      controller: _description,
      maxLength: maxDescriptionLength,
      maxLines: 4,
      hint: '준비물, 주차, 분위기를 알려 주세요',
      helper: '누구나 볼 수 있고 검색에도 나와요. 연락처는 적지 마세요',
      onChanged: (text) => _change(() => _draft.description = text),
    ),
    const SizedBox(height: AppSpace.xl),
    const Text('이렇게 보여요', style: AppText.section),
    const SizedBox(height: AppSpace.sm),
    MeetupCard(
      meetup: _draft.preview(area: _area!, myGrade: widget.me.grade),
    ),
  ];
}

class _Chips extends StatelessWidget {
  const _Chips({required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) =>
      Wrap(spacing: AppSpace.sm, runSpacing: AppSpace.sm, children: children);
}

class _Help extends StatelessWidget {
  const _Help(this.text);

  final String text;

  @override
  Widget build(BuildContext context) => Text(
    text,
    style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
  );
}
