package com.poshanai.notification.internal;

import com.poshanai.notification.Mail;
import com.poshanai.notification.Mailer;
import com.poshanai.platform.ConditionalOnCommercial;
import com.poshanai.platform.PoshanProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnCommercial
@RequiredArgsConstructor
class SmtpMailer implements Mailer {

    private final JavaMailSender javaMailSender;
    private final PoshanProperties poshanProperties;

    @Override
    public void send(Mail mail) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(poshanProperties.commercial().mailFrom());
        message.setTo(mail.to());
        message.setSubject(mail.subject());
        message.setText(mail.text());
        javaMailSender.send(message);
    }
}
