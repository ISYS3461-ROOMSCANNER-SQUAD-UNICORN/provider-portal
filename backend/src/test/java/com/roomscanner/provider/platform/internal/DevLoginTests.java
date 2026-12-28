package com.roomscanner.provider.platform.internal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class DevLoginTests {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(DevLogin.class);

    @Test
    void deployedProfileCannotSkipLogin() {
        context.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("prod"))
                .withPropertyValues("app.dev.provider-id=provider-12")
                .run(ctx -> assertThat(ctx).hasFailed());
    }

    @Test
    void deployedProfileStartsWithoutTheStandIn() {
        context.withInitializer(ctx -> ctx.getEnvironment().setActiveProfiles("prod"))
                .run(ctx -> assertThat(ctx).hasNotFailed());
    }
}
