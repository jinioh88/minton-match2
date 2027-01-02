import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:material_ui/material_ui.dart';

import '../features/push/push_host.dart';
import 'router.dart';
import 'theme.dart';

class MintonApp extends ConsumerWidget {
  const MintonApp({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return MaterialApp.router(
      title: '민턴트립',
      theme: buildAppTheme(),
      locale: const Locale('ko'),
      supportedLocales: const [Locale('ko')],
      localizationsDelegates: GlobalMaterialLocalizations.delegates,
      builder: (context, child) => PushHost(child: child!),
      routerConfig: ref.watch(routerProvider),
    );
  }
}
