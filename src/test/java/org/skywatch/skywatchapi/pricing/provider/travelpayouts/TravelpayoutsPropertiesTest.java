package org.skywatch.skywatchapi.pricing.provider.travelpayouts;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.ConfigurationPropertiesAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class TravelpayoutsPropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConfigurationPropertiesAutoConfiguration.class))
            .withUserConfiguration(TestConfiguration.class);

    @Test
    void bindsDefaultValues() {
        contextRunner.run(context -> {
            TravelpayoutsProperties properties = context.getBean(TravelpayoutsProperties.class);

            assertThat(properties.isEnabled()).isFalse();
            assertThat(properties.getToken()).isNull();
            assertThat(properties.getBaseUrl()).hasToString("https://api.travelpayouts.com");
            assertThat(properties.getMarket()).isNull();
            assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(15));
            assertThat(properties.getMaxAttempts()).isEqualTo(3);
            assertThat(properties.getBaseBackoff()).isEqualTo(Duration.ofSeconds(2));
            assertThat(properties.isGzipEnabled()).isTrue();
        });
    }

    @Test
    void bindsExplicitPropertyValues() {
        contextRunner
                .withPropertyValues(
                        "skywatch.pricing.providers.travelpayouts.enabled=true",
                        "skywatch.pricing.providers.travelpayouts.token=test-token",
                        "skywatch.pricing.providers.travelpayouts.base-url=https://api.test.travelpayouts.local",
                        "skywatch.pricing.providers.travelpayouts.market=us",
                        "skywatch.pricing.providers.travelpayouts.connect-timeout=7s",
                        "skywatch.pricing.providers.travelpayouts.read-timeout=25s",
                        "skywatch.pricing.providers.travelpayouts.max-attempts=5",
                        "skywatch.pricing.providers.travelpayouts.base-backoff=4s",
                        "skywatch.pricing.providers.travelpayouts.gzip-enabled=false"
                )
                .run(context -> {
                    TravelpayoutsProperties properties = context.getBean(TravelpayoutsProperties.class);

                    assertThat(properties.isEnabled()).isTrue();
                    assertThat(properties.getToken()).isEqualTo("test-token");
                    assertThat(properties.getBaseUrl()).hasToString("https://api.test.travelpayouts.local");
                    assertThat(properties.getMarket()).isEqualTo("us");
                    assertThat(properties.getConnectTimeout()).isEqualTo(Duration.ofSeconds(7));
                    assertThat(properties.getReadTimeout()).isEqualTo(Duration.ofSeconds(25));
                    assertThat(properties.getMaxAttempts()).isEqualTo(5);
                    assertThat(properties.getBaseBackoff()).isEqualTo(Duration.ofSeconds(4));
                    assertThat(properties.isGzipEnabled()).isFalse();
                });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(TravelpayoutsProperties.class)
    static class TestConfiguration {
    }
}
