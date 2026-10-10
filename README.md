# ClinicBook

Sistema de agendamento e lembretes por e-mail para clínicas. Cada clínica tem sua página pública de agendamento, seus serviços, profissionais e horários de trabalho; o cliente agenda sem login e cancela por um link.

## Escopo

**Dentro:** cadastro da clínica, serviços, profissionais e horários de trabalho, página pública de agendamento, cancelamento por link e lembretes por e-mail.

**Fora (por enquanto):** pagamentos, SMS e prontuários.

## Dados pessoais e privacidade

O sistema **não trata dados de saúde**. De propósito, guarda apenas:

| Dado | Onde |
|---|---|
| Nome, e-mail e telefone do cliente | `clients` |
| Horário da consulta (início e fim), serviço e profissional | `appointments` |
| E-mail e hash da senha de quem opera a clínica | `users` |

Consequências para quem for evoluir o projeto:

- **Não adicione** campos de queixa, sintomas, diagnóstico, observações clínicas, anexos ou histórico médico. Isso exige outro nível de proteção (LGPD, dados sensíveis) e está fora de escopo.
- O **nome do serviço** aparece na consulta e no e-mail. Evite nomes que revelem condição de saúde (prefira "Consulta" a "Tratamento de X"), porque o e-mail trafega por terceiros.
- O e-mail de lembrete contém nome, serviço, profissional, horário e o link de cancelamento. O link é um token aleatório de 256 bits: **quem tem o link cancela a consulta**, então ele não deve ser compartilhado.
- Senhas são guardadas com BCrypt. Nenhum dado pessoal vai para logs.

## Stack

Java 21, Spring Boot 3.4, Spring Security com JWT (jjwt), Spring Data JPA, PostgreSQL 16, Flyway, springdoc (Swagger), Spring Mail, JUnit 5, Mockito e Testcontainers. Execução com Docker Compose.

## Como rodar

```bash
cp .env.example .env        # preencha JWT_SECRET, DB_PASSWORD e as credenciais do Mailtrap
docker compose up --build
```

- **Painel da clínica:** <http://localhost:8080/painel> (cadastre a clínica na primeira tela ou entre com a conta do dono)
- API: <http://localhost:8080>
- Swagger: <http://localhost:8080/swagger-ui.html>
- Página pública de uma clínica: `http://localhost:8080/c/{slug}`

Para rodar só o banco e a aplicação pelo Maven:

```bash
docker compose up -d db
./mvnw spring-boot:run
```

### E-mails (Mailtrap)

Em `.env`, use as credenciais SMTP do seu inbox no Mailtrap (`MAIL_USERNAME` e `MAIL_PASSWORD`). Nada é entregue de verdade: tudo cai no inbox do Mailtrap. Para um serviço real depois, basta trocar `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` e `MAIL_FROM`, sem mudar código.

Os testes automatizados **não** usam o Mailtrap: o `JavaMailSender` é substituído por um mock.

## Testes

```bash
./mvnw test
```

- Testes unitários (JUnit 5 + Mockito): cálculo de disponibilidade, transições de status e JWT.
- `BookingFlowTest` sobe um PostgreSQL real com Testcontainers e cobre: agendar, conflito de horário, reservas concorrentes, cancelamento por link, envio de lembretes, isolamento entre clínicas e autenticação. **Precisa de Docker**; sem Docker ele é pulado.

## Painel da clínica

Interface web em `/painel` (arquivos estáticos em `src/main/resources/static/painel.*`, JavaScript puro, sem etapa de build):

- **Agenda** por dia, com filtro por profissional; cancelar, marcar como concluída ou falta.
- **Serviços** e **Profissionais** (dono): cadastro, edição, remoção e editor de horários de trabalho por dia da semana.
- **Folgas e bloqueios**, com aviso quando o bloqueio cobre consultas já agendadas.
- **Equipe** (dono): criar e remover atendentes.

Os horários aparecem no fuso da clínica (a API continua em UTC). O token JWT fica em `sessionStorage` (some ao fechar a aba) e todo texto vindo da API é inserido como texto, nunca como HTML. Esconder botões por perfil é só conveniência: quem autoriza é o servidor.

## Modelo de dados

Todas as tabelas levam `clinic_id`. Instantes (`start_at`, `end_at`, `send_at`...) são `timestamptz`, armazenados em UTC. Os **horários de trabalho** são hora local da clínica (`working_hours.start_time`/`end_time`, com `day_of_week` ISO: 1 = segunda ... 7 = domingo) e são convertidos para UTC usando `clinics.timezone`, o que mantém o expediente correto em mudanças de horário de verão.

Tabelas: `clinics`, `users`, `services`, `professionals`, `working_hours`, `time_off`, `clients`, `appointments`, `reminders`. Migrações em [src/main/resources/db/migration](src/main/resources/db/migration).

Um profissional nunca tem duas consultas `SCHEDULED` sobrepostas: além de checar a disponibilidade, o banco garante isso com uma *exclusion constraint* (`btree_gist`), então reservas simultâneas do mesmo horário resultam em uma criada e as demais com `409`.

## API

Painel (header `Authorization: Bearer <jwt>`; o `clinic_id` vem do token, nunca da requisição):

| Método | Rota | Perfil |
|---|---|---|
| POST | `/api/auth/register-clinic` | público |
| POST | `/api/auth/login` | público |
| GET/POST/PUT/DELETE | `/api/services`, `/api/services/{id}` | leitura: qualquer; escrita: dono |
| GET/POST/PUT/DELETE | `/api/professionals`, `/api/professionals/{id}` | leitura: qualquer; escrita: dono |
| PUT | `/api/professionals/{id}/working-hours` | dono |
| GET | `/api/appointments?from=&to=` (ISO-8601 UTC, máx. 93 dias) | dono, atendente |
| PATCH | `/api/appointments/{id}/status` | dono, atendente |
| GET/POST | `/api/time-off` (`GET` exige `from` e `to`; `professionalId` opcional) | dono, atendente |
| DELETE | `/api/time-off/{id}` | dono, atendente |
| GET/POST | `/api/users` (POST cria atendente: `email` e `password`) | dono |
| DELETE | `/api/users/{id}` (só atendentes) | dono |

Público (sem login):

| Método | Rota |
|---|---|
| GET | `/api/public/{slug}` e `/api/public/{slug}/services` |
| GET | `/api/public/{slug}/professionals` |
| GET | `/api/public/{slug}/availability?serviceId=&professionalId=&date=YYYY-MM-DD` |
| POST | `/api/public/{slug}/appointments` |
| DELETE | `/api/public/appointments/{cancelToken}` |

Regras:

- `DELETE` de serviço/profissional é lógico (`active = false`), para preservar o histórico de consultas.
- Status: `SCHEDULED` pode ir para `CANCELLED`, `COMPLETED` ou `NO_SHOW`; os demais são finais. `COMPLETED` e `NO_SHOW` só depois do início da consulta.
- Disponibilidade: janelas do dia, em passos de 15 min, menos consultas agendadas e folgas (`time_off`), com antecedência mínima de 60 min e até 180 dias à frente (`app.booking.*` em `application.yml`).
- Qualquer profissional pode atender qualquer serviço (ainda não existe vínculo serviço-profissional).
- Cancelar pelo link é idempotente e cancela os lembretes pendentes.

## Proteção contra abuso

- **Limite por IP** (Bucket4j, em memória) nas rotas sem login, em categorias independentes: agendar (10/hora), cancelar (20/hora), consultar (120/min) e `/api/auth` (10/min). Excedido: `429` com `Retry-After`. Ajuste em `app.rate-limit.*`.
- **Atrás de um proxy** (nginx, load balancer), todas as requisições chegam com o IP do proxy. Defina `RATE_LIMIT_TRUST_FORWARDED_FOR=true` **somente** se o proxy for confiável e sobrescrever o `X-Forwarded-For`; caso contrário, qualquer cliente forja o header e foge do limite.
- O estado do limite fica na memória de cada instância: com várias instâncias, o limite efetivo é multiplicado por elas.
- **Limite por cliente:** cada e-mail pode ter no máximo 3 consultas futuras agendadas por clínica (`app.booking.max-active-per-client`), o que impede lotar a agenda mesmo trocando de IP. Excedido: `429`.
- Folgas (`time_off`) criadas sobre consultas já agendadas **não cancelam** as consultas; a resposta informa `conflictingAppointments` para a clínica tratar.

## Lembretes

Ao agendar, são criados dois registros em `reminders`: `CONFIRMATION` (enviado já) e `REMINDER_24H` (24h antes, se ainda houver tempo). Um job a cada 30 s envia os vencidos. Cada lote é travado com `FOR UPDATE SKIP LOCKED`, então rodar várias instâncias não duplica e-mails. Se o envio falhar, tenta de novo com espera crescente (5, 10 min) e marca `FAILED` na 3ª falha. Consulta cancelada ou já iniciada não recebe lembrete.

## Limitações conhecidas

- O JWT é stateless: remover um atendente impede novos logins, mas o token já emitido continua válido até expirar (`JWT_EXPIRATION_MINUTES`, padrão 480). Reduza o prazo se isso for um risco para você.
- Sem CAPTCHA nos endpoints públicos.
- O link de cancelamento aponta para uma página (`/cancelar.html`) que pede confirmação e então chama o `DELETE`.
- Sem recuperação de senha.
- O painel não tem teste automatizado de interface; foi verificado manualmente num navegador (Chrome) e o JS não passa por lint.
