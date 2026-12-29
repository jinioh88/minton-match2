import 'package:flutter/widgets.dart';

import '../../app/routes.dart';
import '../../components/placeholder_page.dart';
import '../auth/member_gate.dart';

class ChatPage extends StatelessWidget {
  const ChatPage({super.key});

  @override
  Widget build(BuildContext context) => const MemberGate(
    title: '채팅',
    from: AppRoutes.chat,
    child: PlaceholderPage(title: '채팅'),
  );
}
