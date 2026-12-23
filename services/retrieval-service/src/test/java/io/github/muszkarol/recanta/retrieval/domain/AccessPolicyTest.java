package io.github.muszkarol.recanta.retrieval.domain;

import static io.github.muszkarol.recanta.retrieval.domain.GrantTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AccessPolicyTest {

    private static final ModelUse LOCAL = new ModelUse("bielik-11b", ModelHosting.LOCAL);
    private static final ModelUse EXTERNAL = new ModelUse("gpt-x", ModelHosting.EXTERNAL);

    private final Grant restricted = Grant.request("grt_1", "acme", "bot", Set.of("spc_1"), Set.of("support"), 3,
            Anonymization.MASKED, Set.of(), 8, GrantTest.NEXT_YEAR, "s1", NOW).approve("s2", NOW).approve("s3", NOW);

    @Test
    void levelIsTheLowerOfGrantAndModelCap() {
        assertThat(AccessPolicy.maxLevel(restricted, "support", LOCAL, NOW).maxLevel()).isEqualTo(3);
        assertThat(AccessPolicy.maxLevel(restricted, "support", EXTERNAL, NOW).maxLevel()).isEqualTo(1);
    }

    @Test
    void deniesOtherPurposesExpiredGrantsAndUnlistedModels() {
        assertThat(AccessPolicy.maxLevel(restricted, "marketing", LOCAL, NOW).reason())
                .isEqualTo(DenialReason.PURPOSE_NOT_ALLOWED);
        assertThat(AccessPolicy.maxLevel(restricted, null, LOCAL, NOW).allowed()).isFalse();
        assertThat(AccessPolicy.maxLevel(restricted, "support", LOCAL, Instant.parse("2028-01-01T00:00:00Z")).reason())
                .isEqualTo(DenialReason.NO_GRANT);

        Grant onlyBielik = Grant.request("grt_2", "acme", "bot", Set.of("spc_1"), Set.of("support"), 1,
                Anonymization.MASKED, Set.of("bielik-11b"), 8, GrantTest.NEXT_YEAR, "s1", NOW).approve("s2", NOW);
        assertThat(AccessPolicy.maxLevel(onlyBielik, "support", EXTERNAL, NOW).reason())
                .isEqualTo(DenialReason.MODEL_NOT_ALLOWED);
        assertThat(AccessPolicy.maxLevel(onlyBielik, "support", LOCAL, NOW).maxLevel()).isEqualTo(1);
    }
}
