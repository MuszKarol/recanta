package io.github.muszkarol.recanta.retrieval.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.audit.AuditEvent;
import io.github.muszkarol.recanta.commons.authz.InMemoryRelations;
import io.github.muszkarol.recanta.commons.authz.RelationTuple;
import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.contracts.events.GrantChanged;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.contracts.events.RevocationAcked;
import io.github.muszkarol.recanta.contracts.events.RevocationOverdue;
import io.github.muszkarol.recanta.contracts.events.SpaceStatusChanged;
import io.github.muszkarol.recanta.contracts.model.Channel;
import io.github.muszkarol.recanta.contracts.model.RecallType;
import io.github.muszkarol.recanta.contracts.model.Severity;
import io.github.muszkarol.recanta.contracts.model.UsageType;
import io.github.muszkarol.recanta.contracts.model.UsedChunk;
import io.github.muszkarol.recanta.retrieval.application.port.in.ChunkResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.GrantRequest;
import io.github.muszkarol.recanta.retrieval.application.port.in.RequestOrigin;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchQuery;
import io.github.muszkarol.recanta.retrieval.application.port.in.SearchResult;
import io.github.muszkarol.recanta.retrieval.application.port.in.Simulation;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.Grant;
import io.github.muszkarol.recanta.retrieval.domain.GrantException;
import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class RetrievalFlowTest {

    private static final Instant NOW = Instant.parse("2026-11-23T09:00:00Z");
    private static final String PESEL = "[PESEL:tok_0123456789abcdef0123]";

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final InMemoryRelations relations = new InMemoryRelations(clock);
    private final InMemoryRetrieval store = new InMemoryRetrieval();
    private final List<EventEnvelope<?>> events = new ArrayList<>();
    private final List<AuditEvent> audit = new ArrayList<>();
    private final AccessGraph graph = new AccessGraph() {
        @Override
        public Set<String> consumerSpaces(String agentId) {
            return relations.listObjects(RelationTuple.agent(agentId), "consumer", "space");
        }

        @Override
        public Set<String> viewerSpaces(String userId) {
            return relations.listObjects(RelationTuple.user(userId), "viewer", "space");
        }

        @Override
        public boolean isSteward(String userId, String spaceId) {
            return relations.check(RelationTuple.user(userId), "steward", RelationTuple.space(spaceId));
        }

        @Override
        public void setConsumer(String agentId, String spaceId, @Nullable Instant expiresAt) {
            relations.delete(List.of(RelationTuple.of(RelationTuple.agent(agentId), "consumer",
                    RelationTuple.space(spaceId))));
            if (expiresAt != null) {
                relations.write(List.of(new RelationTuple(RelationTuple.agent(agentId), "consumer",
                        RelationTuple.space(spaceId), expiresAt)));
            }
        }
    };
    private final AllowedSpacesCache cache = new AllowedSpacesCache(Duration.ofSeconds(30), clock);
    private final RetrievalSettings settings = new RetrievalSettings(50, 60, 2, Duration.ofSeconds(30),
            "https://recanta.test/documents/{documentId}?version={versionId}", Map.of("bielik-11b", ModelHosting.LOCAL));
    private final AccessResolver resolver = new AccessResolver(graph, store, store, cache, clock);
    private final RetrievalService retrieval = new RetrievalService(resolver, store, text -> new float[] {1f}, store,
            store, settings, audit::add, () -> "trace-1", clock);
    private final GrantService grants = new GrantService(store, graph, (topic, e) -> events.add(e), audit::add,
            cache, clock);
    private final ContainmentService containment = new ContainmentService(store);

    @BeforeEach
    void setUp() {
        relations.write(List.of(
                RelationTuple.of(RelationTuple.user("steward-1"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("owner-1"), "owner", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-2"), "steward", RelationTuple.space("spc_docs")),
                RelationTuple.of(RelationTuple.user("steward-1"), "steward", RelationTuple.space("spc_hr")),
                RelationTuple.of(RelationTuple.user("owner-1"), "owner", RelationTuple.space("spc_hr")),
                RelationTuple.of(RelationTuple.user("anna"), "viewer", RelationTuple.space("spc_docs"))));
        store.chunk("chk_1_000", "spc_docs", "doc_1", "ver_1", 0, 1, "PUBLISHED", "Zwrot towaru: klient " + PESEL
                + " ma trzydzieści dni.");
        store.chunk("chk_1_001", "spc_docs", "doc_1", "ver_1", 1, 2, "PUBLISHED", "Zwrot towaru dla VIP: sześćdziesiąt dni.");
        store.chunk("chk_2_000", "spc_docs", "doc_2", "ver_2", 0, 1, "ARCHIVED", "Zwrot towaru: czternaście dni.");
        store.chunk("chk_3_000", "spc_hr", "doc_3", "ver_3", 0, 1, "PUBLISHED", "Zwrot laptopa służbowego.");
    }

    private Grant activeGrant(Set<String> spaces, int level, Anonymization anonymization) {
        Grant g = grants.request(caller("steward-1", null, null), new GrantRequest("support-bot", spaces,
                Set.of("customer-support"), level, anonymization, Set.of(), 8, NOW.plus(Duration.ofDays(90))));
        return grants.approve(caller("owner-1", null, null), g.id());
    }

    private static CallerContext caller(String subject, String actor, String purpose) {
        return new CallerContext("acme", subject, actor, "support-bot", purpose, "sid", "jti",
                Set.of("knowledge:search", "knowledge:read"));
    }

    private static CallerContext agentForAnna() {
        return caller("anna", "support-bot", "customer-support");
    }

    private static SearchQuery query(String model) {
        return new SearchQuery("zwrot towaru", List.of(), 8, model, Channel.MCP, "search_knowledge");
    }

    @Test
    void returnsOnlyPublishedChunksInSharedSpacesUpToTheModelCap() {
        activeGrant(Set.of("spc_docs", "spc_hr"), 1, Anonymization.MASKED);

        SearchResult result = retrieval.search(agentForAnna(), query("gpt-x"));

        assertThat(result.results()).extracting(r -> r.citation().chunkId()).containsExactly("chk_1_000");
        ChunkResult hit = result.results().getFirst();
        assertThat(hit.content()).contains("klient [PESEL] ma").doesNotContain("tok_");
        assertThat(hit.citation().catalogUrl()).isEqualTo("https://recanta.test/documents/doc_1?version=ver_1");

        KnowledgeUsageEvent event = store.usage.getFirst();
        assertThat(event.type()).isEqualTo(UsageType.RETRIEVED);
        assertThat(event.requestId()).isEqualTo(result.requestId());
        assertThat(event.caller().actorId()).isEqualTo("support-bot");
        assertThat(event.channel()).isEqualTo(Channel.MCP);
        assertThat(event.chunks()).extracting(UsedChunk::chunkId).containsExactly("chk_1_000");
        assertThat(event.grantId()).startsWith("grt_");
        assertThat(event.queryHash()).hasSize(64);
    }

    @Test
    void confidentialNeedsLocalModelAndAcknowledgedTrace() {
        activeGrant(Set.of("spc_docs"), 2, Anonymization.PSEUDONYMIZED);
        String grantId = store.grants.values().iterator().next().id();
        grants.approve(caller("steward-2", null, null), grantId);

        SearchResult local = retrieval.search(agentForAnna(), query("bielik-11b"));
        assertThat(local.results()).extracting(r -> r.citation().chunkId()).containsExactlyInAnyOrder("chk_1_000",
                "chk_1_001");
        assertThat(local.results()).anySatisfy(r -> assertThat(r.content()).contains(PESEL));

        store.brokerDown = true;
        assertThatThrownBy(() -> retrieval.search(agentForAnna(), query("bielik-11b")))
                .isInstanceOf(RetrievalDenied.class)
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(DenialReason.TRACE_UNAVAILABLE);
        assertThat(retrieval.search(agentForAnna(), query("gpt-x")).results()).hasSize(1);
    }

    @Test
    void deniesWithoutRelationGrantOrPurposeAndTracesDenials() {
        assertDenied(agentForAnna(), DenialReason.NO_ACCESSIBLE_SPACE);

        relations.write(List.of(new RelationTuple(RelationTuple.agent("support-bot"), "consumer",
                RelationTuple.space("spc_docs"), NOW.plus(Duration.ofDays(1)))));
        cache.invalidateAll();
        assertDenied(agentForAnna(), DenialReason.NO_GRANT);

        activeGrant(Set.of("spc_docs"), 1, Anonymization.MASKED);
        assertDenied(caller("anna", "support-bot", "marketing"), DenialReason.PURPOSE_NOT_ALLOWED);
        assertDenied(caller("bob", "support-bot", "customer-support"), DenialReason.NO_ACCESSIBLE_SPACE);

        assertThat(store.usage).extracting(KnowledgeUsageEvent::type).containsOnly(UsageType.DENIED);
        assertThat(store.usage).extracting(KnowledgeUsageEvent::denialReason).containsExactly(
                "NO_ACCESSIBLE_SPACE", "NO_GRANT", "PURPOSE_NOT_ALLOWED", "NO_ACCESSIBLE_SPACE");
        assertThat(store.searches).isZero();
    }

    @Test
    void killSwitchesApplyFromTheNextRequest() {
        activeGrant(Set.of("spc_docs"), 1, Anonymization.MASKED);
        assertThat(retrieval.search(agentForAnna(), query("gpt-x")).results()).hasSize(1);

        containment.onRecalled(new KnowledgeRecalled("acme", "rcl_1", RecallType.ERROR, Severity.HIGH,
                List.of("doc_1"), List.of("ver_1"), List.of(), null, false, List.of(), "wrong period", NOW));
        assertThat(retrieval.search(agentForAnna(), query("gpt-x")).results()).isEmpty();

        containment.onSpaceStatus(new SpaceStatusChanged("acme", "spc_docs", true, "leak", "steward-1", NOW));
        assertDenied(agentForAnna(), DenialReason.SPACE_FROZEN);

        containment.onSpaceStatus(new SpaceStatusChanged("acme", "spc_docs", false, "resolved", "steward-1", NOW));
        String grantId = store.grants.values().iterator().next().id();
        grants.suspend(caller("steward-1", null, null), grantId, "missing ACK");
        assertDenied(agentForAnna(), DenialReason.NO_GRANT);

        grants.revoke(caller("steward-1", null, null), grantId, "contract ended");
        assertDenied(agentForAnna(), DenialReason.NO_ACCESSIBLE_SPACE);
        assertThat(events).extracting(e -> ((GrantChanged) e.payload()).change())
                .containsExactly("APPROVED", "SUSPENDED", "REVOKED");
    }

    @Test
    void overdueRevocationSuspendsTheAgentUntilItAcknowledges() {
        activeGrant(Set.of("spc_docs"), 1, Anonymization.MASKED);
        String grantId = store.grants.values().iterator().next().id();

        grants.suspendForOverdueRevocation(new RevocationOverdue("acme", "rev_1", "rcl_1", "support-bot", NOW, NOW));
        assertDenied(agentForAnna(), DenialReason.NO_GRANT);

        grants.reinstateAfterAck(new RevocationAcked("acme", "rev_other", "support-bot", 2, NOW));
        assertDenied(agentForAnna(), DenialReason.NO_GRANT);

        grants.reinstateAfterAck(new RevocationAcked("acme", "rev_1", "support-bot", 2, NOW));
        assertThat(retrieval.search(agentForAnna(), query("gpt-x")).results()).hasSize(1);
        assertThat(store.grants.get(grantId).statusReason()).isNull();
        assertThat(audit).extracting(AuditEvent::action).contains("grant.suspended", "grant.reinstated");
    }

    @Test
    void returnsWholeDocumentOnlyWhenEveryChunkIsReadable() {
        store.chunks.remove("chk_1_001");
        store.chunk("chk_1_001", "spc_docs", "doc_1", "ver_1", 1, 1, "PUBLISHED",
                "ma trzydzieści dni. Koszt odesłania pokrywa klient.");
        activeGrant(Set.of("spc_docs"), 1, Anonymization.MASKED);
        RequestOrigin origin = new RequestOrigin(Channel.REST, "get_document", null);

        var view = retrieval.document(agentForAnna(), "doc_1", null, origin);

        assertThat(view.content()).isEqualTo("Zwrot towaru: klient [PESEL] ma trzydzieści dni. Koszt odesłania "
                + "pokrywa klient.");
        assertThat(view.requestId()).isEqualTo(store.usage.getLast().requestId());
        assertThatThrownBy(() -> retrieval.document(agentForAnna(), "doc_3", null, origin))
                .isInstanceOf(RetrievalDenied.class)
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(DenialReason.NOT_FOUND);
    }

    @Test
    void onlyStewardsManageGrants() {
        GrantRequest request = new GrantRequest("support-bot", Set.of("spc_docs"), Set.of("customer-support"), 1,
                Anonymization.MASKED, Set.of(), 8, NOW.plus(Duration.ofDays(30)));

        assertThatThrownBy(() -> grants.request(caller("anna", null, null), request))
                .isInstanceOf(GrantException.class);
        Grant pending = grants.request(caller("steward-1", null, null), request);
        assertThatThrownBy(() -> grants.approve(caller("steward-1", null, null), pending.id()))
                .isInstanceOf(GrantException.class);
        assertThat(relations.listObjects(RelationTuple.agent("support-bot"), "consumer", "space")).isEmpty();

        grants.approve(caller("owner-1", null, null), pending.id());
        assertThat(relations.listObjects(RelationTuple.agent("support-bot"), "consumer", "space"))
                .containsExactly("spc_docs");
        assertThat(audit).extracting(AuditEvent::action).containsExactly("grant.requested", "grant.approved");
    }

    @Test
    void listsSpacesWithTheirLevels() {
        activeGrant(Set.of("spc_docs"), 2, Anonymization.MASKED);
        grants.approve(caller("steward-2", null, null), store.grants.values().iterator().next().id());

        assertThat(retrieval.spaces(agentForAnna(), "bielik-11b")).singleElement()
                .satisfies(s -> assertThat(s.maxClassification()).isEqualTo(2));
        assertThat(retrieval.spaces(agentForAnna(), null)).singleElement()
                .satisfies(s -> assertThat(s.maxClassification()).isEqualTo(1));
    }

    @Test
    void simulatesTheOriginalCallerWithinTheReplacementVersionWithoutRecordingUsage() {
        activeGrant(Set.of("spc_docs"), 1, Anonymization.MASKED);
        store.chunk("chk_4_000", "spc_docs", "doc_1", "ver_4", 0, 1, "PUBLISHED", "Zwrot towaru: czternaście dni.");
        var steward = new CallerContext("acme", "service-account-steward-agent", null, "steward-agent", null, null,
                null, Set.of("knowledge:simulate"));

        List<ChunkResult> results = retrieval.simulate(steward, new Simulation("zwrot towaru", "anna", "support-bot",
                "customer-support", List.of("ver_4"), 8, "bielik-11b", "remediation rem_1"));

        assertThat(results).extracting(r -> r.citation().chunkId()).containsExactly("chk_4_000");
        assertThat(store.usage).isEmpty();
        assertThat(audit).last().satisfies(e -> {
            assertThat(e.action()).isEqualTo("knowledge.simulated");
            assertThat(e.actorId()).isEqualTo("steward-agent");
            assertThat(e.attributes()).containsEntry("user", "anna").containsEntry("chunks", "chk_4_000")
                    .containsEntry("reason", "remediation rem_1");
        });
        assertThatThrownBy(() -> retrieval.simulate(agentForAnna(), new Simulation("zwrot towaru", "anna",
                "support-bot", "customer-support", List.of(), 8, "bielik-11b", "x")))
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(DenialReason.MISSING_SCOPE);
        assertThatThrownBy(() -> retrieval.simulate(steward, new Simulation("zwrot towaru", "bob", "support-bot",
                "customer-support", List.of("ver_4"), 8, "bielik-11b", "x")))
                .isInstanceOf(RetrievalDenied.class);
    }

    private void assertDenied(CallerContext caller, DenialReason reason) {
        assertThatThrownBy(() -> retrieval.search(caller, query("gpt-x")))
                .isInstanceOf(RetrievalDenied.class)
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(reason);
    }
}
