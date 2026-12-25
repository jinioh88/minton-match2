import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../features/chat/chat_page.dart';
import '../features/find/find_page.dart';
import '../features/me/me_page.dart';
import '../features/my_meetups/my_meetups_page.dart';
import 'home_shell.dart';

abstract final class AppRoutes {
  static const find = '/find';
  static const myMeetups = '/my-meetups';
  static const chat = '/chat';
  static const me = '/me';
}

final routerProvider = Provider<GoRouter>((ref) {
  final router = GoRouter(
    initialLocation: AppRoutes.find,
    routes: [
      // 가지의 순서는 HomeShell의 탭 순서와 같아야 한다.
      StatefulShellRoute.indexedStack(
        builder: (context, state, shell) => HomeShell(shell: shell),
        branches: [
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: AppRoutes.find,
                builder: (context, state) => const FindPage(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: AppRoutes.myMeetups,
                builder: (context, state) => const MyMeetupsPage(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: AppRoutes.chat,
                builder: (context, state) => const ChatPage(),
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: AppRoutes.me,
                builder: (context, state) => const MePage(),
              ),
            ],
          ),
        ],
      ),
    ],
  );
  ref.onDispose(router.dispose);
  return router;
});
