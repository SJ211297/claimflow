#!/usr/bin/env bash
# 배포된 사이트가 실제로 동작하는지 바깥에서 확인한다. 사용법: smoke-test.sh <도메인> [curl 옵션...]
set -euo pipefail
host=$1
shift
cookies=$(mktemp)
trap 'rm -f "$cookies"' EXIT

req() { curl --silent --show-error --max-time 20 "${extra[@]}" "$@"; }
extra=("$@")
check() {
  if [[ $2 == *"$3"* ]]; then echo "통과: $1"; else echo "실패: $1 (기대: $3)"; exit 1; fi
}

check "HTTP는 HTTPS로 돌린다" "$(req -o /dev/null -w '%{http_code} %{redirect_url}' "http://$host/")" "308 https://$host/"
check "화면이 열린다" "$(req "https://$host/")" '<div id="root">'
check "상세 주소로 바로 들어와도 화면이 열린다" "$(req "https://$host/claims/CL-1")" '<div id="root">'
check "없는 정적 파일은 404다" "$(req -o /dev/null -w '%{http_code}' "https://$host/assets/none.js")" 404
check "로그인하지 않으면 청구를 볼 수 없다" "$(req -o /dev/null -w '%{http_code}' "https://$host/api/v1/review/claims?status=UNDER_REVIEW")" 401

accounts=$(req "https://$host/api/v1/auth/demo-accounts")
login() {
  local username password
  username=$(jq -r ".data[] | select(.role == \"$1\") | .username" <<<"$accounts")
  password=$(jq -r ".data[] | select(.role == \"$1\") | .password" <<<"$accounts")
  req -c "$cookies" -D - -o /dev/null "https://$host/api/v1/auth/login" \
    --data-urlencode "username=$username" --data-urlencode "password=$password"
}

headers=$(login CUSTOMER)
check "고객 체험 계정으로 로그인된다" "$headers" " 200"
check "세션 쿠키는 HTTPS로만 보낸다" "$headers" "; Secure"
check "내 청구 목록이 보인다" "$(req -b "$cookies" "https://$host/api/v1/claims")" '"claimNo"'
check "고객은 심사 목록을 볼 수 없다" "$(req -b "$cookies" -o /dev/null -w '%{http_code}' "https://$host/api/v1/review/claims")" 403

mcp() {
  req "https://$host/mcp" -H 'Content-Type: application/json' -H 'Accept: application/json, text/event-stream' "${@:2}" \
    -d "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"$1\",\"arguments\":{}}}"
}
csrf=$(req -b "$cookies" "https://$host/api/v1/auth/me" | jq -r .data.csrfToken)
token=$(req -b "$cookies" -H "X-CSRF-TOKEN: $csrf" -H 'Content-Type: application/json' \
  -d '{"name": "점검"}' "https://$host/api/v1/agent-tokens" | jq -r .data.token)
check "토큰이 없으면 AI 비서도 접속할 수 없다" "$(mcp get_my_claims -o /dev/null -w '%{http_code}')" 401
check "AI 비서가 내 청구를 조회한다" "$(mcp get_my_claims -H "Authorization: Bearer $token")" 'CL-'
check "AI 비서는 접수할 수 없다" "$(req -o /dev/null -w '%{http_code}' -X POST -H "Authorization: Bearer $token" "https://$host/api/v1/claims")" 403
for id in $(req -b "$cookies" "https://$host/api/v1/agent-tokens" | jq '.data[] | select(.name == "점검") | .id'); do
  req -o /dev/null -X DELETE -b "$cookies" -H "X-CSRF-TOKEN: $csrf" "https://$host/api/v1/agent-tokens/$id"
done
check "연결을 끊으면 바로 막힌다" "$(mcp get_my_claims -H "Authorization: Bearer $token")" '"isError":true'

check "심사자 체험 계정으로 로그인된다" "$(login REVIEWER)" " 200"
check "심사 목록이 보인다" "$(req -b "$cookies" "https://$host/api/v1/review/claims?status=UNDER_REVIEW")" '"status":"UNDER_REVIEW"'
