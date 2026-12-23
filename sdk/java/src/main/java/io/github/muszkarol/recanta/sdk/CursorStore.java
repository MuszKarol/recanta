package io.github.muszkarol.recanta.sdk;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Remembers the last handled revocation, so a restarted agent does not start over. */
public interface CursorStore {

    Optional<String> load();

    void save(String cursor);

    static CursorStore inMemory() {
        AtomicReference<String> cursor = new AtomicReference<>();
        return new CursorStore() {
            @Override
            public Optional<String> load() {
                return Optional.ofNullable(cursor.get());
            }

            @Override
            public void save(String value) {
                cursor.set(value);
            }
        };
    }

    /** A file that is replaced atomically on each save. */
    static CursorStore file(Path path) {
        return new CursorStore() {
            @Override
            public Optional<String> load() {
                try {
                    return Files.exists(path)
                            ? Optional.of(Files.readString(path, StandardCharsets.UTF_8).strip()).filter(s -> !s.isEmpty())
                            : Optional.empty();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public void save(String value) {
                try {
                    Path dir = path.toAbsolutePath().getParent();
                    Files.createDirectories(dir);
                    Path temp = Files.createTempFile(dir, ".cursor", ".tmp");
                    Files.writeString(temp, value, StandardCharsets.UTF_8);
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        };
    }
}
