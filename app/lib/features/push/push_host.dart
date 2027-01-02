import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../../components/app_notice_banner.dart';
import '../../core/auth/session.dart';
import '../../core/push/push_service.dart';
import 'push_opener.dart';
import 'push_registration.dart';

/// 앱 전체를 감싸 알림을 받는다. 쓰는 중에 온 알림은 화면 위쪽에 배너로 보여준다.
class PushHost extends ConsumerStatefulWidget {
  const PushHost({required this.child, super.key});

  final Widget child;

  @override
  ConsumerState<PushHost> createState() => _PushHostState();
}

class _PushHostState extends ConsumerState<PushHost> {
  static const _bannerTime = Duration(seconds: 8);

  late final AppLifecycleListener _lifecycle;
  late final List<StreamSubscription<PushMessage>> _subscriptions;
  PushMessage? _banner;
  Timer? _timer;

  PushOpener get _opener => ref.read(pushOpenerProvider);

  @override
  void initState() {
    super.initState();
    final service = ref.read(pushServiceProvider);
    // 기기 설정에서 켜거나 끄고 돌아왔을 수 있다.
    _lifecycle = AppLifecycleListener(
      onResume: () => ref.read(pushProvider.notifier).sync(),
    );
    _subscriptions = [
      service.received.listen(_receive),
      service.opened.listen(_opener.open),
    ];
    // 첫 화면이 나온 뒤에 연다.
    WidgetsBinding.instance.addPostFrameCallback((_) async {
      final message = await service.initialMessage();
      if (message != null && mounted) await _opener.open(message, cold: true);
    });
  }

  @override
  void dispose() {
    _timer?.cancel();
    _lifecycle.dispose();
    for (final subscription in _subscriptions) {
      subscription.cancel();
    }
    super.dispose();
  }

  Future<void> _receive(PushMessage message) async {
    if (!await _opener.isMine(message) || !mounted) return;
    _opener.refresh(message);
    setState(() => _banner = message);
    _startTimer();
  }

  void _startTimer() {
    _timer?.cancel();
    _timer = Timer(_bannerTime, () {
      // 화면 낭독기를 쓰면 닫을 때까지 남긴다.
      if (!MediaQuery.accessibleNavigationOf(context)) _close();
    });
  }

  void _close() {
    _timer?.cancel();
    setState(() => _banner = null);
  }

  @override
  Widget build(BuildContext context) {
    ref
      ..watch(pushProvider)
      // 앞사람에게 온 알림을 다음 사람에게 보여주지 않는다.
      ..listen(logoutCountProvider, (_, _) => _close());
    final banner = _banner;
    return Stack(
      fit: StackFit.expand,
      children: [
        widget.child,
        if (banner != null)
          Positioned(
            top: 0,
            left: 0,
            right: 0,
            child: SafeArea(
              bottom: false,
              child: Padding(
                padding: const EdgeInsets.all(AppSpace.sm),
                child: ConstrainedBox(
                  constraints: BoxConstraints(
                    maxHeight: MediaQuery.sizeOf(context).height / 2,
                  ),
                  child: AppNoticeBanner(
                    // 새 알림으로 바뀌면 낭독기가 다시 읽는다.
                    key: ObjectKey(banner),
                    title: banner.title,
                    body: banner.body,
                    onClose: _close,
                    onOpen: () {
                      _close();
                      _opener.open(banner);
                    },
                  ),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
