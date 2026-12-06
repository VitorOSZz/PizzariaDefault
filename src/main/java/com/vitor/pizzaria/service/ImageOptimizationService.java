package com.vitor.pizzaria.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

@Service
public class ImageOptimizationService {

    private static final int MAX_DIMENSION = 500;
    private static final int MAX_SOURCE_DIMENSION = 10_000;
    private static final float WEBP_QUALITY = 0.75f;

    public byte[] optimize(byte[] source) {
        if (source == null || source.length == 0 || source.length > 10 * 1024 * 1024) {
            throw invalidImage();
        }

        try (ByteArrayInputStream input = new ByteArrayInputStream(source);
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) throw invalidImage();
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName().toLowerCase(java.util.Locale.ROOT);
                if (!format.equals("jpeg") && !format.equals("jpg") && !format.equals("png") && !format.equals("webp")) {
                    throw invalidImage();
                }
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_SOURCE_DIMENSION || height > MAX_SOURCE_DIMENSION
                        || (long) width * height > 40_000_000L) throw invalidImage();
                BufferedImage original = reader.read(0);
                if (original == null) throw invalidImage();
                int outputWidth = width;
                int outputHeight = height;
                if (width > MAX_DIMENSION || height > MAX_DIMENSION) {
                    double scale = Math.min((double) MAX_DIMENSION / width, (double) MAX_DIMENSION / height);
                    outputWidth = Math.max(1, (int) Math.round(width * scale));
                    outputHeight = Math.max(1, (int) Math.round(height * scale));
                }
                BufferedImage output = new BufferedImage(outputWidth, outputHeight, BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = output.createGraphics();
                graphics.setComposite(java.awt.AlphaComposite.Src);
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
                graphics.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.drawImage(original, 0, 0, outputWidth, outputHeight, null);
                graphics.dispose();
                return writeWebp(output);
            } finally {
                reader.dispose();
            }
        } catch (ResponseStatusException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Imagem inválida ou não suportada.", exception);
        }
    }

    private byte[] writeWebp(BufferedImage image) throws IOException {
        Iterator<ImageWriter> writers = ImageIO.getImageWritersByMIMEType("image/webp");
        if (!writers.hasNext()) throw new IOException("WebP writer is unavailable");
        ImageWriter writer = writers.next();
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
             ImageOutputStream output = ImageIO.createImageOutputStream(bytes)) {
            writer.setOutput(output);
            ImageWriteParam parameters = writer.getDefaultWriteParam();
            if (parameters.canWriteCompressed()) {
                parameters.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                String[] compressionTypes = parameters.getCompressionTypes();
                if (compressionTypes != null && compressionTypes.length > 0) {
                    String lossyType = java.util.Arrays.stream(compressionTypes)
                            .filter(type -> type.toLowerCase(java.util.Locale.ROOT).contains("lossy"))
                            .findFirst().orElse(compressionTypes[0]);
                    parameters.setCompressionType(lossyType);
                }
                parameters.setCompressionQuality(WEBP_QUALITY);
            }
            writer.write(null, new IIOImage(image, null, null), parameters);
            output.flush();
            return bytes.toByteArray();
        } finally {
            writer.dispose();
        }
    }

    private ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Envie uma imagem válida de até 10 MB e 10000x10000 pixels.");
    }
}
