#!/usr/bin/env bash
# Aplica as permissões do arquivo do realm em um Keycloak que já foi importado, sem apagar os usuários.
# Pode ser executado mais de uma vez. Uso: ./scripts/update-keycloak-permissions.sh
set -Eeuo pipefail
trap 'echo "FALHOU: o comando da linha $LINENO retornou erro ou passou do tempo" >&2' ERR

cd "$(dirname "$0")/.."

for command in curl jq; do
    command -v "$command" > /dev/null || { echo "Comando necessário não encontrado: $command" >&2; exit 1; }
done

[ -f .env ] || { echo "Arquivo .env não encontrado. Execute: cp .env.example .env" >&2; exit 1; }

env_value() {
    grep -E "^$1=" .env | tail -1 | cut -d= -f2- || true
}

KEYCLOAK_URL="http://localhost:8081"
REALM_FILE="infra/keycloak/hotel-reservation-realm.json"
ADMIN_API="$KEYCLOAK_URL/admin/realms/$(jq -r .realm "$REALM_FILE")"

# A senha e o token não vão nos argumentos, para não aparecerem na lista de processos
TOKEN="$(env_value KEYCLOAK_ADMIN_PASSWORD | tr -d '\n' | curl -fsS --max-time 30 "$KEYCLOAK_URL/realms/master/protocol/openid-connect/token" \
    -d grant_type=password -d client_id=admin-cli --data-urlencode "username=$(env_value KEYCLOAK_ADMIN)" \
    --data-urlencode password@- | jq -er .access_token)" || { echo "Não foi possível entrar no Keycloak com KEYCLOAK_ADMIN" >&2; exit 1; }

# api MÉTODO CAMINHO [JSON]
api() {
    curl -fsS --max-time 30 -X "$1" -H @<(printf 'Authorization: Bearer %s' "$TOKEN") ${3:+-H "Content-Type: application/json" -d "$3"} "$ADMIN_API$2"
}

# roles_named JSON_COM_NOMES: imprime os papéis do realm com esses nomes, como a API os recebe
roles_named() {
    jq -c --argjson names "$1" '[.[] | select(.name as $name | $names | index($name)) | {id, name}]' <<< "$ROLES"
}

echo "==> Criando as permissões"
ROLES="$(api GET "/roles?max=1000")"
while read -r role; do
    if jq -e --arg name "$(jq -r .name <<< "$role")" 'any(.[]; .name == $name)' <<< "$ROLES" > /dev/null; then
        continue
    fi
    api POST /roles "$role"
    echo "    $(jq -r .name <<< "$role")"
done < <(jq -c '.roles.realm[] | select(.name | contains(":"))' "$REALM_FILE")
ROLES="$(api GET "/roles?max=1000")"

echo "==> Incluindo as permissões em USER e ADMIN"
for role in USER ADMIN; do
    names="$(jq -c --arg name "$role" '.roles.realm[] | select(.name == $name) | .composites.realm' "$REALM_FILE")"
    api POST "/roles/$role/composites" "$(roles_named "$names")"
done

echo "==> Atualizando os clientes e as contas de serviço"
while read -r mapping; do
    client="$(jq -r .client <<< "$mapping")"
    client_id="$(api GET "/clients?clientId=$client" | jq -er '.[0].id')"
    api POST "/clients/$client_id/scope-mappings/realm" "$(roles_named "$(jq -c .roles <<< "$mapping")")"
    names="$(jq -c --arg client "$client" '.users[] | select(.serviceAccountClientId == $client) | .realmRoles' "$REALM_FILE")"
    [ -n "$names" ] || continue
    user_id="$(api GET "/clients/$client_id/service-account-user" | jq -er .id)"
    api POST "/users/$user_id/role-mappings/realm" "$(roles_named "$names")"
done < <(jq -c '.scopeMappings[]' "$REALM_FILE")

if jq -e 'any(.[]; .name == "SERVICE")' <<< "$ROLES" > /dev/null; then
    echo "==> Removendo o papel SERVICE, substituído pelas permissões"
    api DELETE /roles/SERVICE
fi

echo "OK: suba a versão nova dos serviços, porque a anterior deixa de aceitar pagamentos. Um token já emitido só muda ao ser renovado, em até 5 minutos"
