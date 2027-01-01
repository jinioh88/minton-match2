abstract final class AppRoutes {
  static const find = '/find';
  static const meetupNew = '/find/new';
  static const myMeetups = '/my-meetups';
  static const chat = '/chat';
  static const me = '/me';
  static const login = '/login';
  static const terms = '/terms';
  static const profileSetup = '/profile-setup';
  static const profileEdit = '/profile-edit';

  /// 모집 글 상세. 모임 관리에서 열었으면 [fromManage]로 알린다.
  static String meetup(int id, {bool fromManage = false}) =>
      '/find/meetups/$id${fromManage ? '?via=manage' : ''}';

  static String apply(int id) => '${meetup(id)}/apply';

  /// 모임 관리. 상세에서 열었으면 [fromDetail]로 알린다.
  static String manage(int id, {bool fromDetail = false}) =>
      '${meetup(id)}/manage${fromDetail ? '?via=detail' : ''}';

  static String applicant(int id, int applicationId) =>
      '${meetup(id)}/manage/applicants/$applicationId';

  /// 가입을 마치고 돌아올 화면을 붙인다.
  static String withFrom(String route, String from) =>
      Uri(path: route, queryParameters: {'from': from}).toString();

  /// 앱 안의 화면 주소만 받는다.
  static String readFrom(Uri uri) {
    final from = uri.queryParameters['from'];
    return from != null && from.startsWith('/') && !from.startsWith('//')
        ? from
        : find;
  }
}
