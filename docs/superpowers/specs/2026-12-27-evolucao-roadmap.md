# Roadmap de evolução do Hotel Reservation System

Data: 2026-12-27 · Status: aprovado

## Intenção

Projeto criado em janeiro de 2025. O objetivo é evoluí-lo para o nível técnico atual do autor, preservando a proposta (microserviços com Spring Cloud) e o histórico do repositório.

**Metas**
- Sistema seguro, com regra de reserva correta e serviços autônomos.
- Stack com suporte ativo.
- Qualquer pessoa consegue clonar e subir o projeto com Docker.

**Fora do escopo**
- Reescrever do zero ou virar monólito.
- Frontend, gateway de pagamento real, Kubernetes e deploy em nuvem.

**Seria um fracasso se** o sistema ficasse quebrado entre etapas, ou se uma tecnologia entrasse sem resolver um problema do projeto.

## Diagnóstico

| Área | Problema |
|---|---|
| Ambiente | Com as imagens `latest`, Postgres e Kafka falham ao iniciar com a configuração atual (testado) |
| Configuração | Segredos versionados; 14 URLs fixas no código Java; configuração duplicada entre Config Server e compose |
| Segurança | Cadastro público aceita `role: ADMIN`; `/user/validate/{email}` ativa contas sem token; sem checagem de dono em reservas e pagamentos; `PUT /reservation` permite confirmar sem pagar |
| Domínio | Quarto tem status único, sem considerar datas; job periódico libera quartos de reservas antigas mesmo que já reservados de novo |
| Consistência | Pagamento atualiza reserva e quarto por HTTP em sequência; eventos são enviados antes do commit |
| Acoplamento | Chamadas internas passam pelo gateway e ignoram o Eureka; sem circuit breaker; serviços se autenticam como usuário admin |
| Qualidade | Só testes `contextLoads`; sem CI; classes copiadas entre serviços |
| Versões | Spring Boot 3.4 e Spring Cloud 2024.0 sem suporte gratuito desde 2025-12-31 |

## Abordagens consideradas

| | Descrição | Contrapartida |
|---|---|---|
| A | Corrigir sem mudar a arquitetura | Menor risco, mas mantém a inconsistência entre reserva e pagamento |
| **B (escolhida)** | Corrigir e depois evoluir o fluxo principal para eventos | Mais trabalho, em troca de resolver o ponto mais frágil |
| C | Reescrever do zero | Mais simples para o domínio, mas perde a proposta e o histórico |

## Decisões tomadas

- **Eureka, Config Server e Gateway ficam.** Continuam mantidos e são a proposta do projeto.
- **OpenFeign sai**, substituído por HTTP Service Clients. O Feign só recebe correções.
- **Keycloak assume a identidade** e o `authentication-service` é removido. Nome e e-mail vêm do token e ficam gravados na reserva.
- **A atualização de versões vem cedo**, para não escrever código novo sobre versões sem suporte.

## Etapas

Cada etapa tem design e plano próprios, termina com o sistema funcionando e gera ao menos um PR.

| # | Etapa | Entrega | Pronta quando |
|---|---|---|---|
| 1 | Ambiente | `.env`, versões fixas, compose único, build local, teste de fumaça | Um clone novo sobe com um comando e o fluxo completo passa |
| 2 | Base | POM pai, Boot 4.2, Cloud 2026.0, Testcontainers, CI, Actuator | CI verde e fluxo da etapa 1 ainda passa |
| 3 | Identidade | Keycloak, papéis, checagem de dono, credencial por serviço, saída do `authentication-service` | Usuário não acessa dados alheios nem vira admin; não há segredo JWT compartilhado |
| 4 | Comunicação | Chamadas diretas via Eureka, HTTP Service Clients, timeouts e circuit breaker | Serviços se falam com o gateway fora do ar |
| 5 | Reserva | Disponibilidade por datas no `reservation-service`, fim do status de ocupação no quarto e do job | Duas reservas simultâneas para o mesmo período: só uma passa |
| 6 | Eventos | Reserva e pagamento via Kafka, outbox, consumidores idempotentes, compensação | Queda de um serviço no meio do fluxo não deixa dados inconsistentes |
| 7 | Acabamento | Tracing, métricas, README com decisões de arquitetura | Uma reserva pode ser seguida de ponta a ponta |

## Questões para o design de cada etapa

- **2:** quanto código comum justifica uma biblioteca compartilhada. A maior parte da duplicação de segurança some na etapa 3.
- **3:** migração do id de usuário (número para UUID) e dos dados de exemplo. As senhas de exemplo estão em texto puro, então esses usuários nunca conseguiram fazer login.
- **5:** como garantir a exclusão de períodos sobrepostos. Candidata: exclusion constraint do PostgreSQL.
- **6:** outbox com polling ou CDC; por quanto tempo uma reserva não paga segura o quarto.
