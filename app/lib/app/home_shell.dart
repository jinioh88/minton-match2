import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:material_ui/material_ui.dart';

import '../features/meetup/participation_repository.dart';

/// 하단 탭 네 개를 가진 바탕 화면.
class HomeShell extends ConsumerWidget {
  const HomeShell({required this.shell, super.key});

  static const _myMeetups = 1;

  final StatefulNavigationShell shell;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Scaffold(
      body: shell,
      bottomNavigationBar: NavigationBar(
        selectedIndex: shell.currentIndex,
        // 이미 열린 탭을 다시 누르면 그 탭의 첫 화면으로 돌아간다.
        onDestinationSelected: (index) {
          // 알림을 끈 사람은 결과를 내 모임에서 확인하므로, 열 때마다 새로 읽는다.
          if (index == _myMeetups) ref.invalidate(myMeetupsProvider);
          shell.goBranch(index, initialLocation: index == shell.currentIndex);
        },
        destinations: const [
          NavigationDestination(icon: Icon(Icons.search), label: '찾기'),
          NavigationDestination(
            icon: Icon(Icons.calendar_today_outlined),
            label: '내 모임',
          ),
          NavigationDestination(
            icon: Icon(Icons.chat_bubble_outline),
            label: '채팅',
          ),
          NavigationDestination(
            icon: Icon(Icons.person_outline),
            label: '내 정보',
          ),
        ],
      ),
    );
  }
}
