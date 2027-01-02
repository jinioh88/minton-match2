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

  static String edit(int id) => '${meetup(id)}/manage/edit';

  static String applicant(int id, int applicationId) =>
      '${meetup(id)}/manage/applicants/$applicationId';

  /// 보던 화면 위에 여는 내 모임. 탭으로 옮기면 적던 화면이 닫힌다.
  static const myMeetupsOver = '/my-meetups-over';

  /// 찾기 아래에 두어 가입을 마치고 와도 뒤로 가면 찾기가 나온다.
  static String pushGuide(String reason) => '$find/push-guide?reason=$reason';

  /// 알림을 받은 회원인지 확인하고 [to]를 연다. 뒤로 가면 내 모임이 나온다.
  static String pushOpen({required int? member, required String to}) => Uri(
    path: '$myMeetups/push-open',
    queryParameters: {'member': '$member', 'to': to},
  ).toString();

  /// 가입을 마치고 돌아올 화면을 붙인다.
  static String withFrom(String route, String from) =>
      Uri(path: route, queryParameters: {'from': from}).toString();

  /// 앱 안의 화면 주소만 받는다.
  static String readFrom(Uri uri, [String name = 'from']) {
    final from = uri.queryParameters[name];
    return from != null && from.startsWith('/') && !from.startsWith('//')
        ? from
        : find;
  }
}
