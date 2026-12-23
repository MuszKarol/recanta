package io.github.muszkarol.recanta.models;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.muszkarol.recanta.commons.context.Classification;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelHosting;
import io.github.muszkarol.recanta.models.domain.ModelKind;
import io.github.muszkarol.recanta.models.domain.ModelSpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks the repository, not just this service: deployed catalogs keep Restricted data local, and no other module
 * can talk to a model server directly.
 */
class RepositoryModelAccessTest {

    static final Path ROOT = Path.of("../..").toAbsolutePath().normalize();
    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void deployedCatalogsSendRestrictedDataOnlyToLocalModels() {
        List<Path> files = list(ROOT.resolve("deploy/environments"), "model-gateway.yaml");
        assertThat(files).isNotEmpty();
        Map<String, Object> base = yaml(ROOT.resolve("deploy/services/model-gateway.yaml"));
        List<String> localHosts = Arrays.asList(env(base).get("MODEL_LOCAL_HOSTS").toString().split(","));

        for (Path file : files) {
            JsonNode catalog = JSON.readTree(env(yaml(file)).get("SPRING_APPLICATION_JSON").toString())
                    .at("/recanta/models/catalog");
            List<ModelSpec> specs = Stream.of(JSON.treeToValue(catalog, ModelGatewayProperties.Model[].class))
                    .map(ModelGatewayProperties.Model::toSpec).toList();
            ModelCatalog parsed = new ModelCatalog(specs, localHosts);

            assertThat(parsed.models()).as(file.toString()).filteredOn(m -> m.hosting() == ModelHosting.EXTERNAL)
                    .allSatisfy(m -> assertThat(m.accepts(Classification.CONFIDENTIAL)).isFalse());
            assertThat(parsed.route(ModelKind.EMBEDDING, "bge-m3", Classification.RESTRICTED).hosting())
                    .isEqualTo(ModelHosting.LOCAL);
        }
    }

    @Test
    void onlyModelGatewayReachesModelServers() {
        for (Path build : list(ROOT.resolve("services"), "build.gradle.kts")) {
            assertThat(read(build)).as(build.toString())
                    .doesNotContainPattern("spring-ai-(starter-model|ollama|openai|anthropic|mistral|vertex|bedrock)");
        }
        for (Path values : list(ROOT.resolve("deploy/services"), ".yaml")) {
            if (!values.getFileName().toString().equals("model-gateway.yaml")) {
                assertThat(read(values)).as(values.toString()).doesNotContain("recanta-ai")
                        .doesNotContain("OLLAMA_URL");
            }
        }
        long ollamaUsers = read(ROOT.resolve("deploy/compose/compose.yaml")).lines()
                .filter(line -> line.strip().startsWith("OLLAMA_URL:")).count();
        assertThat(ollamaUsers).as("only model-gateway gets OLLAMA_URL in compose").isEqualTo(1);
    }

    @SuppressWarnings("unchecked")
    static Map<String, Object> env(Map<String, Object> values) {
        return (Map<String, Object>) values.get("env");
    }

    static Map<String, Object> yaml(Path file) {
        return new Yaml().load(read(file));
    }

    static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static List<Path> list(Path dir, String suffix) {
        try (Stream<Path> files = Files.walk(dir)) {
            return files.filter(f -> f.toString().endsWith(suffix) && !f.toString().contains("/build/")).sorted()
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
