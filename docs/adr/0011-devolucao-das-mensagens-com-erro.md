# ADR 0011: Devolução das mensagens com erro por script

- **Status:** aceita
- **Data:** 28/12/2026

## Contexto

A mensagem que falha por uma hora, ou que não pode ser lida, vai para o tópico `<tópico>-dlt`. Não havia como tratá-la sem montar os comandos do Kafka à mão.

## Decisão

Um script mostra as mensagens pendentes e as devolve ao tópico original, com o mesmo `eventId`. Quem o executa decide quando, depois de corrigir a causa.

- O grupo de consumo `dlt-reprocess` guarda o que já foi devolvido, por 30 dias
- A mensagem que falhou em mais de um consumidor é devolvida uma vez só
- Uma mensagem só é marcada como devolvida depois que o Kafka confirma o recebimento

## Alternativas

| Alternativa | Por que não |
|---|---|
| Devolver automaticamente | A mensagem já foi tentada por uma hora. Sem corrigir a causa, ela falharia de novo, em ciclo |
| Um endpoint em cada serviço | Exigiria código repetido em três serviços e uma permissão nova, para uma operação rara |

## Consequências

- Todos os consumidores do tópico recebem a mensagem de novo, e não só o que falhou. Quem já a processou ignora a repetição
- O script precisa de acesso ao contêiner do Kafka
- O Kafka guarda a mensagem por pelo menos 7 dias. Depois disso, ela pode ser apagada sem ter sido devolvida
