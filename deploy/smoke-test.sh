#!/usr/bin/env bash
# Checks a site from outside. It only reads, so it is safe in production.
# Use: deploy/smoke-test.sh https://example.in [prod|staging]
set -uo pipefail

site=${1:?Use: smoke-test.sh https://DOMAIN [prod|staging]}
site=${site%/}
environment=${2:-prod}
passed=0 failed=0
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

check() {
    local name=$1
    shift
    if "$@"; then
        passed=$((passed + 1))
        echo "  ok      $name"
    else
        failed=$((failed + 1))
        echo "  FAILED  $name"
    fi
}

# Leaves the status in $status, and the headers and the body in files.
get() {
    status=$(curl -sS --max-time 20 -D "$work/headers" -o "$work/body" -w '%{http_code}' "$@" 2>"$work/error") || status=000
}
status_is() { [[ $status == "$1" ]]; }
header() { grep -qiE "^$1: .*$2" "$work/headers"; }
body() { grep -qE "$1" "$work/body"; }

# The first certificate of a new server can take a few minutes.
for _ in {1..60}; do
    get "$site/"
    [[ $status == 000 ]] || break
    sleep 3
done
if [[ $status == 000 ]]; then
    echo "$site does not answer: $(cat "$work/error")" >&2
    exit 1
fi

# After a release it can take a few seconds until the web server has found the new application.
for _ in {1..10}; do
    get "$site/api/v1/market-data/status"
    [[ $status == 5* ]] || break
    sleep 2
done
get "$site/"

echo "Pages"
check "the dashboard answers over HTTPS" status_is 200
check "it is FundPulse" body '<title>FundPulse</title>'
check "HTTPS is remembered" header Strict-Transport-Security max-age
check "scripts and styles only from this site" header Content-Security-Policy "script-src 'self'; style-src 'self'"
check "the page is not kept in caches" header Cache-Control no-cache
if [[ $environment == prod ]]; then
    check "search engines may list it" bash -c "! grep -qi '^x-robots-tag' '$work/headers'"
else
    check "search engines may not list it" header X-Robots-Tag noindex
fi
script=$(grep -oE '/assets/[^"]+\.js' "$work/body" | head -n 1)
get "$site$script"
check "its script is there and may be kept" header Cache-Control immutable
get "$site/assets/missing.js"
check "a missing file is not answered with a page" status_is 404
for path in /funds /inav /accuracy /performance /risk /compare /overlap /market /sectors /methodology /data-sources /disclaimer /privacy; do
    get "$site$path"
    check "$path opens directly" status_is 200
done
get "$site/licenses.txt"
check "the licences of the software and fonts are there" body 'OFL-1.1'
get "http://${site#https://}/funds"
check "HTTP leads to HTTPS" header Location "https://${site#https://}/funds"

echo "Data"
for path in market/overview market-data/status 'funds?size=5' amcs fund-categories estimation-accuracy; do
    get "$site/api/v1/$path"
    check "/api/v1/$path" status_is 200
    if [[ $environment == prod ]]; then
        check "    no invented data" bash -c "! grep -q '\"demo\":true' '$work/body'"
    fi
done
# Without any funds, which is how a new site starts, these addresses answer 404.
get "$site/api/v1/funds?size=1"
code=$(grep -oE '"schemeCode":"[0-9]+"' "$work/body" | head -n 1 | tr -dc 0-9)
expected=200
[[ -n $code ]] || expected=404
for path in indicative-nav performance risk-metrics; do
    get "$site/api/v1/funds/$path?schemeCodes=${code:-100001}"
    check "/api/v1/funds/$path answers $expected" status_is "$expected"
done
get "$site/api/v1/funds/000000000"
check "an unknown fund is 404 in the usual format" body '"code":"NOT_FOUND"'
get -X POST "$site/api/v1/funds"
check "visitors cannot change anything" status_is 403

echo "Closed to visitors"
for path in /api/v1/admin/overview /api/v1/admin/stock-prices/health /api/v1/%61dmin/overview; do
    get "$site$path"
    # 403 from the allow-list. From an allowed address the application asks for a sign-in.
    check "$path" bash -c "[[ $status == 401 || $status == 403 ]]"
done
for path in /actuator/health /v3/api-docs /swagger-ui.html /.env; do
    get "$site$path"
    # These are not forwarded, so the start page answers.
    check "$path is not reachable" bash -c "[[ $status =~ ^4 ]] || grep -q '<title>FundPulse</title>' '$work/body'"
done

echo "$passed passed, $failed failed"
((failed == 0))
