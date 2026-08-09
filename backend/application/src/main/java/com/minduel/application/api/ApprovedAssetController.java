package com.minduel.application.api;

import com.minduel.config.LocalObjectStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Serves only allow-listed, unexpired curated assets; raw filesystem paths are never accepted. */
@RestController
public final class ApprovedAssetController {
    private final LocalObjectStorage storage;

    public ApprovedAssetController(LocalObjectStorage storage) {
        this.storage = storage;
    }

    @GetMapping("/v1/assets/{assetId}")
    public ResponseEntity<InputStreamResource> asset(@PathVariable UUID assetId) throws IOException {
        LocalObjectStorage.StoredAsset asset = storage.approved(assetId);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic())
                .contentType(MediaType.parseMediaType(asset.mediaType()))
                .contentLength(asset.byteSize())
                .header("X-Content-Type-Options", "nosniff")
                .body(new InputStreamResource(Files.newInputStream(asset.path())));
    }
}
