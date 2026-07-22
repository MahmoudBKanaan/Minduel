package com.minduel.profile.application.port;

import com.minduel.profile.application.CreateBlockCommand;
import java.util.UUID;

/** Validates the actor is authorised to create a block in the given battle/report/history context. */
public interface BlockContextAuthorisationPort {
    boolean isAuthorised(UUID actorAccountId, CreateBlockCommand.ContextType contextType, UUID contextId);
}
