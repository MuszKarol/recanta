package com.recanta.notifications.adapter.channel;

import com.recanta.contracts.model.NotificationChannel;
import com.recanta.notifications.application.NotificationPorts;
import com.recanta.notifications.domain.Contact;
import com.recanta.notifications.domain.Message;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public class EmailSender implements NotificationPorts.ChannelSender {

    private final JavaMailSender mail;
    private final String from;

    public EmailSender(JavaMailSender mail, String from) {
        this.mail = mail;
        this.from = from;
    }

    @Override
    public NotificationChannel channel() {
        return NotificationChannel.EMAIL;
    }

    @Override
    public void send(String tenantId, Contact contact, Message message) {
        if (contact.email() == null) {
            throw new IllegalStateException("No email address");
        }
        SimpleMailMessage m = new SimpleMailMessage();
        m.setFrom(from);
        m.setTo(contact.email());
        m.setSubject(message.subject());
        m.setText(message.body());
        mail.send(m);
    }
}
