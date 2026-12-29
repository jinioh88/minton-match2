import 'package:flutter/widgets.dart';

import '../../app/routes.dart';
import '../../components/placeholder_page.dart';
import '../auth/member_gate.dart';

class MyMeetupsPage extends StatelessWidget {
  const MyMeetupsPage({super.key});

  @override
  Widget build(BuildContext context) => const MemberGate(
    title: '내 모임',
    from: AppRoutes.myMeetups,
    child: PlaceholderPage(title: '내 모임'),
  );
}
