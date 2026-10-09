package com.clinicbook.service;

import com.clinicbook.config.AppProperties;
import com.clinicbook.domain.Appointment;
import com.clinicbook.domain.Clinic;
import com.clinicbook.domain.ReminderType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Envia os e-mails de confirmação e lembrete. O conteúdo traz só nome, serviço, profissional, horário e link de
 * cancelamento. Lança exceção em caso de falha, para o chamador reagendar a tentativa.
 */
@Service
public class EmailService {

    private static final DateTimeFormatter WHEN =
            DateTimeFormatter.ofPattern("EEEE, dd/MM/yyyy 'às' HH:mm", Locale.forLanguageTag("pt-BR"));

    private final JavaMailSender mailSender;
    private final AppProperties props;
    private final BookingService booking;

    public EmailService(JavaMailSender mailSender, AppProperties props, BookingService booking) {
        this.mailSender = mailSender;
        this.props = props;
        this.booking = booking;
    }

    public void send(ReminderType type, Clinic clinic, Appointment a) {
        String when = a.getStartAt().atZone(clinic.getZone()).format(WHEN);
        String subject = switch (type) {
            case CONFIRMATION -> "Consulta confirmada – " + clinic.getName();
            case REMINDER_24H -> "Lembrete: sua consulta é amanhã – " + clinic.getName();
        };
        String intro = type == ReminderType.CONFIRMATION
                ? "Sua consulta foi agendada."
                : "Este é um lembrete da sua consulta.";
        String body = """
                Olá, %s!

                %s

                Clínica: %s
                Serviço: %s
                Profissional: %s
                Quando: %s (%s)

                Precisa cancelar? Use o link: %s
                """.formatted(a.getClient().getName(), intro, clinic.getName(), a.getService().getName(),
                a.getProfessional().getName(), when, clinic.getTimezone(), booking.cancelUrl(a.getCancelToken()));

        SimpleMailMessage msg = new SimpleMailMessage();
        msg.setFrom(props.mail().from());
        msg.setTo(a.getClient().getEmail());
        msg.setSubject(subject);
        msg.setText(body);
        mailSender.send(msg);
    }
}
