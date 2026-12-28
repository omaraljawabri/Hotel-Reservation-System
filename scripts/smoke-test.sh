#!/usr/bin/env bash
# Percorre o fluxo completo no ambiente do Docker Compose: cadastro, login, reserva, pagamento e cancelamento.
set -Eeuo pipefail
trap 'echo "FALHOU: o comando da linha $LINENO retornou erro ou passou do tempo" >&2' ERR

cd "$(dirname "$0")/.."

for command in curl jq openssl; do
    command -v "$command" > /dev/null || { echo "Comando necessário não encontrado: $command" >&2; exit 1; }
done

[ -f .env ] || { echo "Arquivo .env não encontrado. Execute: cp .env.example .env" >&2; exit 1; }

env_value() {
    grep -E "^$1=" .env | tail -1 | cut -d= -f2- || true
}

API="http://localhost:8080/api/v1"
MAIL_API="http://localhost:1080/email"
WAIT_SECONDS="${WAIT_SECONDS:-120}"
ADMIN_EMAIL="$(env_value ADMIN_EMAIL)"
ADMIN_PASSWORD="$(env_value ADMIN_PASSWORD)"
REALM_URL="http://localhost:8081/realms/hotel-reservation"
CLIENT_ID="hotel-reservation-swagger"
CODE_VERIFIER="$(openssl rand -hex 32)"
CODE_CHALLENGE="$(printf %s "$CODE_VERIFIER" | openssl dgst -sha256 -binary | openssl base64 -A | tr '+/' '-_' | tr -d '=')"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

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

form_action() {
    grep -oE 'action="[^"]+"' | head -1 | cut -d'"' -f2 | sed 's/&amp;/\&/g' || true
}

# open_form COOKIES [PARÂMETRO]: abre a página do Keycloak e imprime o endereço de envio do formulário
open_form() {
    curl -sL --max-time 30 -b "$1" -c "$1" -G "$REALM_URL/protocol/openid-connect/auth" \
        -d client_id="$CLIENT_ID" -d response_type=code -d scope=openid ${2:+-d "$2"} \
        --data-urlencode redirect_uri="$REDIRECT_URI" \
        -d code_challenge="$CODE_CHALLENGE" -d code_challenge_method=S256 | form_action
}

# register E-MAIL SENHA: o Keycloak só pede a senha depois que o e-mail é confirmado
register() {
    local cookies="$WORK_DIR/register" action link
    action="$(open_form "$cookies" prompt=create)"
    [ -n "$action" ] || fail "o Keycloak não mostrou o formulário de cadastro"
    curl -sL --max-time 30 -o /dev/null -b "$cookies" -c "$cookies" "$action" \
        --data-urlencode email="$1" -d firstName=Smoke -d lastName=Test
    link="$(find_email "Verify email" | grep -oE 'http[^"]+action-token[^"]+' | head -1 | sed 's/&amp;/\&/g' || true)"
    [ -n "$link" ] || fail "o e-mail de confirmação não tem o link"
    action="$(curl -sL --max-time 30 -b "$cookies" -c "$cookies" "$link" | form_action)"
    [ -n "$action" ] || fail "o Keycloak não pediu a senha depois da confirmação do e-mail"
    curl -s --max-time 30 -o /dev/null -b "$cookies" -c "$cookies" "$action" \
        --data-urlencode password-new="$2" --data-urlencode password-confirm="$2"
}

# login E-MAIL SENHA: imprime o token de acesso
login() {
    local cookies action location code
    cookies="$(mktemp -p "$WORK_DIR")"
    action="$(open_form "$cookies")"
    [ -n "$action" ] || fail "o Keycloak não mostrou o formulário de login"
    location="$(curl -s --max-time 30 -o /dev/null -w '%{redirect_url}' -b "$cookies" -c "$cookies" "$action" \
        --data-urlencode username="$1" --data-urlencode password="$2")"
    code="$(grep -oE '[?&]code=[^&]+' <<< "$location" | cut -d= -f2 || true)"
    [ -n "$code" ] || fail "o login de $1 não retornou o código de autorização"
    curl -s --max-time 30 "$REALM_URL/protocol/openid-connect/token" -d grant_type=authorization_code \
        -d client_id="$CLIENT_ID" -d code="$code" -d code_verifier="$CODE_VERIFIER" \
        --data-urlencode redirect_uri="$REDIRECT_URI" | jq -er .access_token || fail "o login de $1 não retornou o token"
}

has_permission() {
    jq -Rr 'split(".")[1] | gsub("-"; "+") | gsub("_"; "/") | @base64d | fromjson | .realm_access.roles[]' <<< "$1" | grep -qx "$2"
}

create_room() {
    request 201 POST /room "$ADMIN_TOKEN" "$(jq -n --argjson hotel "$HOTEL_ID" --argjson number "$1" \
        '{roomNumber: $number, hotelId: $hotel, capacity: 2, type: "DOUBLE", status: "AVAILABLE", pricePerNight: 175.50, currency: "BRL"}')"
    jq -r .id <<< "$BODY"
}

create_reservation() {
    request 201 POST /reservation "$USER_TOKEN" "$(jq -n --argjson hotel "$HOTEL_ID" --argjson room "$1" \
        --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
        '{hotelId: $hotel, roomId: $room, checkInDate: $in, checkOutDate: $out}')"
    jq -r .id <<< "$BODY"
}

assert_reservation() {
    request 200 GET "/reservation/$1" "$USER_TOKEN"
    assert_field .status "$2" "status da reserva $1"
}

# wait_for_reservation RESERVA STATUS: o pagamento e o reembolso chegam à reserva por eventos
wait_for_reservation() {
    local deadline=$((SECONDS + 30))
    until request 200 GET "/reservation/$1" "$USER_TOKEN" && [ "$(jq -r .status <<< "$BODY")" = "$2" ]; do
        [ "$SECONDS" -lt "$deadline" ] || fail "a reserva $1 não ficou $2 em 30s: $BODY"
        sleep 1
    done
}

# assert_available QUARTO true|false: o hotel pode ter outros quartos, vindos dos dados de exemplo
assert_available() {
    request 200 GET "/reservation/available-rooms?hotelId=$HOTEL_ID&checkInDate=$CHECK_IN&checkOutDate=$CHECK_OUT" "$USER_TOKEN"
    assert_field "any(.[]; .id == $1)" "$2" "quarto $1 disponível"
}

[ -n "$ADMIN_EMAIL" ] && [ -n "$ADMIN_PASSWORD" ] || fail "defina ADMIN_EMAIL e ADMIN_PASSWORD no arquivo .env"

step "Aguardando o Keycloak e o gateway"
until curl -fs --max-time 5 -o /dev/null "$REALM_URL"; do
    [ "$SECONDS" -lt "$WAIT_SECONDS" ] || fail "o Keycloak não respondeu em ${WAIT_SECONDS}s"
    sleep 2
done

# O login usa o mesmo endereço de retorno do Swagger UI
until REDIRECT_URI="$(curl -fs --max-time 5 http://localhost:8080/v3/api-docs/swagger-config | jq -er .oauth2RedirectUrl)"; do
    [ "$SECONDS" -lt "$WAIT_SECONDS" ] || fail "o gateway não respondeu em ${WAIT_SECONDS}s"
    sleep 2
done

step "Cadastrando o usuário e confirmando a conta pelo e-mail"
register "$USER_EMAIL" "$USER_PASSWORD"
USER_TOKEN="$(login "$USER_EMAIL" "$USER_PASSWORD")"
has_permission "$USER_TOKEN" reservation:create || fail "o usuário cadastrado não tem a permissão reservation:create. Se o Keycloak já existia, execute ./scripts/update-keycloak-permissions.sh"
! has_permission "$USER_TOKEN" room:create || fail "o usuário cadastrado tem a permissão room:create"

step "Aguardando os serviços"
wait_for_route 200 GET /hotel/1 "$USER_TOKEN"
wait_for_route 200 GET /room/1 "$USER_TOKEN"
wait_for_route 200 GET /reservation/me "$USER_TOKEN"
wait_for_route 404 POST /payment/refund "$USER_TOKEN" '{"paymentId": 0, "reservationId": 0}'

step "Aguardando as chamadas entre os serviços"
wait_for_route 404 POST /reservation "$USER_TOKEN" "$(jq -n --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
    '{hotelId: 1, roomId: 0, checkInDate: $in, checkOutDate: $out}')"
wait_for_route 404 POST /payment "$USER_TOKEN" \
    '{"reservationId": 0, "paymentMethod": "CREDIT_CARD"}'

step "Conferindo a documentação"
for service in hotel payment reservation room; do
    curl -fs --max-time 10 "http://localhost:8080/v3/api-docs/$service-service" \
        | jq -e --arg path "/api/v1/$service" '.servers[0].url == "/" and any(.paths | keys[]; startswith($path))' > /dev/null \
        || fail "a documentação do $service-service não está disponível no gateway"
done

step "Conferindo as permissões"
[ "$(curl -s --max-time 10 -o /dev/null -w '%{http_code}' http://localhost:8080/actuator/prometheus)" = 404 ] || fail "as métricas estão acessíveis pela porta publicada do gateway"
request 401 GET /hotel/1
request 403 POST /hotel "$USER_TOKEN" '{}'
request 403 PUT /room "$USER_TOKEN" '{"id": 1, "status": "AVAILABLE"}'
request 403 PUT /reservation "$USER_TOKEN" '{"id": 1, "status": "CONFIRMED"}'
request 404 GET /reservation/1 "$USER_TOKEN"
request 400 POST /reservation "$USER_TOKEN" '{}'

step "Criando hotel e quartos com a conta de administração"
ADMIN_TOKEN="$(login "$ADMIN_EMAIL" "$ADMIN_PASSWORD")"
request 201 POST /hotel "$ADMIN_TOKEN" \
    '{"name": "Smoke Hotel", "country": "Brasil", "state": "GO", "city": "Goiânia", "status": "ACTIVE"}'
HOTEL_ID="$(jq -r .id <<< "$BODY")"
wait_for_route 404 POST /room "$ADMIN_TOKEN" '{"roomNumber": 1, "hotelId": 0, "capacity": 2, "type": "DOUBLE", "status": "AVAILABLE", "pricePerNight": 1, "currency": "BRL"}'
PAID_ROOM="$(create_room 101)"
CANCELLED_ROOM="$(create_room 102)"

step "Reservando e pagando"
request 404 POST /reservation "$USER_TOKEN" "$(jq -n --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
    '{hotelId: 0, roomId: 0, checkInDate: $in, checkOutDate: $out}')"
assert_available "$PAID_ROOM" true
TOTAL="$(jq -r --argjson room "$PAID_ROOM" '.[] | select(.id == $room) | .totalAmount' <<< "$BODY")"
PAID_RESERVATION="$(create_reservation "$PAID_ROOM")"
assert_reservation "$PAID_RESERVATION" PENDING
assert_available "$PAID_ROOM" false
request 400 POST /reservation "$USER_TOKEN" "$(jq -n --argjson hotel "$HOTEL_ID" --argjson room "$PAID_ROOM" \
    --arg in "$CHECK_IN" --arg out "$CHECK_OUT" '{hotelId: $hotel, roomId: $room, checkInDate: $in, checkOutDate: $out}')"
request 200 POST /payment "$USER_TOKEN" "$(jq -n --argjson reservation "$PAID_RESERVATION" \
    '{reservationId: $reservation, paymentMethod: "CREDIT_CARD"}')"
assert_field .amount "$TOTAL" "valor pago"
PAYMENT="$(jq -r .id <<< "$BODY")"
wait_for_reservation "$PAID_RESERVATION" CONFIRMED

step "Reservando e cancelando"
CANCELLED_RESERVATION="$(create_reservation "$CANCELLED_ROOM")"
assert_available "$CANCELLED_ROOM" false
request 200 POST "/reservation/cancel/$CANCELLED_RESERVATION" "$USER_TOKEN"
request 400 POST "/reservation/cancel/$CANCELLED_RESERVATION" "$USER_TOKEN"
assert_reservation "$CANCELLED_RESERVATION" CANCELLED
assert_available "$CANCELLED_ROOM" true

step "Listando as reservas"
request 200 GET /reservation/me "$USER_TOKEN"
assert_field '[.[] | select(.hotel.id == .hotelId and .room.id == .roomId)] | length' 2 "reservas com hotel e quarto"

step "Reembolsando"
request 200 POST /payment/refund "$USER_TOKEN" "$(jq -n --argjson payment "$PAYMENT" --argjson reservation "$PAID_RESERVATION" \
    '{paymentId: $payment, reservationId: $reservation}')"
wait_for_reservation "$PAID_RESERVATION" CANCELLED
assert_available "$PAID_ROOM" true

step "Conferindo os e-mails"
for subject in "Confirm reservation" "Payment confirmation" "Payment refund" "Cancel reservation"; do
    find_email "$subject" > /dev/null
done

step "Devolvendo uma mensagem com erro"
PENDING="$(./scripts/reprocess-dlt.sh)"
if grep -q '^==> expire-reservation-topic:' <<< "$PENDING"; then
    echo "    não conferido: já existem mensagens pendentes em expire-reservation-topic"
else
    jq -cn --arg email "$USER_EMAIL" --arg in "$CHECK_IN" --arg out "$CHECK_OUT" \
        '{firstName: "Smoke", lastName: "Test", email: $email, roomNumber: 101, hotelName: "Smoke Hotel", country: "Brasil",
          state: "GO", city: "Goiânia", checkInDate: $in, checkOutDate: $out, expiresAt: null}' \
        | sed "s/^/eventId:smoke-$PAID_RESERVATION-$RANDOM|$PAID_RESERVATION|/" \
        | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server localhost:9092 \
            --topic expire-reservation-topic-dlt --sync --reader-property parse.headers=true --reader-property parse.key=true \
            --reader-property headers.delimiter='|' --reader-property key.separator='|' 2> "$WORK_DIR/producer.log" || { cat "$WORK_DIR/producer.log" >&2; fail "a mensagem não foi enviada ao Kafka"; }
    ./scripts/reprocess-dlt.sh expire-reservation-topic > /dev/null
    find_email "Reservation expired" > /dev/null
fi

echo "OK: fluxo completo em ${SECONDS}s"
