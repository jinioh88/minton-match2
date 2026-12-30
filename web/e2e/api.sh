#!/bin/sh
# 브라우저 테스트에 쓸 api를 띄운다. Ctrl+C로 끄면 함께 띄운 DB도 지운다.
#
# 개발 중인 8080 서버와 데이터를 건드리지 않도록 커밋된 api 코드를 임시 폴더에 복사해
# 다른 포트(18081)와 빈 DB(13306)로 실행한다. Docker와 JDK 25가 필요하다.
set -eu

REPO=$(git -C "$(dirname "$0")" rev-parse --show-toplevel)
WORK=$(mktemp -d)
DB=minton-web-e2e-mysql
PASSWORD=local-e2e-only

cleanup() {
  docker rm -f "$DB" >/dev/null 2>&1 || true
  rm -rf "$WORK"
}
trap cleanup EXIT
trap 'exit 130' INT TERM

git -C "$REPO" archive HEAD api | tar -x -C "$WORK"

docker rm -f "$DB" >/dev/null 2>&1 || true
docker run -d --name "$DB" -p 127.0.0.1:13306:3306 --tmpfs /var/lib/mysql \
  -e MYSQL_DATABASE=minton -e MYSQL_USER=minton \
  -e MYSQL_PASSWORD=$PASSWORD -e MYSQL_ROOT_PASSWORD=$PASSWORD \
  mysql:8.4.8 --character-set-server=utf8mb4 --collation-server=utf8mb4_0900_ai_ci >/dev/null
until docker exec "$DB" mysqladmin ping -h 127.0.0.1 -u minton -p$PASSWORD >/dev/null 2>&1; do
  sleep 1
done

cd "$WORK/api"
./gradlew --no-daemon -q bootJar
JAR=$(ls build/libs/*.jar | grep -v plain | head -1)
java -jar "$JAR" \
  --spring.profiles.active=local \
  --spring.docker.compose.enabled=false \
  --spring.jpa.show-sql=false --logging.level.org.hibernate.SQL=warn \
  --spring.datasource.url=jdbc:mysql://localhost:13306/minton \
  --spring.datasource.username=minton \
  --spring.datasource.password=$PASSWORD \
  --social.kakao.base-url=http://localhost:18080 \
  --server.port=18081 &
SERVER=$!
trap 'kill "$SERVER" 2>/dev/null; wait "$SERVER" 2>/dev/null; exit 130' INT TERM
wait "$SERVER"
