package com.minduel.catalogue.application.port;

/**
 * Propagates catalogue publication to Android client and admin-web caches (KB emergency suspension /
 * content administration). Never the sole durable store of catalogue state.
 */
public interface CatalogueCacheInvalidationPort {
    void invalidateAndroidCatalogueCaches(String catalogueVersion, String contentHash);

    void invalidateAdminCatalogueCaches(String catalogueVersion, String contentHash);
}
