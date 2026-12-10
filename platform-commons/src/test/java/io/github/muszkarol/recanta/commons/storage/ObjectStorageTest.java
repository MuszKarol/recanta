package io.github.muszkarol.recanta.commons.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import org.junit.jupiter.api.Test;

class ObjectStorageTest {

    @Test
    void splitsS3Uri() {
        URI uri = ObjectStorage.uri("raw", "acme/doc_1/ver_1/file.pdf");

        assertThat(uri).hasToString("s3://raw/acme/doc_1/ver_1/file.pdf");
        assertThat(ObjectStorage.bucket(uri)).isEqualTo("raw");
        assertThat(ObjectStorage.key(uri)).isEqualTo("acme/doc_1/ver_1/file.pdf");
    }

    @Test
    void rejectsOtherSchemes() {
        assertThatThrownBy(() -> ObjectStorage.key(URI.create("file:///etc/passwd")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
