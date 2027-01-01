import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../components/app_bottom_sheet.dart';
import '../../core/api/api_exception.dart';
import 'meetup_repository.dart';
import 'participation_repository.dart';

/// 신청, 승인, 취소처럼 모임을 바꾸는 요청을 보내는 화면이 쓴다.
mixin MeetupAction<T extends ConsumerStatefulWidget> on ConsumerState<T> {
  /// 답을 받지 못한 요청. 서버는 처리했을 수 있다.
  final _unconfirmed = <String>{};

  /// 지금 보내는 요청의 이름. 처리 중에는 다시 보내지 않는다.
  String? acting;
  String? actionError;

  /// 요청을 보내고 처리됐으면 `true`를 돌려준다.
  ///
  /// [doneCodes]는 이미 처리됐다는 뜻의 오류다. 앞서 답을 놓친 요청이면 성공으로 본다.
  /// 그 오류만으로는 내 요청이 처리된 것인지 알 수 없으면 [confirmDone]으로 확인한다.
  /// 확인하지 못하면 성공이라고 하지 않고 다시 누를 수 있게 둔다.
  /// 그사이 상황이 바뀌어 거절됐으면 [failTitle]과 이유를 알리고 화면을 새로 읽는다.
  Future<bool> act(
    String name,
    int meetupId, {
    required Future<void> Function() send,
    required String failTitle,
    Set<String> doneCodes = const {},
    Future<bool> Function()? confirmDone,
  }) async {
    if (acting != null) return false;
    setState(() {
      acting = name;
      actionError = null;
    });
    String? refused;
    try {
      await send();
    } on NetworkException catch (error) {
      _unconfirmed.add(name);
      actionError = error.message;
    } on ApiException catch (error) {
      var done = _unconfirmed.contains(name) && doneCodes.contains(error.code);
      if (done && confirmDone != null) {
        try {
          done = await confirmDone();
        } on Object catch (error) {
          actionError = errorMessage(error);
        }
      }
      if (!done) {
        // 입력이 틀렸거나(400) 상황이 바뀐 것이다. 서버의 사정이면 그 자리에서 다시 누른다.
        if (error.fields.isEmpty &&
            const {400, 404, 409}.contains(error.status)) {
          refused = error.message;
        } else {
          actionError = error.message;
        }
      }
    } on Object catch (error) {
      actionError = errorMessage(error);
    }
    if (!mounted) return false;
    setState(() => acting = null);
    if (actionError != null) return false;

    _unconfirmed.remove(name);
    refreshMeetup(ref, meetupId);
    if (refused == null) return true;
    await showNoticeSheet(context, title: failTitle, message: refused);
    return false;
  }
}

/// 모임이 바뀌었으므로 그 모임을 보여주는 화면을 모두 새로 읽는다.
void refreshMeetup(WidgetRef ref, int meetupId) => ref
  ..invalidate(meetupDetailProvider(meetupId))
  ..invalidate(meetupManagementProvider(meetupId))
  ..invalidate(myMeetupsProvider)
  ..invalidate(meetupListProvider);
