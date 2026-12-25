import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

/// 아직 만들지 않은 탭의 임시 화면. 실제 화면을 만들면 지운다.
class PlaceholderPage extends StatelessWidget {
  const PlaceholderPage({required this.title, super.key});

  final String title;

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(title: Text(title)),
      body: const SingleChildScrollView(
        padding: EdgeInsets.all(AppSpace.xl),
        child: Text('준비하고 있어요', style: AppText.body),
      ),
    );
  }
}
