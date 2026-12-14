package com.subastaweb.persistence.storage;

import com.subastaweb.application.ImageStorage;
import com.subastaweb.config.AppProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Guarda las imágenes en disco con nombre aleatorio (nunca se usa el nombre que envía el cliente). */
@Component
public class LocalImageStorage implements ImageStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalImageStorage.class);

    private final Path root;

    public LocalImageStorage(AppProperties props) {
        this.root = Path.of(props.storage().dir()).toAbsolutePath().normalize();
    }

    @Override
    public String store(byte[] content, String extension) {
        String name = UUID.randomUUID() + "." + extension;
        try {
            Files.createDirectories(root);
            var stream = Files.newOutputStream(root.resolve(name), StandardOpenOption.CREATE_NEW);
            try (stream) {
                stream.write(content);
            } catch (IOException failure) {
                delete(name);
                throw failure;
            }
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo guardar la imagen", e);
        }
        return name;
    }

    @Override
    public byte[] read(String name) {
        Path path = root.resolve(name).normalize();
        if (!path.getParent().equals(root) || !Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
            throw new com.subastaweb.domain.DomainException(com.subastaweb.domain.ErrorCode.AUCTION_NOT_PUBLIC, "Imagen no disponible.");
        }
        try {
            return Files.readAllBytes(path);
        } catch (IOException e) {
            throw new UncheckedIOException("No se pudo leer la imagen", e);
        }
    }

    @Override
    public void delete(String name) {
        try {
            Path path = root.resolve(name).normalize();
            if (!root.equals(path.getParent()) || !Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("No se pudo borrar un archivo temporal de imagen", e);
        }
    }
}
