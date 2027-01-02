import 'package:flutter/widgets.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../core/auth/session.dart';
import '../features/auth/auth_repository.dart';
import '../features/auth/login_page.dart';
import '../features/auth/terms_page.dart';
import '../features/chat/chat_page.dart';
import '../features/find/find_page.dart';
import '../features/me/me_page.dart';
import '../features/meetup/applicant_page.dart';
import '../features/meetup/apply_page.dart';
import '../features/meetup/manage_page.dart';
import '../features/meetup/meetup_detail_page.dart';
import '../features/meetup/meetup_edit_page.dart';
import '../features/meetup/meetup_form_page.dart';
import '../features/my_meetups/my_meetups_page.dart';
import '../features/profile/profile_edit_page.dart';
import '../features/profile/profile_setup_page.dart';
import '../features/push/push_guide_page.dart';
import '../features/push/push_open_page.dart';
import 'home_shell.dart';
import 'routes.dart';

final routerProvider = Provider<GoRouter>((ref) {
  // 하단 탭을 가리고 화면 전체에 여는 화면이 쓴다.
  final root = GlobalKey<NavigatorState>();
  final router = GoRouter(
    navigatorKey: root,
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
                // 찾기 아래에 두어야 어디서 열어도 뒤로 가면 찾기가 나온다.
                routes: [
                  GoRoute(
                    path: 'new',
                    parentNavigatorKey: root,
                    builder: (context, state) => const MeetupFormPage(),
                  ),
                  GoRoute(
                    path: 'push-guide',
                    parentNavigatorKey: root,
                    builder: (context, state) => PushGuidePage(
                      reason: PushGuideReason.parse(
                        state.uri.queryParameters['reason'],
                      ),
                    ),
                  ),
                  GoRoute(
                    path: 'meetups/:id',
                    parentNavigatorKey: root,
                    builder: (context, state) => MeetupDetailPage(
                      id: _id(state, 'id'),
                      fromManage: state.uri.queryParameters['via'] == 'manage',
                    ),
                    routes: [
                      GoRoute(
                        path: 'apply',
                        parentNavigatorKey: root,
                        builder: (context, state) =>
                            ApplyPage(id: _id(state, 'id')),
                      ),
                      GoRoute(
                        path: 'manage',
                        parentNavigatorKey: root,
                        builder: (context, state) => ManagePage(
                          id: _id(state, 'id'),
                          fromDetail:
                              state.uri.queryParameters['via'] == 'detail',
                        ),
                        routes: [
                          GoRoute(
                            path: 'edit',
                            parentNavigatorKey: root,
                            builder: (context, state) =>
                                MeetupEditPage(id: _id(state, 'id')),
                          ),
                          GoRoute(
                            path: 'applicants/:applicationId',
                            parentNavigatorKey: root,
                            builder: (context, state) => ApplicantPage(
                              meetupId: _id(state, 'id'),
                              applicationId: _id(state, 'applicationId'),
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ],
              ),
            ],
          ),
          StatefulShellBranch(
            routes: [
              GoRoute(
                path: AppRoutes.myMeetups,
                builder: (context, state) => const MyMeetupsPage(),
                routes: [
                  GoRoute(
                    path: 'push-open',
                    parentNavigatorKey: root,
                    builder: (context, state) => PushOpenPage(
                      member: int.tryParse(
                        state.uri.queryParameters['member'] ?? '',
                      ),
                      to: AppRoutes.readFrom(state.uri, 'to'),
                    ),
                  ),
                ],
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
      GoRoute(
        path: AppRoutes.myMeetupsOver,
        builder: (context, state) => const MyMeetupsPage(),
      ),
    ],
  );
  ref.onDispose(router.dispose);
  return router;
});

/// 주소의 번호. 숫자가 아니면 없는 번호로 본다.
int _id(GoRouterState state, String name) =>
    int.tryParse(state.pathParameters[name]!) ?? 0;
