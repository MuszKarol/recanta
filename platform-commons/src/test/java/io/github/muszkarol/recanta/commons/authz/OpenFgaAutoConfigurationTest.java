package io.github.muszkarol.recanta.commons.authz;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class OpenFgaAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OpenFgaAutoConfiguration.class));

    @Test
    void worksWithoutARestClientBuilderBean() {
        runner.withPropertyValues("recanta.openfga.api-url=http://openfga:8080", "recanta.openfga.store-id=s1")
                .run(context -> assertThat(context).hasSingleBean(Relations.class));
    }

    @Test
    void staysOffWithoutAStore() {
        runner.withPropertyValues("recanta.openfga.api-url=http://openfga:8080")
                .run(context -> assertThat(context).doesNotHaveBean(Relations.class));
    }
}
