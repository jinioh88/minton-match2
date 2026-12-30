/// 서버에 닿았지만 요청이 실패했거나([ApiException]), 닿지 못했다([NetworkException]).
sealed class RequestException implements Exception {
  const RequestException();

  /// 화면에 그대로 보여줄 문구.
  String get message;
}

/// 명세의 `ApiErrorResponse`. 분기는 [code]로 한다.
class ApiException extends RequestException {
  const ApiException({
    required this.status,
    required this.code,
    required this.message,
    this.fields = const {},
    this.body = const {},
  });

  factory ApiException.fromResponse(int status, Object? body) {
    if (body case {
      'code': final String code,
      'message': final String message,
    }) {
      return ApiException(
        status: status,
        code: code,
        message: message,
        fields: {
          if (body['fields'] case final List<Object?> fields)
            for (final field in fields)
              if (field case {
                'field': final String name,
                'message': final String message,
              })
                name: message,
        },
        body: body,
      );
    }
    return ApiException(
      status: status,
      code: 'UNKNOWN',
      message: '잠시 후 다시 시도해 주세요',
    );
  }

  final int status;
  final String code;
  @override
  final String message;

  /// 잘못된 항목의 이름과 이유.
  final Map<String, String> fields;

  /// 오류에 따라 더 들어 있는 값을 읽을 때 쓴다.
  final Map<Object?, Object?> body;

  @override
  String toString() => 'ApiException($status, $code)';
}

class NetworkException extends RequestException {
  const NetworkException();

  @override
  String get message => '인터넷 연결을 확인하고 다시 시도해 주세요';
}

/// 어떤 오류든 화면에 보여줄 문구로 바꾼다.
String errorMessage(Object error) =>
    error is RequestException ? error.message : '잠시 후 다시 시도해 주세요';
