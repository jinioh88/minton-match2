import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/auth/session.dart';
import '../features/auth/auth_repository.dart';
import '../features/auth/login_page.dart';
import '../features/auth/terms_page.dart';
import '../features/chat/chat_page.dart';
import '../features/find/find_page.dart';
import '../features/me/me_page.dart';
import '../features/my_meetups/my_meetups_page.dart';
import '../features/profile/profile_edit_page.dart';
import '../features/profile/profile_setup_page.dart';
import 'home_shell.dart';
import 'routes.dart';

final routerProvider = Provider<GoRouter>((ref) {
  final router = GoRouter(
    // 프로필 입력 중에 앱을 닫았으면 이어서 하게 한다.
    initialLocation:
        ref.read(sessionStatusProvider) == SessionStatus.profileRequired
        ? AppRoutes.profileSetup
        : AppRoutes.find,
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
      GoRoute(
        path: AppRoutes.login,
        builder: (context, state) =>
            LoginPage(from: AppRoutes.readFrom(state.uri)),
      ),
      GoRoute(
        path: AppRoutes.terms,
        // 가입 토큰 없이는 약관에 동의해도 가입할 수 없다.
        redirect: (context, state) => ref.read(signupTokenProvider) == null
            ? AppRoutes.withFrom(AppRoutes.login, AppRoutes.readFrom(state.uri))
            : null,
        builder: (context, state) =>
            TermsPage(from: AppRoutes.readFrom(state.uri)),
      ),
      GoRoute(
        path: AppRoutes.profileSetup,
        builder: (context, state) =>
            ProfileSetupPage(from: AppRoutes.readFrom(state.uri)),
      ),
      GoRoute(
        path: AppRoutes.profileEdit,
        builder: (context, state) => const ProfileEditPage(),
      ),
    ],
  );
  ref.onDispose(router.dispose);
  return router;
});
