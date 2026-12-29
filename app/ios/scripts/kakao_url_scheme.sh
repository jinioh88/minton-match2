#!/bin/sh
# 카카오 로그인을 마치고 돌아올 URL 스킴을 빌드된 Info.plist에 넣는다.
# 키를 저장소에 적지 않으려고 --dart-define-from-file로 받은 값에서 읽는다.
set -eu

plist="${TARGET_BUILD_DIR}/${INFOPLIST_PATH}"
key=""
old_ifs="$IFS"
IFS=","
for encoded in ${DART_DEFINES:-}; do
  define="$(printf '%s' "$encoded" | base64 --decode)"
  case "$define" in
    KAKAO_NATIVE_APP_KEY=*) key="${define#*=}" ;;
  esac
done
IFS="$old_ifs"

/usr/libexec/PlistBuddy -c "Delete :CFBundleURLTypes" "$plist" 2>/dev/null || true
if [ -z "$key" ]; then
  echo "warning: KAKAO_NATIVE_APP_KEY가 없어 카카오 로그인이 동작하지 않는다"
  exit 0
fi
/usr/libexec/PlistBuddy \
  -c "Add :CFBundleURLTypes array" \
  -c "Add :CFBundleURLTypes:0 dict" \
  -c "Add :CFBundleURLTypes:0:CFBundleTypeRole string Editor" \
  -c "Add :CFBundleURLTypes:0:CFBundleURLSchemes array" \
  -c "Add :CFBundleURLTypes:0:CFBundleURLSchemes:0 string kakao${key}" \
  "$plist"
