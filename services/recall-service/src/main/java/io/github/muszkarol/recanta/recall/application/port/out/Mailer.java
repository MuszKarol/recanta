package io.github.muszkarol.recanta.recall.application.port.out;

public interface Mailer {

    void send(String to, String subject, String body);
}
