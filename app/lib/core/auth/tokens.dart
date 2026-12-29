/// 회원 상태. 명세의 `MemberStatus`.
enum MemberStatus {
  profileRequired('PROFILE_REQUIRED'),
  active('ACTIVE');

  const MemberStatus(this.apiName);

  factory MemberStatus.fromApi(String name) =>
      values.firstWhere((status) => status.apiName == name);

  final String apiName;
}

/// 기기에 보관하는 로그인 정보.
class Credentials {
  const Credentials({
    required this.accessToken,
    required this.refreshToken,
    required this.status,
  });

  factory Credentials.fromJson(Map<String, dynamic> json) => Credentials(
    accessToken: json['accessToken'] as String,
    refreshToken: json['refreshToken'] as String,
    status: MemberStatus.fromApi(json['status'] as String),
  );

  final String accessToken;
  final String refreshToken;
  final MemberStatus status;

  Map<String, dynamic> toJson() => {
    'accessToken': accessToken,
    'refreshToken': refreshToken,
    'status': status.apiName,
  };

  Credentials copyWith({
    String? accessToken,
    String? refreshToken,
    MemberStatus? status,
  }) => Credentials(
    accessToken: accessToken ?? this.accessToken,
    refreshToken: refreshToken ?? this.refreshToken,
    status: status ?? this.status,
  );
}
