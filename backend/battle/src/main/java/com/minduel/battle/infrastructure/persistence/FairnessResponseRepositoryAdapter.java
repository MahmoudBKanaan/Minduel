package com.minduel.battle.infrastructure.persistence;

import com.minduel.battle.domain.FairnessResponse;
import com.minduel.battle.domain.FairnessResponseRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class FairnessResponseRepositoryAdapter implements FairnessResponseRepository {
    private final SpringDataFairnessResponseRepository responses;

    FairnessResponseRepositoryAdapter(SpringDataFairnessResponseRepository responses) {
        this.responses = responses;
    }

    @Override
    @Transactional
    public FairnessResponse record(FairnessResponse response) {
        return toDomain(responses.saveAndFlush(new FairnessResponseEntity(
                response.id(),
                response.peerScoreId(),
                response.recipientParticipantId(),
                response.response(),
                response.clientCommandId(),
                response.submittedAt(),
                response.strikeGenerated())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FairnessResponse> findByPeerScoreId(UUID peerScoreId) {
        return responses.findByPeerScoreId(peerScoreId).map(FairnessResponseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FairnessResponse> findByClientCommandId(UUID clientCommandId) {
        return responses.findByClientCommandId(clientCommandId).map(FairnessResponseRepositoryAdapter::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FairnessResponse> findParticipantResponses(UUID recipientParticipantId) {
        return responses.findByRecipientParticipantIdOrderBySubmittedAtDesc(recipientParticipantId).stream()
                .map(FairnessResponseRepositoryAdapter::toDomain)
                .toList();
    }

    private static FairnessResponse toDomain(FairnessResponseEntity entity) {
        return new FairnessResponse(
                entity.getId(),
                entity.getPeerScoreId(),
                entity.getRecipientParticipantId(),
                entity.getResponse(),
                entity.getClientCommandId(),
                entity.getSubmittedAt(),
                entity.isStrikeGenerated());
    }
}
