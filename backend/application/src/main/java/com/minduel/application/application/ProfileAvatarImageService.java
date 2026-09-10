package com.minduel.application.application;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProfileAvatarImageService {
    public static final int MAX_BYTES = 1_048_576;
    private final JdbcTemplate jdbc;

    public ProfileAvatarImageService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public UUID upload(UUID owner, byte[] input) {
        byte[] image = normalize(input);
        String hash;
        try {
            hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(image));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
        jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?, 1))", (rs, row) -> 0, owner.toString());
        var existing = jdbc.query("SELECT i.avatar_id FROM minduel.profile_avatar_image i JOIN minduel.avatar a ON a.id=i.avatar_id WHERE i.account_id=? AND a.content_hash=? AND a.lifecycle='ACTIVE'",
                (rs, row) -> rs.getObject(1, UUID.class), owner, hash);
        if (!existing.isEmpty()) return existing.getFirst();
        Integer count = jdbc.queryForObject("SELECT count(*) FROM minduel.profile_avatar_image WHERE account_id=? AND created_at > CURRENT_TIMESTAMP - INTERVAL '1 hour'", Integer.class, owner);
        if (count != null && count >= 10) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Please wait before uploading another avatar");
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO minduel.avatar(id,version,asset_key,alt_en,alt_ar,lifecycle,licence_ref,content_hash) VALUES (?,1,?,'User-selected avatar','صورة اختارها المستخدم','ACTIVE','user-provided',?)",
                id, "profile-upload/" + id, hash);
        jdbc.update("INSERT INTO minduel.profile_avatar_image(avatar_id,account_id,image_bytes) VALUES (?,?,?)", id, owner, image);
        return id;
    }

    @Transactional(readOnly = true)
    public byte[] read(UUID viewer, UUID id) {
        var images = jdbc.query("SELECT i.image_bytes FROM minduel.profile_avatar_image i JOIN minduel.avatar a ON a.id=i.avatar_id WHERE i.avatar_id=? AND a.lifecycle='ACTIVE' AND (i.account_id=? OR EXISTS (SELECT 1 FROM minduel.participant_profile p WHERE p.avatar_id=i.avatar_id))",
                (rs, row) -> rs.getBytes(1), id, viewer);
        if (images.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Avatar not found");
        return images.getFirst();
    }

    static byte[] normalize(byte[] input) {
        if (input.length == 0 || input.length > MAX_BYTES) throw invalid();
        try (var stream = ImageIO.createImageInputStream(new ByteArrayInputStream(input))) {
            var readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw invalid();
            var reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                if (!reader.getFormatName().equalsIgnoreCase("JPEG")) throw invalid();
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > 1024 || height > 1024) throw invalid();
                BufferedImage decoded = reader.read(0);
                var clean = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                var graphics = clean.createGraphics();
                try { graphics.drawImage(decoded, 0, 0, null); } finally { graphics.dispose(); }
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(clean, "jpg", output) || output.size() > MAX_BYTES) throw invalid();
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw invalid();
        }
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Choose a valid avatar image");
    }
}
