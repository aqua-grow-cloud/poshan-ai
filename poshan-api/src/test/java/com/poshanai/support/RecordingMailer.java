package com.poshanai.support;

import com.poshanai.notification.Mail;
import com.poshanai.notification.Mailer;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/** Keeps the mails of a test instead of sending them. */
@Component
@Primary
public class RecordingMailer implements Mailer {

    private final List<Mail> sent = new CopyOnWriteArrayList<>();
    private volatile boolean reachable = true;

    @Override
    public void send(Mail mail) {
        if (!reachable) {
            throw new IllegalStateException("The mail server does not answer.");
        }
        sent.add(mail);
    }

    public void reachable(boolean reachable) {
        this.reachable = reachable;
    }

    public void clear() {
        reachable = true;
        sent.clear();
    }

    public List<Mail> to(String address) {
        return sent.stream().filter(mail -> mail.to().equalsIgnoreCase(address)).toList();
    }

    /** Mails leave on another thread, so a test waits for them. */
    public Mail await(String address, String subjectPart) throws InterruptedException {
        for (int attempt = 0; attempt < 100; attempt++) {
            for (Mail mail : to(address)) {
                if (mail.subject().contains(subjectPart)) {
                    return mail;
                }
            }
            Thread.sleep(50);
        }
        throw new AssertionError("No mail to " + address + " about '" + subjectPart + "'");
    }
}
