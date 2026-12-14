package com.subastaweb.domain;

import java.util.Optional;

/** Tipos de imagen permitidos. Se detectan por los bytes del archivo, no por el nombre ni el Content-Type. */
public enum ImageType {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    WEBP("webp", "image/webp");

    private final String extension;
    private final String mimeType;

    ImageType(String extension, String mimeType) {
        this.extension = extension;
        this.mimeType = mimeType;
    }

    public String extension() {
        return extension;
    }

    public String mimeType() {
        return mimeType;
    }

    // Limitar memoria antes de decodificar. La firma por sí sola no valida el archivo.
    public static Optional<ImageType> validated(byte[] data) {
        return detect(data).filter(type -> type.decodes(data));
    }

    private boolean decodes(byte[] data) {
        if (this == JPEG && (data[data.length - 2] != (byte) 0xff || data[data.length - 1] != (byte) 0xd9)) return false;
        if (this == PNG && !completePng(data)) return false;
        if (this == WEBP && java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                .getInt(4) != data.length - 8) return false;
        try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(new java.io.ByteArrayInputStream(data))) {
            var readers = javax.imageio.ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return false;
            var reader = readers.next();
            try {
                if (!reader.getFormatName().equalsIgnoreCase(name())) return false;
                var warning = new java.util.concurrent.atomic.AtomicBoolean();
                reader.addIIOReadWarningListener((source, message) -> warning.set(true));
                reader.setInput(input, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > 16384 || h > 16384 || (long) w * h > 24000000L) return false;
                var decoded = reader.read(0);
                return !warning.get() && decoded != null && decoded.getWidth() == w && decoded.getHeight() == h;
            } finally {
                reader.dispose();
            }
        } catch (java.io.IOException | RuntimeException malformed) {
            return false;
        }
    }

    private static boolean completePng(byte[] bytes) {
        var buf = java.nio.ByteBuffer.wrap(bytes);
        buf.position(8);
        var crc = new java.util.zip.CRC32();
        while (buf.remaining() >= 12) {
            int length = buf.getInt();
            if (length < 0 || length > buf.remaining() - 8) return false;
            crc.reset();
            crc.update(bytes, buf.position(), length + 4);
            int type = buf.getInt();
            buf.position(buf.position() + length);
            if ((int) crc.getValue() != buf.getInt()) return false;
            if (type == 0x49454e44) return length == 0 && !buf.hasRemaining();
        }
        return false;
    }

    public static Optional<ImageType> detect(byte[] b) {
        if (b == null) {
            return Optional.empty();
        }
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return Optional.of(JPEG);
        }
        if (b.length >= 8
                && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && (b[4] & 0xFF) == 0x0D && (b[5] & 0xFF) == 0x0A
                && (b[6] & 0xFF) == 0x1A && (b[7] & 0xFF) == 0x0A) {
            return Optional.of(PNG);
        }
        if (b.length >= 12
                && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }
}
