import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';
import 'package:url_launcher/url_launcher.dart';

import '../../app/routes.dart';
import '../../components/app_bottom_sheet.dart';
import '../../components/app_button.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../../core/app_config.dart';
import 'auth_repository.dart';

enum _Term {
  age('만 14세 이상이에요'),
  service('이용약관에 동의해요');

  const _Term(this.label);

  final String label;
}

/// 약관 동의(A04).
class TermsPage extends ConsumerStatefulWidget {
  const TermsPage({required this.from, super.key});

  final String from;

  @override
  ConsumerState<TermsPage> createState() => _TermsPageState();
}

class _TermsPageState extends ConsumerState<TermsPage> {
  final _agreed = <_Term>{};
  bool _loading = false;
  String? _error;

  bool get _allAgreed => _agreed.length == _Term.values.length;

  Future<void> _submit() async {
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      await ref.read(authRepositoryProvider).signUp();
      if (!mounted) return;
      context.pushReplacement(
        AppRoutes.withFrom(AppRoutes.profileSetup, widget.from),
      );
    } on ApiException catch (error) {
      if (!mounted) return;
      if (error.code == 'SIGNUP_TOKEN_INVALID' ||
          error.code == 'ALREADY_SIGNED_UP') {
        setState(() => _loading = false);
        await showNoticeSheet(
          context,
          title: '다시 로그인해 주세요',
          message: error.message,
          buttonLabel: '로그인으로 돌아가기',
        );
        if (!mounted) return;
        context.pushReplacement(
          AppRoutes.withFrom(AppRoutes.login, widget.from),
        );
        return;
      }
      setState(() => _error = error.message);
    } on Object catch (error) {
      if (mounted) setState(() => _error = errorMessage(error));
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    return PageLayout(
      title: '약관 동의',
      error: _error,
      footer: AppButton(
        label: '다음',
        loading: _loading,
        disabledReason: '모두 확인하면 다음으로 갈 수 있어요',
        onPressed: _allAgreed ? _submit : null,
      ),
      children: [
        const Text('시작하기 전에\n확인해 주세요', style: AppText.display),
        const SizedBox(height: AppSpace.xl),
        _CheckRow(
          label: '모두 확인했어요',
          checked: _allAgreed,
          style: AppText.section,
          onChanged: (checked) => setState(() {
            _agreed.clear();
            if (checked) _agreed.addAll(_Term.values);
          }),
        ),
        const Divider(color: AppColors.divider, height: AppSpace.xl),
        for (final term in _Term.values)
          _CheckRow(
            label: term.label,
            checked: _agreed.contains(term),
            onChanged: (checked) => setState(
              () => checked ? _agreed.add(term) : _agreed.remove(term),
            ),
            trailing: term == _Term.service
                ? const _DocumentLink(
                    label: '보기',
                    title: '이용약관',
                    url: AppConfig.termsUrl,
                  )
                : null,
          ),
        const SizedBox(height: AppSpace.lg),
        Text(
          '개인정보를 어떻게 다루는지는 개인정보 처리방침에서 볼 수 있어요.',
          style: AppText.bodySmall.copyWith(color: AppColors.textSecondary),
        ),
        const Align(
          alignment: Alignment.centerLeft,
          child: _DocumentLink(
            label: '개인정보 처리방침 보기',
            title: '개인정보 처리방침',
            url: AppConfig.privacyUrl,
          ),
        ),
      ],
    );
  }
}

/// 웹에 있는 문서를 연다. 주소가 아직 없으면 준비 중이라고 알린다.
class _DocumentLink extends StatelessWidget {
  const _DocumentLink({
    required this.label,
    required this.title,
    required this.url,
  });

  final String label;
  final String title;
  final String url;

  Future<void> _open(BuildContext context) async {
    var opened = false;
    if (url.isNotEmpty) {
      try {
        opened = await launchUrl(Uri.parse(url));
      } on Object {
        opened = false;
      }
    }
    if (opened || !context.mounted) return;
    await showNoticeSheet(
      context,
      title: title,
      message: url.isEmpty ? '문서를 준비 중이에요' : '문서를 열지 못했어요. 다시 시도해 주세요',
    );
  }

  @override
  Widget build(BuildContext context) => TextButton(
    style: TextButton.styleFrom(
      minimumSize: const Size.square(AppSize.touch),
      padding: EdgeInsets.zero,
      foregroundColor: AppColors.brandStrong,
      textStyle: AppText.bodySmall,
    ),
    onPressed: () => _open(context),
    child: Text(label, semanticsLabel: '$title 보기'),
  );
}

class _CheckRow extends StatelessWidget {
  const _CheckRow({
    required this.label,
    required this.checked,
    required this.onChanged,
    this.style = AppText.body,
    this.trailing,
  });

  final String label;
  final bool checked;
  final ValueChanged<bool> onChanged;
  final TextStyle style;
  final Widget? trailing;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        Expanded(
          child: MergeSemantics(
            child: InkWell(
              onTap: () => onChanged(!checked),
              child: Row(
                children: [
                  Checkbox(
                    value: checked,
                    activeColor: AppColors.brandStrong,
                    onChanged: (value) => onChanged(value ?? false),
                  ),
                  Expanded(child: Text(label, style: style)),
                ],
              ),
            ),
          ),
        ),
        ?trailing,
      ],
    );
  }
}
