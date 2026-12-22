package com.procureflow.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** Local disk storage. Names on disk are random, and the type is taken from the bytes, not the client. */
@Component
public class FileStorage {
    public record Stored(String key, String fileName, String contentType, byte[] bytes) {}

    private final Path root;

    public FileStorage(AppProperties props) {
        this.root = Path.of(props.uploadDir()).toAbsolutePath().normalize();
    }

    public Stored store(MultipartFile file) {
        try {
            byte[] bytes = file.getBytes();
            String type = detect(bytes);
            if (type == null) throw ApiException.badRequest("Only PDF, PNG or JPEG files are accepted");
            String key = UUID.randomUUID().toString();
            Files.createDirectories(root);
            Files.write(root.resolve(key), bytes);
            String original = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
            String safe = original.replaceAll("[^A-Za-z0-9._ -]", "_");
            if (safe.length() > 150) safe = safe.substring(safe.length() - 150);
            return new Stored(key, safe, type, bytes);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public byte[] read(String key) {
        try {
            return Files.readAllBytes(root.resolve(key));
        } catch (IOException e) {
            throw ApiException.notFound("File");
        }
    }

    static String detect(byte[] b) {
        if (b.length >= 4 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F') return "application/pdf";
        if (b.length >= 4 && (b[0] & 0xff) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "image/png";
        if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff) return "image/jpeg";
        return null;
    }
}
