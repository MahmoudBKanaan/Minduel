package com.minduel.application.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ProfileAvatarImageServiceTest {
    private byte[] image(int width, int height, String format) throws Exception {
        var output = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output);
        return output.toByteArray();
    }

    @Test
    void normalizedJpegRemainsReadable() throws Exception {
        byte[] normalized = ProfileAvatarImageService.normalize(image(512, 512, "jpg"));
        assertEquals(512, ImageIO.read(new ByteArrayInputStream(normalized)).getWidth());
    }

    @Test
    void rejectsInvalidOversizedAndUnexpectedFormatsBeforeStoring() throws Exception {
        assertThrows(ResponseStatusException.class, () -> ProfileAvatarImageService.normalize(new byte[] {1, 2, 3}));
        assertThrows(ResponseStatusException.class, () -> ProfileAvatarImageService.normalize(new byte[1_048_577]));
        assertThrows(ResponseStatusException.class, () -> ProfileAvatarImageService.normalize(image(1025, 1, "jpg")));
        assertThrows(ResponseStatusException.class, () -> ProfileAvatarImageService.normalize(image(1, 1, "png")));
    }
}
