package com.omar.hotel_reservation.services;

import com.omar.hotel_reservation.producers.payment.PaymentKafka;
import com.omar.hotel_reservation.producers.reservation.ReservationKafka;
import com.omar.hotel_reservation.exceptions.EmailRejectedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Value;
import org.eclipse.angus.mail.smtp.SMTPSendFailedException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.util.Arrays;

import static java.nio.charset.StandardCharsets.UTF_8;

@Service
@RequiredArgsConstructor
@Log4j2
public class EmailService {

    private final JavaMailSender mailSender;
    private final SpringTemplateEngine springTemplateEngine;

    @Value("${hotel-reservation.mail.from}")
    private String mailFrom;

    public void sendReservationEmail(ReservationKafka reservationKafka, String templateName, String subject) throws MessagingException {
        if (reservationKafka.email() == null) {
            log.warn("WARNING - Email with template {} not sent, guest has no email", templateName);
            return;
        }
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, UTF_8.name());
        helper.setFrom(mailFrom);

        Context context = new Context();
        context.setVariable("firstName", reservationKafka.firstName());
        context.setVariable("lastName", reservationKafka.lastName());
        context.setVariable("roomNumber", reservationKafka.roomNumber());
        context.setVariable("hotelName", reservationKafka.hotelName());
        context.setVariable("country", reservationKafka.country());
        context.setVariable("state", reservationKafka.state());
        context.setVariable("city", reservationKafka.city());
        context.setVariable("checkInDate", reservationKafka.checkInDate());
        context.setVariable("checkOutDate", reservationKafka.checkOutDate());
        context.setVariable("expiresAt", reservationKafka.expiresAt());
        helper.setSubject(subject);
        helper.setText(springTemplateEngine.process(templateName, context), true);
        helper.setTo(reservationKafka.email());
        send(mimeMessage);
        log.info(String.format("INFO - Email successfully sent to %s with template %s ", reservationKafka.email(), templateName));
    }

    public void sendPaymentEmail(PaymentKafka paymentKafka, String templateName, String subject) throws MessagingException {
        if (paymentKafka.email() == null) {
            log.warn("WARNING - Email with template {} not sent, guest has no email", templateName);
            return;
        }
        MimeMessage mimeMessage = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, UTF_8.name());
        helper.setFrom(mailFrom);

        Context context = new Context();
        context.setVariable("firstName", paymentKafka.firstName());
        context.setVariable("lastName", paymentKafka.lastName());
        context.setVariable("method", paymentKafka.method());
        context.setVariable("amount", paymentKafka.amount());
        context.setVariable("currency", paymentKafka.currency());
        context.setVariable("paymentDate", paymentKafka.paymentDate());
        context.setVariable("hotelName", paymentKafka.hotelName());
        context.setVariable("roomNumber", paymentKafka.roomNumber());
        helper.setSubject(subject);

        helper.setText(springTemplateEngine.process(templateName, context), true);
        helper.setTo(paymentKafka.email());
        send(mimeMessage);
        log.info(String.format("INFO - Email successfully sent to %s with template %s ", paymentKafka.email(), templateName));
    }

    // Sending again doesn't help when the server refuses the email itself, unlike when the server is unavailable
    private void send(MimeMessage mimeMessage){
        try {
            mailSender.send(mimeMessage);
        } catch (MailSendException exception) {
            if (Arrays.stream(exception.getMessageExceptions()).anyMatch(this::isPermanent)) {
                throw new EmailRejectedException("Email refused by the mail server", exception);
            }
            throw exception;
        }
    }

    private boolean isPermanent(Exception exception){
        return (exception instanceof SMTPSendFailedException sendFailed && sendFailed.getReturnCode() >= 500)
                || (exception instanceof SendFailedException failed && failed.getInvalidAddresses() != null && failed.getInvalidAddresses().length > 0);
    }
}
