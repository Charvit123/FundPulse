#!/usr/bin/env bash
# Runs every few minutes. Sends a message when the list of problems changes, and tells an outside service that it ran.
source "$(dirname "$0")/lib.sh"

problems=()
domain=$(required_setting FUNDPULSE_DOMAIN)
app=http://127.0.0.1:8080

curl -fsS --max-time 10 -o /dev/null "$app/actuator/health/readiness" 2>/dev/null \
    || problems+=("The application or its database does not answer")
curl -fsS --max-time 10 -o /dev/null "https://$domain/api/v1/market-data/status" 2>/dev/null \
    || problems+=("https://$domain does not answer")

# Certificates last 90 days or less and are renewed well before their end.
if ! echo | timeout 10 openssl s_client -connect "$domain:443" -servername "$domain" 2>/dev/null \
    | openssl x509 -noout -checkend $((7 * 86400)) > /dev/null 2>&1; then
    problems+=("The certificate ends within 7 days, or could not be read")
fi

used=$(df --output=pcent "$deploy_dir" | tail -n 1 | tr -dc 0-9)
((used < 85)) || problems+=("The disk is more than 85% full")

last_backup=$(cat "$state_dir/last-remote-backup" 2>/dev/null || echo 0)
(($(date +%s) - last_backup < 26 * 3600)) || problems+=("There is no backup outside the server from the last 26 hours")

errors=$(compose logs --no-log-prefix --since 5m web 2>/dev/null \
    | grep -c '"status":5' || true)
((errors < 20)) || problems+=("More than 20 requests failed in 5 minutes")

token=$(setting FUNDPULSE_ADMIN_TOKEN)
if [[ -n $token ]]; then
    # The token goes in by the input, so that it is not in the list of processes.
    if overview=$(curl -fsS --max-time 20 --config - "$app/api/v1/admin/overview" 2>/dev/null \
        <<< "header = \"Authorization: Bearer $token\""); then
        while IFS= read -r problem; do
            problems+=("$problem")
        done < <(jq -r '(.data // .).problems[] | "Data: \(.area) \(.code)"' <<< "$overview")
    else
        problems+=("The state of the data could not be read")
    fi
fi

now=
if ((${#problems[@]} > 0)); then
    now=$(printf '%s\n' "${problems[@]}" | sort)
fi
before=$(cat "$state_dir/problems" 2>/dev/null || true)
if [[ $now != "$before" ]]; then
    text="FundPulse ($domain): ${now:-All problems are solved}"
    echo "$text"
    alert=$(setting FUNDPULSE_ALERT_URL)
    # Remembered only when it was sent, so that a message that got lost is sent again.
    if [[ -z $alert ]] || jq -n --arg text "$text" '{text: $text}' \
        | curl -fsS --max-time 10 -o /dev/null -H 'Content-Type: application/json' --data-binary @- "$alert"; then
        printf '%s' "$now" > "$state_dir/problems"
    fi
fi

heartbeat=$(setting FUNDPULSE_HEARTBEAT_URL)
[[ -z $heartbeat ]] || curl -fsS --max-time 10 --retry 2 -o /dev/null "$heartbeat"
