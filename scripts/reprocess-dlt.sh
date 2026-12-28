#!/usr/bin/env bash
set -Eeuo pipefail
trap 'echo "FALHOU: o comando da linha $LINENO retornou erro" >&2' ERR

cd "$(dirname "$0")/.."

for command in docker jq; do
    command -v "$command" > /dev/null || { echo "Comando necessário não encontrado: $command" >&2; exit 1; }
done

TARGET="${1:-}"
GROUP="dlt-reprocess"
WORK_DIR="$(mktemp -d)"
trap 'rm -rf "$WORK_DIR"' EXIT

MARK="$RANDOM$RANDOM"
RECORD="@@RECORD-$MARK@@"$'\n'
FIELD="@@FIELD-$MARK@@"
HEADER="@@HEADER-$MARK@@"

kafka() {
    local tool="$1"
    shift
    docker compose exec -T kafka "/opt/kafka/bin/$tool.sh" --bootstrap-server localhost:9092 "$@"
}

list_returned() {
    kafka kafka-consumer-groups --describe --group "$GROUP" < /dev/null > "$WORK_DIR/group" 2>&1
    if ! grep -qE "^$GROUP |GroupIdNotFoundException" "$WORK_DIR/group"; then
        cat "$WORK_DIR/group" >&2
        echo "Não foi possível saber quais mensagens já foram devolvidas" >&2
        exit 1
    fi
    awk -v group="$GROUP" '$1 == group && $4 ~ /^[0-9]+$/ { print $2, $3, $4 }' "$WORK_DIR/group" > "$WORK_DIR/returned"
}

list_pending() {
    kafka kafka-get-offsets --topic '.+-dlt' --time earliest < /dev/null | tr ':' ' ' > "$WORK_DIR/earliest"
    kafka kafka-get-offsets --topic '.+-dlt' --time latest < /dev/null | tr ':' ' ' > "$WORK_DIR/latest"
    list_returned
    awk '{ position = $1 " " $2 }
        FILENAME ~ /latest$/ { if (start[position] + 0 < $3 + 0) print position, start[position] + 0, $3; next }
        $3 + 0 > start[position] + 0 { start[position] = $3 }' \
        "$WORK_DIR/earliest" "$WORK_DIR/returned" "$WORK_DIR/latest"
}

read_messages() {
    local count=$(($4 - $3))
    kafka kafka-console-consumer --topic "$1" --partition "$2" --offset "$3" --max-messages "$count" --timeout-ms 20000 \
        --formatter-property print.headers=true --formatter-property print.key=true \
        --formatter-property key.separator="$FIELD" --formatter-property headers.separator="$HEADER" \
        --formatter-property line.separator="$RECORD" < /dev/null 2> "$WORK_DIR/consumer.log" \
        | jq -cRs --arg record "$RECORD" --arg field "$FIELD" --arg header "$HEADER" '
            split($record)[:-1][] | split($field)
            | if length == 3 then . else error("mensagem em formato inesperado") end
            | {headers: (.[0] | split($header) | map(select(contains(":")) | index(":") as $i | {key: .[:$i], value: .[$i + 1:]}) | from_entries), key: .[1], value: .[2]}' \
        > "$WORK_DIR/messages"
    [ "$(wc -l < "$WORK_DIR/messages")" -eq "$count" ] || { cat "$WORK_DIR/consumer.log" >&2; echo "Nem todas as mensagens de $1 foram lidas. Nada foi devolvido" >&2; exit 1; }
}

show_messages() {
    jq -r '"    reserva \(.key), \(.headers["kafka_dlt-original-consumer-group"] // "consumidor desconhecido"): \(
        .headers["kafka_dlt-exception-cause-fqcn"] // .headers["kafka_dlt-exception-fqcn"] // "motivo desconhecido")"' "$WORK_DIR/messages"
}

return_messages() {
    jq -rs --arg field "$FIELD" --arg header "$HEADER" '
        reduce .[] as $message ([]; if any(.[]; .key == $message.key and .value == $message.value and .headers.eventId == $message.headers.eventId)
            then . else . + [$message] end)
        | .[]
        | (.headers | with_entries(select(.key | startswith("kafka_dlt-") | not)) + {reprocessed: "true"}
            | to_entries | map("\(.key):\(.value)") | join($header)) + $field + .key + $field + .value
        | gsub("[\r\n]+"; " ")' "$WORK_DIR/messages" > "$WORK_DIR/lines"
    kafka kafka-console-producer --topic "${1%-dlt}" --sync \
        --reader-property parse.headers=true --reader-property parse.key=true \
        --reader-property headers.delimiter="$FIELD" --reader-property key.separator="$FIELD" \
        --reader-property headers.separator="$HEADER" < "$WORK_DIR/lines"
    kafka kafka-consumer-groups --group "$GROUP" --topic "$1:$2" --reset-offsets --to-offset "$3" --execute < /dev/null > "$WORK_DIR/reset"
    list_returned
    grep -qxF "$1 $2 $3" "$WORK_DIR/returned" || {
        cat "$WORK_DIR/reset" >&2
        echo "As mensagens de $1 foram devolvidas, mas isso não ficou registrado. Elas continuam na lista de pendentes" >&2
        exit 1
    }
}

TOPICS="$(kafka kafka-topics --list < /dev/null)"
if ! grep -q -- '-dlt$' <<< "$TOPICS"; then
    echo "Nenhuma mensagem pendente"
    exit 0
fi
if [ -n "$TARGET" ] && [ "$TARGET" != --all ]; then
    TARGET="${TARGET%-dlt}"
    grep -qxF -- "$TARGET-dlt" <<< "$TOPICS" || { echo "$TARGET não tem mensagens com erro" >&2; exit 1; }
fi

list_pending > "$WORK_DIR/pending"
FOUND=false
while read -r topic partition start end <&3; do
    [ -z "$TARGET" ] || [ "$TARGET" = --all ] || [ "$topic" = "$TARGET-dlt" ] || continue
    FOUND=true
    echo "==> ${topic%-dlt}: $((end - start)) com erro"
    read_messages "$topic" "$partition" "$start" "$end"
    show_messages
    if [ -n "$TARGET" ]; then
        return_messages "$topic" "$partition" "$end"
        echo "    devolvidas ao tópico original"
    fi
done 3< "$WORK_DIR/pending"

if [ "$FOUND" = false ]; then
    echo "Nenhuma mensagem pendente"
elif [ -z "$TARGET" ]; then
    echo "Para devolver ao tópico original: ./scripts/reprocess-dlt.sh TÓPICO, ou --all para todos"
fi
