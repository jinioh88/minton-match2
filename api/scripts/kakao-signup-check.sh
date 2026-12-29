#!/usr/bin/env bash
# 카카오 가입과 로그인(S01)을 실제 토큰으로 확인한다.
#
#   ./scripts/kakao-signup-check.sh <카카오 액세스 토큰> [서버 주소]
#
# 토큰은 카카오디벨로퍼스의 REST API 테스트 도구에서 받는다.
# https://developers.kakao.com/docs/latest/ko/tool/rest-api-test
#
# 서버가 KAKAO_APP_ID와 함께 떠 있어야 한다.
#   KAKAO_APP_ID=<앱 ID> ./gradlew bootRun --args='--spring.profiles.active=local'

set -u

TOKEN="${1:-}"
BASE="${2:-http://localhost:8080}"

if [ -z "$TOKEN" ]; then
    echo "쓰는 법: $0 <카카오 액세스 토큰> [서버 주소]" >&2
    exit 2
fi

ok=0
fail=0

# 단계 이름, 기대한 것, 실제 결과를 한 줄로 남긴다.
check() {
    local name="$1" expected="$2" actual="$3"
    if [ "$expected" = "$actual" ]; then
        printf '  ok   %-38s %s\n' "$name" "$actual"
        ok=$((ok + 1))
    else
        printf '  실패 %-38s 기대 %s, 실제 %s\n' "$name" "$expected" "$actual"
        fail=$((fail + 1))
    fi
}

# 본문과 상태 코드를 함께 받는다.
call() {
    curl -sS -o /tmp/kakao-check-body.json -w '%{http_code}' "$@" 2>/dev/null
}

json() {
    python3 -c "
import json, sys
try:
    d = json.load(open('/tmp/kakao-check-body.json'))
except Exception:
    print(''); sys.exit()
for key in '$1'.split('.'):
    d = d.get(key) if isinstance(d, dict) else None
    if d is None:
        print(''); sys.exit()
print(d)
"
}

echo "서버: $BASE"
echo

echo "1. 소셜 로그인 (처음이면 가입 필요)"
status=$(call -X POST "$BASE/api/v1/auth/social-login" \
    -H 'Content-Type: application/json' \
    -d "{\"provider\":\"KAKAO\",\"providerAccessToken\":\"$TOKEN\"}")
result=$(json result)
check "응답 코드" "200" "$status"

if [ "$status" != "200" ]; then
    echo
    echo "  응답: $(cat /tmp/kakao-check-body.json)"
    echo
    echo "  code가 INVALID_SOCIAL_TOKEN이면 토큰이 만료됐거나 다른 앱의 토큰이다."
    echo "  서버에 KAKAO_APP_ID를 넣었는지도 확인한다."
    exit 1
fi

if [ "$result" = "SIGNUP_REQUIRED" ]; then
    echo "   → 처음 보는 계정이다. 가입을 진행한다."
    signup_token=$(json signupToken)

    echo
    echo "2. 가입 (만 14세 확인 + 약관 동의)"
    status=$(call -X POST "$BASE/api/v1/auth/signup" \
        -H 'Content-Type: application/json' \
        -d "{\"signupToken\":\"$signup_token\",\"ageConfirmed\":true,\"agreedTerms\":[
             {\"type\":\"TERMS_OF_SERVICE\",\"version\":\"2026-12-01\"},
             {\"type\":\"PRIVACY_POLICY\",\"version\":\"2026-12-01\"}]}")
    check "응답 코드" "201" "$status"
    check "회원 상태" "PROFILE_REQUIRED" "$(json member.status)"
    member_id=$(json member.memberId)
    access_token=$(json tokens.accessToken)
    refresh_token=$(json tokens.refreshToken)
else
    echo "   → 이미 가입한 계정이다."
    check "로그인 결과" "LOGIN" "$result"
    member_id=$(json member.memberId)
    access_token=$(json tokens.accessToken)
    refresh_token=$(json tokens.refreshToken)
    echo
    echo "2. 가입 (건너뜀: 이미 가입함)"
fi

echo "   회원 번호: $member_id"

echo
echo "3. 프로필 입력 (가입 마무리)"
nickname="확인$(date +%H%M%S)"
status=$(call -X POST "$BASE/api/v1/members/me/profile" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "{\"nickname\":\"$nickname\",\"gender\":\"MALE\",\"skillLevel\":\"D\",\"areaCodes\":[\"11680\"]}")
if [ "$status" = "409" ]; then
    echo "   → 이미 프로필을 입력했다 ($(json code)). 건너뛴다."
    status=$(call "$BASE/api/v1/members/me" -H "Authorization: Bearer $access_token")
    check "내 프로필 조회" "200" "$status"
    check "회원 상태" "ACTIVE" "$(json status)"
else
    check "응답 코드" "200" "$status"
    check "회원 상태" "ACTIVE" "$(json profile.status)"
    check "새 접근 토큰이 왔는가" "있음" "$([ -n "$(json accessToken)" ] && echo 있음 || echo 없음)"
    access_token=$(json accessToken)
fi

echo
echo "4. 같은 카카오 계정으로 다시 로그인"
status=$(call -X POST "$BASE/api/v1/auth/social-login" \
    -H 'Content-Type: application/json' \
    -d "{\"provider\":\"KAKAO\",\"providerAccessToken\":\"$TOKEN\"}")
check "응답 코드" "200" "$status"
check "로그인 결과" "LOGIN" "$(json result)"
check "같은 회원 번호인가" "$member_id" "$(json member.memberId)"

echo
echo "5. 토큰 재발급"
status=$(call -X POST "$BASE/api/v1/auth/token" \
    -H 'Content-Type: application/json' \
    -d "{\"refreshToken\":\"$refresh_token\"}")
check "응답 코드" "200" "$status"
new_refresh=$(json refreshToken)
check "갱신 토큰이 바뀌었는가" "바뀜" "$([ "$new_refresh" != "$refresh_token" ] && echo 바뀜 || echo 그대로)"

echo
echo "6. 쓴 갱신 토큰은 다시 쓸 수 없다"
status=$(call -X POST "$BASE/api/v1/auth/token" \
    -H 'Content-Type: application/json' \
    -d "{\"refreshToken\":\"$refresh_token\"}")
check "응답 코드" "401" "$status"
check "오류 코드" "REFRESH_TOKEN_INVALID" "$(json code)"

echo
echo "7. 로그아웃"
status=$(call -X POST "$BASE/api/v1/auth/logout" -H "Authorization: Bearer $access_token")
check "응답 코드" "204" "$status"
status=$(call -X POST "$BASE/api/v1/auth/token" \
    -H 'Content-Type: application/json' \
    -d "{\"refreshToken\":\"$new_refresh\"}")
check "로그아웃 뒤 갱신 토큰" "401" "$status"

rm -f /tmp/kakao-check-body.json
echo
echo "-----------------------------------------"
printf '통과 %d개, 실패 %d개\n' "$ok" "$fail"
[ "$fail" -eq 0 ] || exit 1
echo
echo "S01에서 확인된 것:"
echo "  - 카카오로 가입과 로그인이 된다"
echo "  - 이메일 없이 가입된다 (회원 번호만 씀)"
echo "  - 만 14세 확인과 약관 동의를 거친다"
echo "  - 다시 로그인하면 같은 계정이다"
echo "  - 로그아웃할 수 있다"
