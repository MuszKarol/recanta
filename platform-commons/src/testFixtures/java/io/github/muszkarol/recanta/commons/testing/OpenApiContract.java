package io.github.muszkarol.recanta.commons.testing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Optional;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.test.web.servlet.MvcResult;
import org.yaml.snakeyaml.Yaml;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Checks requests and responses against a published OpenAPI document. Strict on purpose: a property the
 * service sends but the document does not declare is a violation, because clients cannot rely on it. A
 * property that is not required may be absent or null.
 */
public final class OpenApiContract {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Map<String, Object> spec;

    private OpenApiContract(Map<String, Object> spec) {
        this.spec = spec;
    }

    public static OpenApiContract knowledgeApi() {
        return load(Path.of("contracts", "openapi", "knowledge-api.yaml"));
    }

    /** @param relative path from the repository root; found from any module's working directory */
    public static OpenApiContract load(Path relative) {
        for (Path dir = Path.of("").toAbsolutePath(); dir != null; dir = dir.getParent()) {
            Path file = dir.resolve(relative);
            if (Files.isRegularFile(file)) {
                try (Reader in = Files.newBufferedReader(file)) {
                    return new OpenApiContract(new Yaml().load(in));
                } catch (IOException e) {
                    throw new IllegalStateException("Cannot read " + file, e);
                }
            }
        }
        throw new IllegalStateException(relative + " not found above " + Path.of("").toAbsolutePath());
    }

    public record Operation(String template, Map<String, Object> definition) {}

    public Optional<Operation> operation(String method, String path) {
        for (Entry<String, Object> e : map(spec.get("paths")).entrySet()) {
            String regex = Pattern.quote(e.getKey()).replaceAll("\\{[^}]+}", "\\\\E[^/]+\\\\Q");
            if (path.matches(regex)) {
                Object op = map(e.getValue()).get(method.toLowerCase());
                if (op != null) {
                    return Optional.of(new Operation(e.getKey(), map(op)));
                }
            }
        }
        return Optional.empty();
    }

    public List<String> requestViolations(String method, String path, String body) {
        Operation op = operation(method, path).orElse(null);
        if (op == null) {
            return List.of(method + " " + path + " is not in the contract");
        }
        Map<String, Object> requestBody = map(op.definition().get("requestBody"));
        if (requestBody.isEmpty()) {
            return body.isBlank() ? List.of() : List.of(op.template() + " takes no body");
        }
        List<String> errors = new ArrayList<>();
        check(jsonSchema(requestBody), JSON.readTree(body), "request", errors);
        return errors;
    }

    public List<String> responseViolations(String method, String path, int status, String body) {
        Operation op = operation(method, path).orElse(null);
        if (op == null) {
            return List.of(method + " " + path + " is not in the contract");
        }
        Object response = map(op.definition().get("responses")).get(String.valueOf(status));
        if (response == null) {
            return List.of(method + " " + op.template() + " does not document status " + status);
        }
        Map<String, Object> schema = jsonSchema(resolve(map(response)));
        if (schema.isEmpty()) {
            return body.isBlank() ? List.of() : List.of(op.template() + " " + status + " documents no body");
        }
        List<String> errors = new ArrayList<>();
        check(schema, JSON.readTree(body), "response", errors);
        return errors;
    }

    public void assertExchange(MvcResult result) {
        var request = result.getRequest();
        String path = request.getRequestURI();
        String sent = request.getContentAsByteArray() == null ? "" : new String(request.getContentAsByteArray());
        List<String> errors = new ArrayList<>(requestViolations(request.getMethod(), path, sent));
        try {
            errors.addAll(responseViolations(request.getMethod(), path, result.getResponse().getStatus(),
                    result.getResponse().getContentAsString()));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        assertThat(errors).as("%s %s against the contract", request.getMethod(), path).isEmpty();
    }

    private Map<String, Object> jsonSchema(Map<String, Object> holder) {
        return map(holder.get("content")).entrySet().stream()
                .filter(e -> e.getKey().equals("application/json") || e.getKey().endsWith("+json"))
                .findFirst().map(e -> resolve(map(map(e.getValue()).get("schema")))).orElse(Map.of());
    }

    private void check(Map<String, Object> raw, @Nullable JsonNode node, String at, List<String> errors) {
        Map<String, Object> schema = resolve(raw);
        if (node == null || node.isNull()) {
            errors.add(at + " is null");
            return;
        }
        Object type = schema.get("type");
        if (type != null && !typeMatches(String.valueOf(type), node)) {
            errors.add(at + " should be " + type + " but is " + node.getNodeType());
            return;
        }
        if (schema.containsKey("enum") && !list(schema.get("enum")).contains(node.asString(""))) {
            errors.add(at + " = " + node + " is not one of " + schema.get("enum"));
        }
        if (node.isString()) {
            checkString(schema, node.asString(), at, errors);
        }
        if (node.isNumber()) {
            checkNumber(schema, node.asDouble(), at, errors);
        }
        if (node.isArray()) {
            if (schema.get("minItems") instanceof Number min && node.size() < min.intValue()) {
                errors.add(at + " has fewer than " + min + " items");
            }
            if (schema.get("maxItems") instanceof Number max && node.size() > max.intValue()) {
                errors.add(at + " has more than " + max + " items");
            }
            int i = 0;
            for (JsonNode item : node) {
                check(map(schema.get("items")), item, at + "[" + i++ + "]", errors);
            }
        }
        if (node.isObject()) {
            checkObject(schema, node, at, errors);
        }
    }

    private void checkObject(Map<String, Object> schema, JsonNode node, String at, List<String> errors) {
        Map<String, Object> properties = map(schema.get("properties"));
        for (Object name : list(schema.get("required"))) {
            JsonNode value = node.get(String.valueOf(name));
            if (value == null || value.isNull()) {
                errors.add(at + "." + name + " is required");
            }
        }
        Object additional = schema.get("additionalProperties");
        for (Iterator<Entry<String, JsonNode>> it = node.properties().iterator(); it.hasNext(); ) {
            Entry<String, JsonNode> field = it.next();
            String path = at + "." + field.getKey();
            if (properties.containsKey(field.getKey())) {
                if (!field.getValue().isNull()) {
                    check(map(properties.get(field.getKey())), field.getValue(), path, errors);
                }
            } else if (additional instanceof Map<?, ?> values) {
                check(map(values), field.getValue(), path, errors);
            } else if (!Boolean.TRUE.equals(additional)) {
                errors.add(path + " is not in the contract");
            }
        }
    }

    private static void checkString(Map<String, Object> schema, String value, String at, List<String> errors) {
        if (schema.get("minLength") instanceof Number min && value.length() < min.intValue()) {
            errors.add(at + " is shorter than " + min);
        }
        if (schema.get("maxLength") instanceof Number max && value.length() > max.intValue()) {
            errors.add(at + " is longer than " + max);
        }
        if (schema.get("pattern") instanceof String pattern && !Pattern.compile(pattern).matcher(value).find()) {
            errors.add(at + " does not match " + pattern);
        }
        try {
            switch (String.valueOf(schema.get("format"))) {
                case "date-time" -> OffsetDateTime.parse(value);
                case "uri" -> URI.create(value);
                default -> { }
            }
        } catch (RuntimeException e) {
            errors.add(at + " = " + value + " is not a valid " + schema.get("format"));
        }
    }

    private static void checkNumber(Map<String, Object> schema, double value, String at, List<String> errors) {
        if (schema.get("minimum") instanceof Number min && value < min.doubleValue()) {
            errors.add(at + " is below " + min);
        }
        if (schema.get("maximum") instanceof Number max && value > max.doubleValue()) {
            errors.add(at + " is above " + max);
        }
    }

    private static boolean typeMatches(String type, JsonNode node) {
        return switch (type) {
            case "object" -> node.isObject();
            case "array" -> node.isArray();
            case "string" -> node.isString();
            case "integer" -> node.isIntegralNumber();
            case "number" -> node.isNumber();
            case "boolean" -> node.isBoolean();
            default -> true;
        };
    }

    private Map<String, Object> resolve(Map<String, Object> schema) {
        Object ref = schema.get("$ref");
        if (!(ref instanceof String pointer)) {
            return schema;
        }
        Object target = spec;
        for (String part : pointer.substring(2).split("/")) {
            target = map(target).get(part);
        }
        return resolve(map(target));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(@Nullable Object value) {
        return value instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
    }

    private static List<?> list(@Nullable Object value) {
        return value instanceof List<?> l ? l : List.of();
    }
}
