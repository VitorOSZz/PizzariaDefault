package com.vitor.pizzaria.service;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import javax.imageio.ImageWriter;
import javax.imageio.IIOImage;
import javax.imageio.ImageWriteParam;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Iterator;

import static org.junit.jupiter.api.Assertions.*;

class ImageOptimizationServiceTest {

    private final ImageOptimizationService service = new ImageOptimizationService();

    @BeforeAll
    static void registerWebp() {
        ImageIO.scanForPlugins();
    }

    @Test
    void convertsJpegAndResizesKeepingAspectRatio() throws Exception {
        BufferedImage image = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
        byte[] result = service.optimize(encode(image, "jpeg"));
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(result));
        assertEquals(500, decoded.getWidth());
        assertEquals(281, decoded.getHeight());
        assertWebp(result);
    }

    @Test
    void convertsPngAndPreservesTransparency() throws Exception {
        BufferedImage image = new BufferedImage(80, 60, BufferedImage.TYPE_INT_ARGB);
        image.setRGB(0, 0, 0x00112233);
        byte[] result = service.optimize(encode(image, "png"));
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(result));
        assertEquals(0, decoded.getRGB(0, 0) >>> 24);
        assertWebp(result);
    }

    @Test
    void processesExistingWebpWithoutUpscaling() throws Exception {
        BufferedImage image = new BufferedImage(200, 500, BufferedImage.TYPE_INT_ARGB);
        byte[] existingWebp = encode(image, "webp");
        byte[] result = service.optimize(existingWebp);
        BufferedImage decoded = ImageIO.read(new java.io.ByteArrayInputStream(result));
        assertEquals(200, decoded.getWidth());
        assertEquals(500, decoded.getHeight());
        assertWebp(result);
    }

    @Test
    void resizesSquareImageAndPreservesSmallDimensions() throws Exception {
        BufferedImage large = new BufferedImage(1000, 1000, BufferedImage.TYPE_INT_RGB);
        BufferedImage square = ImageIO.read(new java.io.ByteArrayInputStream(service.optimize(encode(large, "png"))));
        assertEquals(500, square.getWidth());
        assertEquals(500, square.getHeight());
        BufferedImage small = new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB);
        BufferedImage unchanged = ImageIO.read(new java.io.ByteArrayInputStream(service.optimize(encode(small, "png"))));
        assertEquals(400, unchanged.getWidth());
        assertEquals(300, unchanged.getHeight());
    }

    @Test
    void rejectsInvalidBytes() {
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.optimize("not an image".getBytes()));
    }

    @Test
    void rejectsCorruptAndUnsupportedImages() throws Exception {
        byte[] corruptPng = new byte[]{(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};
        BufferedImage image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.optimize(corruptPng));
        assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> service.optimize(encode(image, "gif")));
    }

    @Test
    void rejectsFilesAboveByteAndPixelLimits() throws Exception {
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.optimize(new byte[10 * 1024 * 1024 + 1]));
        BufferedImage tooWide = new BufferedImage(8_001, 1, BufferedImage.TYPE_INT_RGB);
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
                () -> service.optimize(encode(tooWide, "png")));
    }

    @Test
    void usesConfiguredWebpQuality() {
        assertEquals(0.75f, ImageOptimizationService.WEBP_QUALITY);
    }

    private static byte[] encode(BufferedImage image, String format) throws Exception {
        if (!format.equals("webp")) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            assertTrue(ImageIO.write(image, format, output));
            return output.toByteArray();
        }
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByMIMEType("image/webp");
        assertTrue(writers.hasNext());
        ImageWriter writer = writers.next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            if (parameters.canWriteCompressed()) {
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                String[] compressionTypes = parameters.getCompressionTypes();
                if (compressionTypes != null && compressionTypes.length > 0) parameters.setCompressionType(compressionTypes[0]);
                parameters.setCompressionQuality(0.75f);
            }
            writer.write(null, new IIOImage(image, null, null), parameters);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    private static void assertWebp(byte[] image) throws Exception {
        try (javax.imageio.stream.ImageInputStream input = ImageIO.createImageInputStream(new java.io.ByteArrayInputStream(image))) {
            Iterator<javax.imageio.ImageReader> readers = ImageIO.getImageReaders(input);
            assertTrue(readers.hasNext());
            assertEquals("webp", readers.next().getFormatName().toLowerCase(java.util.Locale.ROOT));
        }
    }
}
