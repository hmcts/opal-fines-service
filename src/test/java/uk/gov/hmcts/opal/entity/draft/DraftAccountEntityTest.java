package uk.gov.hmcts.opal.entity.draft;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.PUBLISHING_FAILURE_RESOLVED;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.SUBMITTED;

import java.sql.Array;
import java.sql.CallableStatement;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.HashMap;
import org.hibernate.boot.spi.BootstrapContext;
import org.hibernate.jpa.boot.spi.IntegratorProvider;
import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.spi.TypeConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.opal.config.DatabaseConfiguration;

class DraftAccountEntityTest {

    @Test
    void shouldResolveAndExtractDocumentInstanceArrayOutput() throws Exception {
        var properties = new HashMap<String, Object>();
        new DatabaseConfiguration().documentInstanceArrayType().customize(properties);
        TypeConfiguration types = new TypeConfiguration();
        BootstrapContext bootstrapContext = mock(BootstrapContext.class);
        when(bootstrapContext.getTypeConfiguration()).thenReturn(types);
        IntegratorProvider provider = (IntegratorProvider) properties.get("hibernate.integrator_provider");
        provider.getIntegrators().forEach(integrator -> integrator.integrate(null, bootstrapContext, null));

        var arrayType = types.getBasicTypeForJavaType(Long[].class);
        assertThat(arrayType).isNotNull();
        assertThat(arrayType.getJdbcType().getJdbcTypeCode()).isEqualTo(Types.ARRAY);

        CallableStatement statement = mock(CallableStatement.class);
        Array array = mock(Array.class);
        when(statement.getArray(7)).thenReturn(array);
        when(array.getArray()).thenReturn(new Long[] {456L, 789L});

        Long[] ids = arrayType.getJdbcValueExtractor().extract(statement, 7, mock(WrapperOptions.class));

        assertThat(ids).containsExactly(456L, 789L);
    }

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
        assertThat(draftAccount.getAccountStatusDate()).isEqualTo(LocalDateTime.of(2026, Month.JULY, 20, 0, 0));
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
