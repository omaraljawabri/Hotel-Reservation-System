# ADR 0012: Pacotes organizados por camada

- **Status:** aceita
- **Data:** 28/12/2026

## Contexto

Cada serviço tinha até treze pacotes na raiz, como `controllers`, `dtos`, `kafka` e `utils`. Os nomes mudavam entre os serviços (`service` em um, `services` em outro), e `utils` guardava enums. Era preciso conhecer cada serviço para saber onde procurar.

## Decisão

Todos os serviços usam as mesmas camadas. O serviço só cria as que precisa.

| Pacote | Conteúdo |
|---|---|
| `application` | `controller` e `dto`, com `request` e `response` |
| `domain` | `service`, com as regras de negócio |
| `persistence` | `entity`, `repository`, `specification` e `filter` |
| `client` | Clientes HTTP, em um pacote por serviço chamado |
| `messaging` | Produtores e consumidores do Kafka, em um pacote por assunto, e a configuração deles |
| `configuration` | As outras configurações do Spring, com a segurança em `security` |
| `shared` | `enums`, `exception` e `mapper` |

Os testes de integração ficam em `integration/endpoint`, quando chamam a API, e em `integration/internal`, nos outros casos. A classe que inicia os contêineres fica em `testcontainer`.

## Alternativas

| Alternativa | Por que não |
|---|---|
| Manter os pacotes na raiz | A lista cresce a cada tipo novo de classe, e cada serviço acaba com a sua |
| Um pacote por funcionalidade | Cada serviço já tem uma só funcionalidade, então a divisão repetiria o próprio serviço |

## Consequências

- Quem conhece um serviço encontra o que procura nos outros
- O `target` de uma compilação anterior guarda as classes nos pacotes antigos. Depois de atualizar, é preciso executar `./mvnw clean`
- O nome da classe gravado pelo MongoDB nas notificações antigas deixa de existir. O Spring Data o ignora e usa o tipo do repositório
