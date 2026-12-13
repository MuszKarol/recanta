# recanta-sdk (Java)

Client for agents that use Recanta: knowledge search, answer reporting and the revocation feed. Java 17+, depends only on Jackson 3.

## Build

```bash
./gradlew :sdk-java:build
./gradlew :sdk-java:publishToMavenLocal   # io.github.muszkarol.recanta:recanta-sdk
```

## Usage

```java
var tokens = ClientCredentials.keycloak("https://id.example.com/realms/recanta",
        "support-bot", System.getenv("RECANTA_CLIENT_SECRET"), null);
var recanta = RecantaClient.builder("https://recanta.example.com")
        .tokens(tokens)
        .model("bielik-11b")
        .build();

// One session per answer: it remembers request ids and retrieved chunks.
AnswerSession session = recanta.session();
SearchResponse found = session.search("refund period for online orders");
String answer = llm.answer(found.results());
AnswerReceipt receipt = session.report(answer, citedChunkIds, Recipient.user("anna"));
```

Only the SHA-256 of the answer leaves the process. Citing a chunk the session did not retrieve fails locally.

Revocations: implement `RevocationHandler` to drop chunks from caches and indexes, returning the number removed. The poller acknowledges each revocation and moves the cursor only after the handler succeeds.

```java
var poller = new RevocationPoller(recanta, r -> cache.removeAll(r.chunkIds()),
        CursorStore.file(Path.of("state/revocations.cursor")), Duration.ofMinutes(1));
poller.start();
```

Errors are thrown as `RecantaException` with the HTTP status and the problem `code`. A 401 is retried once with a fresh token.
