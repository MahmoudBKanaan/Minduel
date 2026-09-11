package com.minduel.app.architecture

import com.minduel.core.database.ActiveBattleRecoveryEntity
import com.minduel.core.database.AssessmentDraftEntity
import com.minduel.core.database.MinduelDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class LocalParticipantPersistence
    @Inject
    constructor(
        database: MinduelDatabase,
    ) {
        private val assessmentDrafts = database.assessmentDraftDao()
        private val battleRecovery = database.activeBattleRecoveryDao()

        suspend fun recordAssessmentAnswer(
            assessmentVersionId: String,
            itemId: String,
            answer: Int,
            serverRevision: Long,
        ) {
            val existing = assessmentDrafts.load()?.takeIf { it.assessmentVersionId == assessmentVersionId }
            val answers =
                existing
                    ?.answersJson
                    ?.let { raw ->
                        runCatching {
                            Json.parseToJsonElement(raw).jsonObject.mapValues { (_, value) -> value.jsonPrimitive.int }
                        }.getOrNull()
                    }.orEmpty() + (itemId to answer)
            assessmentDrafts.upsert(
                AssessmentDraftEntity(
                    assessmentVersionId = assessmentVersionId,
                    answersJson = JsonObject(answers.mapValues { JsonPrimitive(it.value) }).toString(),
                    clientRevision = serverRevision,
                    updatedAtEpochMillis = System.currentTimeMillis(),
                ),
            )
        }

        suspend fun clearAssessmentDraft() = assessmentDrafts.clear()

        suspend fun loadAssessmentDraft(): LocalAssessmentDraft? =
            assessmentDrafts.load()?.let { draft ->
                val answers =
                    runCatching {
                        Json.parseToJsonElement(draft.answersJson).jsonObject.mapValues { (_, value) -> value.jsonPrimitive.int }
                    }.getOrNull() ?: return@let null
                LocalAssessmentDraft(draft.assessmentVersionId, answers, draft.clientRevision)
            }

        suspend fun recordBattleRecovery(
            battleId: String,
            sequence: Long,
        ) {
            battleRecovery.upsert(
                ActiveBattleRecoveryEntity(
                    battleId = battleId,
                    lastAcknowledgedSequence = sequence,
                    controlEndpointKey = "battle:$battleId",
                    mediaParticipantIdentity = null,
                    updatedAtEpochMillis = System.currentTimeMillis(),
                ),
            )
        }

        suspend fun loadBattleRecovery(): LocalBattleRecovery? =
            battleRecovery.load()?.let {
                LocalBattleRecovery(it.battleId, it.lastAcknowledgedSequence, it.updatedAtEpochMillis)
            }

        suspend fun clearBattleRecovery() = battleRecovery.clear()
    }

internal data class LocalAssessmentDraft(
    val assessmentVersionId: String,
    val answers: Map<String, Int>,
    val serverRevision: Long,
)

/** Contains identifiers/cursor only. It is never an authoritative battle-state cache. */
internal data class LocalBattleRecovery(
    val battleId: String,
    val lastAcknowledgedSequence: Long,
    val updatedAtEpochMillis: Long,
)
