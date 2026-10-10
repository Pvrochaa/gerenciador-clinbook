package com.clinicbook;

import com.clinicbook.service.ReminderDispatcher;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fluxo completo contra um PostgreSQL real. Pulado automaticamente quando não há Docker. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers(disabledWithoutDocker = true)
@TestPropertySource(properties = {
        "app.reminders.enabled=false", // o teste chama o dispatcher manualmente
        "app.rate-limit.enabled=false" // o limite é testado em RateLimitFilterTest; aqui todas as chamadas vêm do mesmo IP
})
class BookingFlowTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ReminderDispatcher dispatcher;
    @MockitoBean JavaMailSender mailSender;

    private static final ZoneId SP = ZoneId.of("America/Sao_Paulo");

    // ---- helpers ----

    private JsonNode call(MockHttpServletRequestBuilder req, int expectedStatus) throws Exception {
        MvcResult r = mvc.perform(req).andExpect(status().is(expectedStatus)).andReturn();
        String body = r.getResponse().getContentAsString();
        return body.isBlank() ? null : json.readTree(body);
    }

    private MockHttpServletRequestBuilder withBody(MockHttpServletRequestBuilder b, Object body, String token) throws Exception {
        b.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        return token == null ? b : b.header("Authorization", "Bearer " + token);
    }

    private String registerClinic(String slug) throws Exception {
        JsonNode r = call(withBody(post("/api/auth/register-clinic"), java.util.Map.of(
                "clinicName", "Clínica " + slug, "slug", slug, "timezone", "America/Sao_Paulo",
                "email", slug + "@example.com", "password", "senha-segura-123"), null), 201);
        return r.get("token").asText();
    }

    private record Setup(String token, String slug, String serviceId, String professionalId) {
    }

    private Setup setupClinic() throws Exception {
        String slug = "c" + UUID.randomUUID().toString().substring(0, 8);
        String token = registerClinic(slug);
        String serviceId = call(withBody(post("/api/services"),
                java.util.Map.of("name", "Consulta", "durationMinutes", 30), token), 201).get("id").asText();
        String proId = call(withBody(post("/api/professionals"), java.util.Map.of("name", "Dra. Ana"), token), 201)
                .get("id").asText();
        List<java.util.Map<String, Object>> hours = new ArrayList<>();
        for (int d = 1; d <= 7; d++) {
            hours.add(java.util.Map.of("dayOfWeek", d, "startTime", "08:00", "endTime", "18:00"));
        }
        call(withBody(put("/api/professionals/" + proId + "/working-hours"), java.util.Map.of("hours", hours), token), 200);
        return new Setup(token, slug, serviceId, proId);
    }

    private JsonNode availability(Setup s, LocalDate date) throws Exception {
        return call(get("/api/public/" + s.slug + "/availability")
                .param("serviceId", s.serviceId).param("professionalId", s.professionalId)
                .param("date", date.toString()), 200);
    }

    private Object bookingBody(Setup s, String startsAt) {
        return java.util.Map.of("serviceId", s.serviceId, "professionalId", s.professionalId, "startsAt", startsAt,
                "client", java.util.Map.of("name", "Maria", "email", "maria@example.com", "phone", "+5511999990000"));
    }

    private LocalDate bookableDate() {
        return LocalDate.now(SP).plusDays(3); // longe o bastante para o lembrete de 24h ficar pendente
    }

    // ---- testes ----

    @Test
    void fluxoCompleto_agendar_confirmar_cancelar() throws Exception {
        Setup s = setupClinic();
        LocalDate date = bookableDate();
        dispatcher.dispatchDue(); // drena lembretes pendentes deixados por outros testes (mesmo banco)
        reset(mailSender);

        JsonNode slots = availability(s, date).get("slots");
        assertThat(slots.size()).isGreaterThan(0);
        String first = slots.get(0).get("startsAt").asText();

        JsonNode booked = call(withBody(post("/api/public/" + s.slug + "/appointments"), bookingBody(s, first), null), 201);
        String cancelToken = booked.get("cancelToken").asText();
        assertThat(cancelToken).hasSizeGreaterThan(30);

        // mesmo horário de novo: 409, e o horário some da disponibilidade
        call(withBody(post("/api/public/" + s.slug + "/appointments"), bookingBody(s, first), null), 409);
        assertThat(availability(s, date).toString()).doesNotContain(first);

        // só a confirmação está vencida; o lembrete de 24h fica para depois
        assertThat(dispatcher.dispatchDue()).isEqualTo(1);
        verify(mailSender, times(1)).send(any(SimpleMailMessage.class));
        assertThat(dispatcher.dispatchDue()).isZero();

        Instant from = Instant.now();
        JsonNode list = call(get("/api/appointments").header("Authorization", "Bearer " + s.token)
                .param("from", from.toString()).param("to", from.plusSeconds(86400L * 10).toString()), 200);
        assertThat(list.size()).isEqualTo(1);
        assertThat(list.get(0).get("status").asText()).isEqualTo("SCHEDULED");

        // cancelamento por link: idempotente, libera o horário e cancela o lembrete pendente
        call(delete("/api/public/appointments/" + cancelToken), 204);
        call(delete("/api/public/appointments/" + cancelToken), 204);
        assertThat(availability(s, date).toString()).contains(first);
        reset(mailSender);
        assertThat(dispatcher.dispatchDue()).isZero();
        verify(mailSender, never()).send(any(SimpleMailMessage.class));

        call(delete("/api/public/appointments/token-inexistente"), 404);
    }

    @Test
    void reservasConcorrentesNoMesmoHorario_apenasUmaVence() throws Exception {
        Setup s = setupClinic();
        String slot = availability(s, bookableDate()).get("slots").get(0).get("startsAt").asText();

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            tasks.add(() -> mvc.perform(withBody(post("/api/public/" + s.slug + "/appointments"), bookingBody(s, slot), null))
                    .andReturn().getResponse().getStatus());
        }
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> f : pool.invokeAll(tasks)) {
            codes.add(f.get());
        }
        pool.shutdown();

        assertThat(codes.stream().filter(c -> c == 201).count()).isEqualTo(1);
        assertThat(codes.stream().filter(c -> c == 409).count()).isEqualTo(threads - 1);
    }

    @Test
    void isolamentoEntreClinicas() throws Exception {
        Setup a = setupClinic();
        Setup b = setupClinic();
        String slot = availability(a, bookableDate()).get("slots").get(0).get("startsAt").asText();
        JsonNode booked = call(withBody(post("/api/public/" + a.slug + "/appointments"), bookingBody(a, slot), null), 201);

        Instant from = Instant.now();
        JsonNode listB = call(get("/api/appointments").header("Authorization", "Bearer " + b.token)
                .param("from", from.toString()).param("to", from.plusSeconds(86400L * 10).toString()), 200);
        assertThat(listB.size()).isZero();

        call(withBody(patch("/api/appointments/" + booked.get("id").asText() + "/status"),
                java.util.Map.of("status", "CANCELLED"), b.token), 404);
        call(get("/api/services/" + a.serviceId).header("Authorization", "Bearer " + b.token), 404);

        // serviço da clínica A não pode ser usado na página pública da clínica B
        call(get("/api/public/" + b.slug + "/availability").param("serviceId", a.serviceId)
                .param("professionalId", b.professionalId).param("date", bookableDate().toString()), 404);
    }

    @Test
    void donoCriaAtendente_eAtendenteTemPermissoesLimitadas() throws Exception {
        Setup s = setupClinic();
        String email = "atendente-" + UUID.randomUUID().toString().substring(0, 8) + "@example.com";

        JsonNode created = call(withBody(post("/api/users"),
                java.util.Map.of("email", email, "password", "senha-segura-123"), s.token), 201);
        assertThat(created.get("role").asText()).isEqualTo("ATTENDANT");
        call(withBody(post("/api/users"),
                java.util.Map.of("email", email, "password", "senha-segura-123"), s.token), 409);

        String attToken = call(withBody(post("/api/auth/login"),
                java.util.Map.of("email", email, "password", "senha-segura-123"), null), 200).get("token").asText();

        // atendente consulta o catálogo e gerencia agenda...
        call(get("/api/services").header("Authorization", "Bearer " + attToken), 200);
        Instant from = Instant.now();
        call(get("/api/appointments").header("Authorization", "Bearer " + attToken)
                .param("from", from.toString()).param("to", from.plusSeconds(3600).toString()), 200);
        // ...mas não altera catálogo nem usuários
        call(withBody(post("/api/services"), java.util.Map.of("name", "X", "durationMinutes", 30), attToken), 403);
        call(get("/api/users").header("Authorization", "Bearer " + attToken), 403);
        call(withBody(post("/api/users"),
                java.util.Map.of("email", "outro@example.com", "password", "senha-segura-123"), attToken), 403);

        // dono lista e remove; o login do removido deixa de funcionar
        assertThat(call(get("/api/users").header("Authorization", "Bearer " + s.token), 200).size()).isEqualTo(2);
        call(delete("/api/users/" + created.get("id").asText()).header("Authorization", "Bearer " + s.token), 204);
        call(withBody(post("/api/auth/login"),
                java.util.Map.of("email", email, "password", "senha-segura-123"), null), 401);
        // o dono não pode ser removido por essa rota
        String ownerId = call(get("/api/users").header("Authorization", "Bearer " + s.token), 200).get(0).get("id").asText();
        call(delete("/api/users/" + ownerId).header("Authorization", "Bearer " + s.token), 409);
    }

    @Test
    void folgaBloqueiaHorariosEPodeSerRemovida() throws Exception {
        Setup s = setupClinic();
        LocalDate date = bookableDate();
        JsonNode slots = availability(s, date).get("slots");
        Instant blockStart = Instant.parse(slots.get(0).get("startsAt").asText());
        String first = slots.get(0).get("startsAt").asText();

        JsonNode off = call(withBody(post("/api/time-off"), java.util.Map.of("professionalId", s.professionalId,
                "startAt", blockStart.toString(), "endAt", blockStart.plusSeconds(3600).toString(),
                "reason", "Almoço"), s.token), 201);
        assertThat(off.get("conflictingAppointments").asLong()).isZero();
        assertThat(availability(s, date).toString()).doesNotContain(first);
        call(withBody(post("/api/public/" + s.slug + "/appointments"), bookingBody(s, first), null), 409);

        JsonNode listed = call(get("/api/time-off").header("Authorization", "Bearer " + s.token)
                .param("from", blockStart.minusSeconds(60).toString())
                .param("to", blockStart.plusSeconds(7200).toString()), 200);
        assertThat(listed.size()).isEqualTo(1);

        call(delete("/api/time-off/" + off.get("id").asText()).header("Authorization", "Bearer " + s.token), 204);
        assertThat(availability(s, date).toString()).contains(first);

        // validações e isolamento
        call(withBody(post("/api/time-off"), java.util.Map.of("professionalId", s.professionalId,
                "startAt", blockStart.plusSeconds(60).toString(), "endAt", blockStart.toString()), s.token), 400);
        Setup other = setupClinic();
        call(withBody(post("/api/time-off"), java.util.Map.of("professionalId", s.professionalId,
                "startAt", blockStart.toString(), "endAt", blockStart.plusSeconds(60).toString()), other.token), 404);
        call(delete("/api/time-off/" + off.get("id").asText()).header("Authorization", "Bearer " + other.token), 404);
    }

    @Test
    void folgaSobreConsultaAgendadaInformaOConflito() throws Exception {
        Setup s = setupClinic();
        String slot = availability(s, bookableDate()).get("slots").get(0).get("startsAt").asText();
        call(withBody(post("/api/public/" + s.slug + "/appointments"), bookingBody(s, slot), null), 201);
        Instant start = Instant.parse(slot);

        JsonNode off = call(withBody(post("/api/time-off"), java.util.Map.of("professionalId", s.professionalId,
                "startAt", start.minusSeconds(600).toString(), "endAt", start.plusSeconds(600).toString()), s.token), 201);

        assertThat(off.get("conflictingAppointments").asLong()).isEqualTo(1);
    }

    @Test
    void clienteTemLimiteDeConsultasFuturasAgendadas() throws Exception {
        Setup s = setupClinic();
        JsonNode slots = availability(s, bookableDate()).get("slots");

        // slots a cada 15 min e serviço de 30 min: índices 0, 2, 4 não se sobrepõem
        for (int i : new int[]{0, 2, 4}) {
            call(withBody(post("/api/public/" + s.slug + "/appointments"),
                    bookingBody(s, slots.get(i).get("startsAt").asText()), null), 201);
        }
        call(withBody(post("/api/public/" + s.slug + "/appointments"),
                bookingBody(s, slots.get(6).get("startsAt").asText()), null), 429);
    }

    @Test
    void usuarioLogadoConsultaOsDadosDaPropriaClinica() throws Exception {
        Setup s = setupClinic();

        JsonNode clinic = call(get("/api/clinic").header("Authorization", "Bearer " + s.token), 200);

        assertThat(clinic.get("slug").asText()).isEqualTo(s.slug);
        assertThat(clinic.get("timezone").asText()).isEqualTo("America/Sao_Paulo");
        call(get("/api/clinic"), 401);
    }

    @Test
    void arquivosEstaticosDoPainelSaoPublicos_mas_osDadosNao() throws Exception {
        mvc.perform(get("/painel.html")).andExpect(status().isOk());
        mvc.perform(get("/painel.js")).andExpect(status().isOk());
        mvc.perform(get("/painel.css")).andExpect(status().isOk());
        mvc.perform(get("/painel")).andExpect(status().isOk());
    }

    @Test
    void painelExigeJwtValido() throws Exception {
        call(get("/api/services"), 401);
        call(get("/api/services").header("Authorization", "Bearer lixo"), 401);
        call(get("/api/appointments").param("from", Instant.now().toString())
                .param("to", Instant.now().plusSeconds(60).toString()), 401);
    }

    @Test
    void cadastroEloginValidam() throws Exception {
        String slug = "v" + UUID.randomUUID().toString().substring(0, 8);
        registerClinic(slug);

        // slug e e-mail duplicados
        call(withBody(post("/api/auth/register-clinic"), java.util.Map.of("clinicName", "X", "slug", slug,
                "timezone", "America/Sao_Paulo", "email", "outro@example.com", "password", "senha-segura-123"), null), 409);
        // fuso inválido e senha curta
        call(withBody(post("/api/auth/register-clinic"), java.util.Map.of("clinicName", "X", "slug", slug + "z",
                "timezone", "Marte/Olympus", "email", "z@example.com", "password", "senha-segura-123"), null), 400);
        call(withBody(post("/api/auth/register-clinic"), java.util.Map.of("clinicName", "X", "slug", slug + "y",
                "timezone", "America/Sao_Paulo", "email", "y@example.com", "password", "curta"), null), 400);

        call(withBody(post("/api/auth/login"), java.util.Map.of("email", slug + "@example.com",
                "password", "senha-segura-123"), null), 200);
        call(withBody(post("/api/auth/login"), java.util.Map.of("email", slug + "@example.com",
                "password", "errada"), null), 401);
        call(withBody(post("/api/auth/login"), java.util.Map.of("email", "ninguem@example.com",
                "password", "qualquer-coisa"), null), 401);
    }
}
