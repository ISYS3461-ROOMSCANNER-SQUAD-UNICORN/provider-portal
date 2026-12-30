package com.roomscanner.provider.platform.internal;

import java.time.Duration;
import io.lettuce.core.ClientOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.data.redis.connection.RedisPassword;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
class RedisConfiguration {
    @Bean
    LettuceConnectionFactory loginRedisConnectionFactory(Environment environment) {
        return connection(environment, "app.redis.login");
    }

    @Bean @Primary
    LettuceConnectionFactory cacheRedisConnectionFactory(Environment environment) {
        return connection(environment, "app.redis.cache");
    }

    @Bean
    StringRedisTemplate loginRedisTemplate(
            @Qualifier("loginRedisConnectionFactory") LettuceConnectionFactory connection) {
        return new StringRedisTemplate(connection);
    }

    @Bean @Primary
    StringRedisTemplate cacheRedisTemplate(
            @Qualifier("cacheRedisConnectionFactory") LettuceConnectionFactory connection) {
        return new StringRedisTemplate(connection);
    }

    private LettuceConnectionFactory connection(Environment environment, String prefix) {
        var config = new RedisStandaloneConfiguration(
                environment.getRequiredProperty(prefix + ".host"),
                environment.getRequiredProperty(prefix + ".port", Integer.class));
        config.setPassword(RedisPassword.of(environment.getRequiredProperty(prefix + ".password")));
        // Give up quickly when Redis is down. Waiting would hold up every other request too.
        var client = LettuceClientConfiguration.builder()
                .commandTimeout(Duration.ofMillis(500))
                .clientOptions(ClientOptions.builder()
                        .disconnectedBehavior(ClientOptions.DisconnectedBehavior.REJECT_COMMANDS).build())
                .build();
        return new LettuceConnectionFactory(config, client);
    }
}
