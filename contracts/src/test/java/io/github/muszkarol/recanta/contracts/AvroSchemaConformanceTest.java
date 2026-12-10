package io.github.muszkarol.recanta.contracts;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import org.apache.avro.Schema;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/** The Avro files are the published contract; Java records must list the same fields in the same order. */
class AvroSchemaConformanceTest {

    private static final Path AVRO_DIR = Path.of("src/main/avro");

    static Stream<String> schemaNames() throws IOException {
        try (Stream<Path> files = Files.list(AVRO_DIR)) {
            return files.map(p -> p.getFileName().toString().replace(".avsc", "")).sorted().toList().stream();
        }
    }

    @ParameterizedTest
    @MethodSource("schemaNames")
    void recordMatchesSchema(String name) throws Exception {
        Schema schema;
        try (InputStream in = Files.newInputStream(AVRO_DIR.resolve(name + ".avsc"))) {
            schema = new Schema.Parser().parse(in);
        }
        Class<?> type = Class.forName("io.github.muszkarol.recanta.contracts.events." + name);

        assertThat(type.isRecord()).isTrue();
        assertFieldsMatch(schema, type);
    }

    private static void assertFieldsMatch(Schema schema, Class<?> type) {
        List<String> schemaFields = schema.getFields().stream().map(Schema.Field::name).toList();
        RecordComponent[] components = type.getRecordComponents();
        assertThat(Arrays.stream(components).map(RecordComponent::getName).toList())
                .as("fields of %s", type.getSimpleName())
                .containsExactlyElementsOf(schemaFields);
        for (RecordComponent component : components) {
            Schema fieldSchema = unwrapNullable(schema.getField(component.getName()).schema());
            if (fieldSchema.getType() == Schema.Type.RECORD && component.getType().isRecord()) {
                assertFieldsMatch(fieldSchema, component.getType());
            }
            if (fieldSchema.getType() == Schema.Type.ENUM) {
                assertThat(Arrays.stream(component.getType().getEnumConstants()).map(Object::toString).toList())
                        .as("symbols of %s", component.getName())
                        .containsExactlyElementsOf(fieldSchema.getEnumSymbols());
            }
        }
    }

    private static Schema unwrapNullable(Schema schema) {
        if (schema.getType() == Schema.Type.UNION) {
            return schema.getTypes().stream().filter(s -> s.getType() != Schema.Type.NULL).findFirst().orElseThrow();
        }
        return schema;
    }
}
