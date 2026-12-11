package uk.gov.hmcts.opal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.release.Release1CEnabled;

class SharedClockIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {

    @Test
    void defaultsToCurrentUtcTime() {
        Instant before = Instant.now();
        Instant actual = clock.instant();
        Instant after = Instant.now();

        assertThat(clock.getZone()).isEqualTo(ZoneOffset.UTC);
        assertThat(actual).isBetween(before, after);
    }

    @Test
    void zoneConversionPreservesOverriddenInstant() {
        Instant fixed = Instant.parse("2026-04-07T10:15:30Z");
        doReturn(fixed).when(clock).instant();

        Clock converted = clock.withZone(ZoneId.of("Europe/London"));

        assertThat(converted.getZone()).isEqualTo(ZoneId.of("Europe/London"));
        assertThat(converted.instant()).isEqualTo(fixed);
    }
}
