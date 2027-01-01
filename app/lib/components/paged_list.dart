import 'package:material_ui/material_ui.dart';
import 'package:minton_design_tokens/tokens.dart';

import '../core/api/api_exception.dart';
import 'page_layout.dart';

/// 끝까지 내리면 이어서 불러오는 카드 목록. [leading]은 목록 위에 보인다.
class PagedList<T> extends StatelessWidget {
  const PagedList({
    required this.items,
    required this.hasMore,
    required this.onLoadMore,
    required this.itemBuilder,
    this.leading = const [],
    this.moreError,
    super.key,
  });

  final List<T> items;
  final bool hasMore;
  final VoidCallback onLoadMore;
  final Widget Function(BuildContext context, T item) itemBuilder;
  final List<Widget> leading;

  /// 이어서 불러오지 못한 이유.
  final Object? moreError;

  @override
  Widget build(BuildContext context) => ListView.separated(
    physics: const AlwaysScrollableScrollPhysics(),
    padding: const EdgeInsets.fromLTRB(
      AppSpace.xl,
      AppSpace.sm,
      AppSpace.xl,
      AppSpace.xxl,
    ),
    itemCount: leading.length + items.length + (hasMore ? 1 : 0),
    separatorBuilder: (_, _) => const SizedBox(height: AppSpace.md),
    itemBuilder: (context, index) {
      if (index < leading.length) return leading[index];
      final i = index - leading.length;
      if (i < items.length) return itemBuilder(context, items[i]);
      return moreError == null
          // 이어 붙인 목록마다 새로 만들어야 다음 쪽을 다시 부른다.
          ? _MoreLoader(key: ObjectKey(items), onVisible: onLoadMore)
          : LoadError(message: errorMessage(moreError!), onRetry: onLoadMore);
    },
  );
}

/// 목록 끝에 다가오면 다음 쪽을 부른다.
class _MoreLoader extends StatefulWidget {
  const _MoreLoader({required this.onVisible, super.key});

  final VoidCallback onVisible;

  @override
  State<_MoreLoader> createState() => _MoreLoaderState();
}

class _MoreLoaderState extends State<_MoreLoader> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) widget.onVisible();
    });
  }

  @override
  Widget build(BuildContext context) => const AppLoading();
}
