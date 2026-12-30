#!/usr/bin/env bash
# 모집 글 올리기, 찾기, 상세, 공유(S03~S06)를 실제 서버에서 확인한다.
#
#   ./scripts/meetup-check.sh <카카오 액세스 토큰> [서버 주소]
#
# 토큰은 카카오디벨로퍼스의 REST API 테스트 도구에서 받는다.
# https://developers.kakao.com/docs/latest/ko/tool/rest-api-test
#
# 서버가 KAKAO_APP_ID와 함께 떠 있어야 한다.
#   KAKAO_APP_ID=<앱 ID> ./gradlew bootRun --args='--spring.profiles.active=local'
#
# 가입까지는 kakao-signup-check.sh와 같다. 이미 가입한 계정이면 그대로 쓴다.

set -u

TOKEN="${1:-}"
BASE="${2:-http://localhost:8080}"

if [ -z "$TOKEN" ]; then
    echo "쓰는 법: $0 <카카오 액세스 토큰> [서버 주소]" >&2
    exit 2
fi

ok=0
fail=0
BODY=/tmp/meetup-check-body.json

check() {
    local name="$1" expected="$2" actual="$3"
    if [ "$expected" = "$actual" ]; then
        printf '  ok   %-42s %s\n' "$name" "$actual"
        ok=$((ok + 1))
    else
        printf '  실패 %-42s 기대 %s, 실제 %s\n' "$name" "$expected" "$actual"
        fail=$((fail + 1))
    fi
}

call() {
    curl -sS -o "$BODY" -w '%{http_code}' "$@" 2>/dev/null
}

json() {
    python3 -c "
import json, sys
try:
    d = json.load(open('$BODY'))
except Exception:
    print(''); sys.exit()
for key in '$1'.split('.'):
    if isinstance(d, list):
        try:
            d = d[int(key)]
            continue
        except (ValueError, IndexError):
            print(''); sys.exit()
    d = d.get(key) if isinstance(d, dict) else None
    if d is None:
        print(''); sys.exit()
print(d)
"
}

# 모임 일시는 지금으로부터 이레 뒤 한국 시간 오후 2시~5시로 잡는다. 분은 30분 단위여야 한다.
START_AT=$(python3 -c "
import datetime, zoneinfo
kst = zoneinfo.ZoneInfo('Asia/Seoul')
day = datetime.datetime.now(kst) + datetime.timedelta(days=7)
start = day.replace(hour=14, minute=0, second=0, microsecond=0)
print(start.astimezone(datetime.timezone.utc).strftime('%Y-%m-%dT%H:%M:%SZ'))
")
END_AT=$(python3 -c "
import datetime
start = datetime.datetime.strptime('$START_AT', '%Y-%m-%dT%H:%M:%SZ')
print((start + datetime.timedelta(hours=3)).strftime('%Y-%m-%dT%H:%M:%SZ'))
")
PLACE="확인용체육관$(date +%H%M%S)"
AREA=11380

meetup_body() {
    cat <<JSON
{
  "type": "PERSONAL",
  "startAt": "$START_AT",
  "endAt": "$END_AT",
  "areaCode": "$AREA",
  "placeName": "$PLACE",
  "slots": [
    {"minSkillLevel": "C", "maxSkillLevel": "B", "capacity": 1},
    {"minSkillLevel": "BEGINNER", "maxSkillLevel": "D", "capacity": 2}
  ],
  "reservedMembers": [{"skillLevel": "B", "count": 1}],
  "feeWon": 8000,
  "matchTypes": ["MIXED_DOUBLES"],
  "description": "확인용 글입니다"
}
JSON
}

echo "서버: $BASE"
echo "모임 일시: $START_AT ~ $END_AT (한국 시간 오후 2시~5시)"
echo

echo "1. 로그인 (필요하면 가입)"
status=$(call -X POST "$BASE/api/v1/auth/social-login" \
    -H 'Content-Type: application/json' \
    -d "{\"provider\":\"KAKAO\",\"providerAccessToken\":\"$TOKEN\"}")
check "응답 코드" "200" "$status"
if [ "$status" != "200" ]; then
    echo "  응답: $(cat $BODY)"
    echo "  먼저 ./scripts/kakao-signup-check.sh 로 가입을 확인한다."
    exit 1
fi

if [ "$(json result)" = "SIGNUP_REQUIRED" ]; then
    signup_token=$(json signupToken)
    status=$(call -X POST "$BASE/api/v1/auth/signup" \
        -H 'Content-Type: application/json' \
        -d "{\"signupToken\":\"$signup_token\",\"ageConfirmed\":true,\"agreedTerms\":[
             {\"type\":\"TERMS_OF_SERVICE\",\"version\":\"2026-12-01\"}]}")
    check "가입" "201" "$status"
    access_token=$(json tokens.accessToken)
    status=$(call -X POST "$BASE/api/v1/members/me/profile" \
        -H "Authorization: Bearer $access_token" \
        -H 'Content-Type: application/json' \
        -d "{\"nickname\":\"확인$(date +%H%M%S)\",\"gender\":\"MALE\",\"skillLevel\":\"D\",\"areaCodes\":[\"11680\"]}")
    check "프로필 입력" "200" "$status"
    access_token=$(json accessToken)
else
    access_token=$(json tokens.accessToken)
    status=$(call "$BASE/api/v1/members/me" -H "Authorization: Bearer $access_token")
    check "내 프로필 조회" "200" "$status"
    check "회원 상태" "ACTIVE" "$(json status)"
fi

echo
echo "2. 모집 글 올리기 (S03)"
status=$(call -X POST "$BASE/api/v1/meetups" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "$(meetup_body)")
check "응답 코드" "201" "$status"
if [ "$status" != "201" ]; then
    echo "  응답: $(cat $BODY)"
    exit 1
fi
meetup_id=$(json meetupId)
check "상태" "OPEN" "$(json status)"
check "구간은 높은 급수부터" "B~C" "$(json slots.0.label)"
check "둘째 구간" "D~초심" "$(json slots.1.label)"
check "초보 환영" "True" "$(json beginnerWelcome)"
check "초심 남은 자리" "2" "$(json beginnerSeatsLeft)"
check "급수 구성 (주최자 D + 확보 B)" "B" "$(json composition.0.skillLevel)"
check "내가 올린 글" "HOST" "$(json myEligibility.reason)"
check "주최자가 나인가" "True" "$(json host.isMe)"
echo "   글 번호: $meetup_id"

echo
echo "3. 같은 글을 또 올리면 막는다 (D35)"
status=$(call -X POST "$BASE/api/v1/meetups" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "$(meetup_body)")
check "응답 코드" "409" "$status"
check "오류 코드" "MEETUP_DUPLICATED" "$(json code)"
check "먼저 올라간 글 번호" "$meetup_id" "$(json meetupId)"

# 장소 이름 끝에 공백을 붙여도 같은 글이어야 한다. 휴대전화 자동 완성이 공백을 붙이는 일이 잦다
status=$(call -X POST "$BASE/api/v1/meetups" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "$(meetup_body | python3 -c "
import json, sys
body = json.load(sys.stdin)
body['placeName'] = body['placeName'] + ' '
print(json.dumps(body))
")")
check "장소 이름 끝에 공백이 있어도 같은 글" "409" "$status"
check "그때도 글 번호를 알려주는가" "$meetup_id" "$(json meetupId)"

echo
echo "4. 비회원이 보는 상세 (S05, S06)"
status=$(call "$BASE/api/v1/meetups/$meetup_id")
check "응답 코드" "200" "$status"
check "주최자가 안 보이는가" "없음" "$([ -z "$(json host.nickname)" ] && echo 없음 || echo 보임)"
check "신청할 수 없는 이유" "NOT_LOGGED_IN" "$(json myEligibility.reason)"
check "급수 구성은 보인다" "B" "$(json composition.0.skillLevel)"
check "내 자리 표시는 없다" "없음" "$([ -z "$(json slots.0.forMe)" ] && echo 없음 || echo 있음)"

echo
echo "5. 비회원이 보는 목록과 달력 (S04)"
status=$(call "$BASE/api/v1/meetups?areaCodes=$AREA")
check "목록 응답 코드" "200" "$status"
check "올린 글이 목록에 있는가" "있음" \
    "$(python3 -c "
import json
items = json.load(open('$BODY'))['items']
print('있음' if any(i['meetupId'] == $meetup_id for i in items) else '없음')
")"
status=$(call "$BASE/api/v1/meetups/calendar?areaCodes=$AREA")
check "달력 응답 코드" "200" "$status"
check "모임이 있는 날이 나오는가" "있음" \
    "$(python3 -c "
import json
days = json.load(open('$BODY'))
print('있음' if days else '없음')
")"

echo
echo "6. 잘못된 값은 막는다"
status=$(call -X POST "$BASE/api/v1/meetups" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "$(meetup_body | python3 -c "
import json, sys
body = json.load(sys.stdin)
body['startAt'] = body['startAt'].replace(':00:00Z', ':15:00Z')
body['placeName'] = '시각단위확인'
print(json.dumps(body))
")")
check "30분 단위가 아닌 시각" "MEETUP_TIME_UNIT_INVALID" "$(json code)"

status=$(call -X POST "$BASE/api/v1/meetups" \
    -H "Authorization: Bearer $access_token" \
    -H 'Content-Type: application/json' \
    -d "$(meetup_body | python3 -c "
import json, sys
body = json.load(sys.stdin)
body['slots'] = [
    {'minSkillLevel': 'BEGINNER', 'maxSkillLevel': 'D', 'capacity': 2},
    {'minSkillLevel': 'D', 'maxSkillLevel': 'C', 'capacity': 2},
]
body['placeName'] = '구간겹침확인'
print(json.dumps(body))
")")
check "겹치는 급수 구간" "SLOT_RANGE_OVERLAPPED" "$(json code)"

status=$(call "$BASE/api/v1/meetups?onlyForMe=true")
check "비회원의 내 급수만" "LOGIN_REQUIRED_FILTER" "$(json code)"

status=$(call "$BASE/api/v1/meetups" -H 'Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.zzz.zzz')
check "틀린 토큰은 비회원이 아니라 401" "401" "$status"
check "틀린 토큰의 오류 코드" "UNAUTHORIZED" "$(json code)"

status=$(call "$BASE/api/v1/meetups/99999999")
check "없는 글" "404" "$status"

status=$(call "$BASE/api/v1/meetups/abc")
check "글 번호가 숫자가 아니면 400" "400" "$status"

status=$(call "$BASE/api/v1/meetups?dateFrom=2026-13-01")
check "날짜 형식이 틀리면 400" "400" "$status"

rm -f "$BODY"
echo
echo "-----------------------------------------"
printf '통과 %d개, 실패 %d개\n' "$ok" "$fail"
[ "$fail" -eq 0 ] || exit 1
echo
echo "확인된 것:"
echo "  - 급수 구간별 인원을 정해 모집 글을 올린다 (S03)"
echo "  - 같은 글이 두 번 올라가지 않고, 먼저 올라간 글 번호를 알려준다"
echo "  - 가입 없이 목록, 달력, 상세를 볼 수 있다 (S04, S05, S06)"
echo "  - 비회원에게 주최자가 보이지 않는다"
echo "  - 잘못된 시각과 겹치는 구간을 막는다"
echo "  - 장소 이름의 앞뒤 공백 때문에 같은 글이 두 번 올라가지 않는다"
