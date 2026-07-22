package com.minduel.catalogue.infrastructure.persistence;

import com.minduel.catalogue.domain.Question;
import com.minduel.catalogue.domain.QuestionRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class QuestionRepositoryAdapter implements QuestionRepository {
    private final SpringDataQuestionRepository questions;

    QuestionRepositoryAdapter(SpringDataQuestionRepository questions) {
        this.questions = questions;
    }

    @Override
    @Transactional
    public Question create(Question question) {
        return toDomain(questions.saveAndFlush(
                new QuestionEntity(question.id(), question.stableKey(), question.createdAt(), question.retiredAt())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Question> findByStableKey(String stableKey) {
        return questions.findByStableKey(stableKey).map(QuestionRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Question> findActive() {
        return questions.findByRetiredAtIsNullOrderByCreatedAtDesc().stream()
                .map(QuestionRepositoryAdapter::toDomain)
                .toList();
    }

    @Override
    @Transactional
    public boolean retire(UUID id, Instant retiredAt) {
        return questions.retireIfActive(id, retiredAt) == 1;
    }

    private static Question toDomain(QuestionEntity entity) {
        return new Question(entity.getId(), entity.getStableKey(), entity.getCreatedAt(), entity.getRetiredAt());
    }
}
