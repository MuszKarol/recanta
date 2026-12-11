package io.github.muszkarol.recanta.ledger.answer;

import io.github.muszkarol.recanta.contracts.model.Delivery;
import java.util.Optional;

public interface AnswerStore {

    void insert(Answer answer);

    Optional<Answer> find(String tenantId, String answerId);

    Optional<Answer> findByHash(String tenantId, String agentId, String answerHash);

    void addDelivery(String answerId, Delivery delivery);
}
