#!/usr/bin/env bash
# Percorre o fluxo completo no ambiente do Docker Compose: cadastro, login, reserva, pagamento e cancelamento.
set -euo pipefail

cd "$(dirname "$0")/.."

for command in curl jq docker; do
    command -v "$command" > /dev/null || { echo "Comando necessário não encontrado: $command" >&2; exit 1; }
done

[ -f .env ] || { echo "Arquivo .env não encontrado. Execute: cp .env.example .env" >&2; exit 1; }

env_value() {
    grep -E "^$1=" .env | tail -1 | cut -d= -f2-
}

API="http://localhost:8080/api/v1"
MAIL_API="http://localhost:1080/email"
WAIT_SECONDS="${WAIT_SECONDS:-120}"
SYSTEM_EMAIL="$(env_value SYSTEM_TOKEN_EMAIL)"
SYSTEM_PASSWORD="$(env_value SYSTEM_TOKEN_PASSWORD)"
APP_BASE_URL="$(env_value APP_BASE_URL)"
APP_BASE_URL="${APP_BASE_URL:-http://localhost:8080}"

USER_EMAIL="smoke-$(date +%s)-$$@hotel-reservation.local"
USER_PASSWORD="smoke-password"
CHECK_IN="$(jq -rn 'now + 30 * 86400 | strftime("%Y-%m-%d")')"
CHECK_OUT="$(jq -rn 'now + 33 * 86400 | strftime("%Y-%m-%d")')"

STATUS=""
BODY=""

step() { echo "==> $1"; }

fail() {
    echo "FALHOU: $1" >&2
    exit 1
}

# send MÉTODO CAMINHO [TOKEN] [JSON]: preenche STATUS e BODY
send() {
    local args=(-s --max-time 30 -X "$1" -w $'\n%{http_code}') response
    [ -n "${3:-}" ] && args+=(-H "Authorization: Bearer $3")
    [ -n "${4:-}" ] && args+=(-H "Content-Type: application/json" -d "$4")
    response="$(curl "${args[@]}" "$API$2" || true)"
    STATUS="${response##*$'\n'}"
    BODY="${response%$'\n'*}"
}

# request STATUS_ESPERADO MÉTODO CAMINHO [TOKEN] [JSON]
request() {
    local expected="$1"
    shift
    send "$@"
    [ "$STATUS" = "$expected" ] || fail "$1 $2 respondeu $STATUS, esperado $expected. Resposta: $BODY"
}

assert_field() {
    local actual
    actual="$(jq -r "$1" <<< "$BODY")"
    [ "$actual" = "$2" ] || fail "$3: esperado $2, obtido $actual"
}

# wait_for_route STATUS_ESPERADO MÉTODO CAMINHO [TOKEN] [JSON]
wait_for_route() {
    local expected="$1" deadline=$((SECONDS + WAIT_SECONDS))
    shift
    until send "$@" && [ "$STATUS" = "$expected" ]; do
        [ "$SECONDS" -lt "$deadline" ] || fail "$1 $2 não respondeu $expected em ${WAIT_SECONDS}s (último status: $STATUS)"
        sleep 2
    done
}

# find_email ASSUNTO: imprime o HTML do e-mail recebido pelo usuário do teste
find_email() {
    local deadline=$((SECONDS + 30)) html
    while [ "$SECONDS" -lt "$deadline" ]; do
        html="$(curl -s --max-time 5 "$MAIL_API" | jq -r --arg to "$USER_EMAIL" --arg subject "$1" \
            '[.[] | select(.subject == $subject and any(.to[]; .address == $to))] | last | .html // empty' || true)"
        [ -n "$html" ] && { echo "$html"; return; }
        sleep 1
    done
    fail "e-mail \"$1\" não chegou para $USER_EMAIL"
}

login() {
    jq -n --arg email "$1" --arg password "$2" '{email: $email, password: $password}'
}

register() {
    jq -n --arg email "$1" --arg password "$2" --arg role "$3" \
        '{firstName: "Smoke", lastName: "Test", email: $email, password: $password, role: $role}'
}

create_room() {
    request 201 POST /room "$SYSTEM_TOKEN" "$(jq -n --argjson hotel "$HOTEL_ID" --argjson number "$1" \
        '{roomNumber: $number, hotelId: $hotel, capacity: 2, type: "DOUBLE", status: "AVAILABLE"}')"
    jq -r .id <<< "$BODY"
}

create_reservation() {
    request 201 POST /reservation "$USER_TOKEN" "$(jq -n --argjson hotel "$HOTEL_ID" --argjson room "$1" \
        --argjson user "$USER_ID" --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
        '{hotelId: $hotel, roomId: $room, userId: $user, checkInDate: $in, checkOutDate: $out}')"
    jq -r .id <<< "$BODY"
}

assert_reservation() {
    request 200 GET "/reservation/$1" "$USER_TOKEN"
    assert_field .status "$2" "status da reserva $1"
}

assert_room() {
    request 200 GET "/room/$1" "$USER_TOKEN"
    assert_field .status "$2" "status do quarto $1"
}

step "Aguardando o authentication-service"
wait_for_route 200 GET "/user/exists/$SYSTEM_EMAIL"

step "Cadastrando o usuário e confirmando a conta pelo e-mail"
request 201 POST /auth/register "" "$(register "$USER_EMAIL" "$USER_PASSWORD" USER)"
EMAIL_HTML="$(find_email "Account confirmation")"
CODE="$(grep -oE 'code=[0-9a-f-]{36}' <<< "$EMAIL_HTML" | head -1 | cut -d= -f2 || true)"
[ -n "$CODE" ] || fail "o e-mail de confirmação não tem o código"
grep -qF "$APP_BASE_URL/api/v1/auth/verify" <<< "$EMAIL_HTML" || fail "o link do e-mail não usa $APP_BASE_URL"
request 200 GET "/auth/verify?code=$CODE"
request 200 POST /auth/login "" "$(login "$USER_EMAIL" "$USER_PASSWORD")"
USER_TOKEN="$(jq -r .token <<< "$BODY")"
USER_ID="$(docker compose exec -T postgres-auth psql -U "$(env_value DB_USERNAME)" -d authentication-db -tAc \
    "SELECT id FROM tb_users WHERE email = '$USER_EMAIL'")"

step "Aguardando os demais serviços"
for service in hotel room reservation; do
    wait_for_route 200 GET "/$service/1" "$USER_TOKEN"
done
wait_for_route 404 POST /payment/refund "$USER_TOKEN" '{"paymentId": 0, "reservationId": 0}'

step "Criando hotel e quartos com a conta de sistema"
send GET "/user/exists/$SYSTEM_EMAIL"
if [ "$BODY" != "true" ]; then
    request 201 POST /auth/register "" "$(register "$SYSTEM_EMAIL" "$SYSTEM_PASSWORD" ADMIN)"
    request 200 POST "/user/validate/$SYSTEM_EMAIL"
fi
request 200 POST /auth/login "" "$(login "$SYSTEM_EMAIL" "$SYSTEM_PASSWORD")"
SYSTEM_TOKEN="$(jq -r .token <<< "$BODY")"
request 201 POST /hotel "$SYSTEM_TOKEN" \
    '{"name": "Smoke Hotel", "country": "Brasil", "state": "GO", "city": "Goiânia", "status": "ACTIVE"}'
HOTEL_ID="$(jq -r .id <<< "$BODY")"
request 404 POST /room "$SYSTEM_TOKEN" '{"roomNumber": 1, "hotelId": 0, "capacity": 2, "type": "DOUBLE", "status": "AVAILABLE"}'
PAID_ROOM="$(create_room 101)"
CANCELLED_ROOM="$(create_room 102)"

step "Reservando e pagando"
request 404 POST /reservation "$USER_TOKEN" "$(jq -n --argjson user "$USER_ID" --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
    '{hotelId: 0, roomId: 0, userId: $user, checkInDate: $in, checkOutDate: $out}')"
PAID_RESERVATION="$(create_reservation "$PAID_ROOM")"
assert_reservation "$PAID_RESERVATION" PENDING
assert_room "$PAID_ROOM" RESERVED
request 200 POST /payment "$USER_TOKEN" "$(jq -n --argjson reservation "$PAID_RESERVATION" \
    '{reservationId: $reservation, amount: 350.00, currency: "BRL", paymentMethod: "CREDIT_CARD"}')"
assert_reservation "$PAID_RESERVATION" CONFIRMED
assert_room "$PAID_ROOM" OCCUPIED

step "Reservando e cancelando"
CANCELLED_RESERVATION="$(create_reservation "$CANCELLED_ROOM")"
request 200 POST "/reservation/cancel/$CANCELLED_RESERVATION/$USER_ID" "$USER_TOKEN"
assert_reservation "$CANCELLED_RESERVATION" CANCELLED
assert_room "$CANCELLED_ROOM" AVAILABLE

step "Conferindo os e-mails"
for subject in "Confirm reservation" "Payment confirmation" "Cancel reservation"; do
    find_email "$subject" > /dev/null
done

echo "OK: fluxo completo em ${SECONDS}s"
