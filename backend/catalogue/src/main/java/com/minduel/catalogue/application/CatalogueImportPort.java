package com.minduel.catalogue.application;

/** Inward-facing catalogue import validation port. Persistence remains a separate mutation. */
public interface CatalogueImportPort {
    Result validate(String contentType, byte[] payload, String malwareStatus, String licenceAcceptance);

    record Result(String catalogueVersionLabel, int competitionCount, int questionCount, String contentFingerprint) {}
}
