package uk.gov.hmcts.opal.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

class FeatureFlagsTest {

    @Test
    void defaultValueProperty_returnsCorrectPropertyKey() {
        assertEquals("launchdarkly.default-flag-values.release-1a", FeatureFlags.defaultValueProperty("release-1a"));
    }

    @Test
    void release1a13DefaultUsesRuntimeFlagWhenSet() throws IOException {
        String defaultValueProperty = FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY;
        MockEnvironment environment = new MockEnvironment();
        new YamlPropertySourceLoader().load("application", new ClassPathResource("application.yaml"))
            .forEach(environment.getPropertySources()::addLast);

        assertEquals(Boolean.FALSE, environment.getProperty(defaultValueProperty, Boolean.class));

        environment.setProperty("RELEASE_1A_1_3_ENABLED", "true");

        assertEquals(Boolean.TRUE, environment.getProperty(defaultValueProperty, Boolean.class));
    }

    @Test
    void release1b11Constants_matchLaunchDarklyKeyAndDefaultProperty() {
        assertEquals("release-1b-1-1", FeatureFlags.RELEASE_1B_1_1);
        assertEquals(
            "launchdarkly.default-flag-values.release-1b-1-1",
            FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY
        );
    }
}
