package com.roomscanner.provider.platform.internal;

import com.roomscanner.provider.platform.CpConnection;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CpConfigurationTests {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(CpConfiguration.class);

    @Test
    void realModeIsDefaultAndNeverFallsBackToMock() {
        context.run(ctx -> {
            var connection = ctx.getBean(CpConnection.class);
            assertThat(connection.mockEnabled()).isFalse();
            assertThat(connection.configured()).isFalse();
            assertThatThrownBy(connection::requireBaseUrl).isInstanceOf(IllegalStateException.class);
        });
    }

    @Test
    void realModeUsesConfiguredPartnerUrl() {
        context.withPropertyValues("app.cp.base-url=https://cp.example/partner/v1").run(ctx ->
                assertThat(ctx.getBean(CpConnection.class).requireBaseUrl().toString()).isEqualTo("https://cp.example/partner/v1"));
    }

    @Test
    void localSwitchChoosesTheDockerMockWithoutChangingTheRealUrl() {
        context.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("local"))
                .withPropertyValues("app.cp.mock-enabled=true", "app.cp.base-url=https://cp.example/partner/v1",
                        "app.cp.mock-base-url=http://cp-mock:8091/partner/v1")
                .run(ctx -> {
                    assertThat(ctx.getBean(CpConnection.class).mockEnabled()).isTrue();
                    assertThat(ctx.getBean(CpConnection.class).requireBaseUrl().toString()).isEqualTo("http://cp-mock:8091/partner/v1");
                });
    }

    @Test
    void deployedProfileCannotAccidentallyEnableFakeCp() {
        context.withPropertyValues("app.cp.mock-enabled=true").run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void invalidRealUrlFailsInsteadOfSilentlyUsingFakeCp() {
        context.withPropertyValues("app.cp.base-url=file:///tmp/partner/v1").run(ctx -> assertThat(ctx).hasFailed());
    }
}
