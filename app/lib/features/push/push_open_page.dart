import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../../app/routes.dart';
import '../../components/page_layout.dart';
import '../../core/api/api_exception.dart';
import '../auth/member_gate.dart';
import '../profile/profile_repository.dart';
import 'push_opener.dart';

/// 알림을 받은 회원이 맞는지 확인하고 화면을 연다. 로그인을 마친 뒤에도 여기를 거친다.
class PushOpenPage extends StatelessWidget {
  const PushOpenPage({required this.member, required this.to, super.key});

  final int? member;
  final String to;

  @override
  Widget build(BuildContext context) => MemberGate(
    title: '알림',
    from: AppRoutes.pushOpen(member: member, to: to),
    child: _Check(member: member, to: to),
  );
}

class _Check extends ConsumerStatefulWidget {
  const _Check({required this.member, required this.to});

  final int? member;
  final String to;

  @override
  ConsumerState<_Check> createState() => _CheckState();
}

class _CheckState extends ConsumerState<_Check> {
  bool _done = false;

  @override
  void initState() {
    super.initState();
    _checkLater();
  }

  /// 그리는 중에는 화면을 옮길 수 없어 다음 순간에 확인한다.
  void _checkLater() =>
      WidgetsBinding.instance.addPostFrameCallback((_) => _check());

  Future<void> _check() async {
    final profile = ref.read(myProfileProvider);
    final me = profile.value;
    if (!mounted || _done || me == null || profile.isLoading) return;
    _done = true;
    final opener = ref.read(pushOpenerProvider);
    if (me.memberId == widget.member) {
      context.pushReplacement(widget.to);
      return;
    }
    context.pop();
    await opener.showOtherAccount();
  }

  @override
  Widget build(BuildContext context) {
    ref.listen(myProfileProvider, (_, _) => _checkLater());
    final profile = ref.watch(myProfileProvider);
    final error = profile.isLoading ? null : profile.error;
    return PageLayout(
      title: '알림',
      children: [
        if (error == null)
          const AppLoading()
        else
          LoadError(
            message: errorMessage(error),
            onRetry: () => ref.invalidate(myProfileProvider),
          ),
      ],
    );
  }
}
