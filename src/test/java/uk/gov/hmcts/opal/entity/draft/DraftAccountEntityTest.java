package uk.gov.hmcts.opal.entity.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertThrows;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.APPROVED;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.PUBLISHING_FAILURE_RESOLVED;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.SUBMITTED;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DraftAccountEntityTest {

    @ParameterizedTest
    @CsvSource({"SUBMITTED, APPROVED", "PUBLISHING_FAILED, PUBLISHING_FAILURE_RESOLVED"})
    void changeStatus_valid(DraftAccountStatus oldStatus, DraftAccountStatus newStatus) {
        // Arrange
        Clock clock = Clock.fixed(Instant.parse("2026-07-20T00:00:00Z"), ZoneOffset.UTC);
        DraftAccountEntity draftAccount = DraftAccountEntity.builder()
            .accountStatus(oldStatus)
            .accountStatusDate(LocalDateTime.of(2026, Month.JANUARY, 1, 0, 0))
            .build();

        // Act
        draftAccount.changeStatus(newStatus, clock);

        // Assert
        assertThat(draftAccount.getAccountStatus()).isEqualTo(newStatus);
        assertThat(draftAccount.getAccountStatusDate()).isEqualTo(LocalDateTime.of(2026, Month.JULY, 20, 0, 0 ));
    }

    @Test
    void changeStatus_invalid() {
        // Arrange
        Clock clock = Clock.fixed(Instant.parse("2026-07-20T00:00:00Z"), ZoneOffset.UTC);
        DraftAccountEntity draftAccount = DraftAccountEntity.builder()
            .accountStatus(SUBMITTED)
            .accountStatusDate(LocalDateTime.of(2026, Month.JANUARY, 1, 0, 0))
            .build();

        // Act + Assert
        assertThrows(IllegalArgumentException.class,
            () -> draftAccount.changeStatus(PUBLISHING_FAILURE_RESOLVED, clock));
    }
}
