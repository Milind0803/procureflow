package com.procureflow.notification;

import com.procureflow.common.AppProperties;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Sends only after the database commit, on another thread, so mail problems never undo business work. */
@Component
@RequiredArgsConstructor
class EmailSender {
    private static final Logger log = LoggerFactory.getLogger(EmailSender.class);
    private final JavaMailSender mail;
    private final AppProperties props;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    void send(EmailRequested e) {
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(props.mailFrom());
            m.setTo(e.to());
            m.setSubject(e.subject());
            m.setText(e.body());
            mail.send(m);
        } catch (MailException ex) {
            log.warn("Email could not be sent: {}", ex.getClass().getSimpleName());
        }
    }
}
