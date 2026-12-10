package uk.gov.hmcts.opal.service.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.Types;
import java.util.Optional;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.entity.enforcement.EnforcementEntity;
import uk.gov.hmcts.opal.repository.EnforcementRepository;

@ExtendWith(MockitoExtension.class)
class EnforcementRepositoryServiceTest {

    @Mock
    private EnforcementRepository enforcementRepository;

    @Mock
    private DataSource dataSource;

    @InjectMocks
    private EnforcementRepositoryService service;

    @Test
    void shouldAcceptDocumentInstanceIdsOutputAndReturnEnforcementId() throws Exception {
        Connection connection = mock(Connection.class);
        CallableStatement statement = mock(CallableStatement.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareCall(anyString())).thenReturn(statement);
        when(statement.getLong(19)).thenReturn(456L);

        Long enforcementId = service.addDefendantAccountEnforcement(
            "COLLO", 123L, (short) 78, null, "ACCOUNT_ENQUIRY", null,
            "BU001", null, null, null, "{}", null, null, null, null, null, 0L);

        assertThat(enforcementId).isEqualTo(456L);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(connection).prepareCall(sql.capture());
        assertThat(sql.getValue().chars().filter(character -> character == '?').count()).isEqualTo(20L);
        verify(statement).registerOutParameter(19, Types.BIGINT);
        verify(statement).registerOutParameter(20, Types.ARRAY);
        verify(statement).execute();
        verify(statement).close();
        verify(connection).close();
    }

    @Test
    void shouldReturnMostRecentEnforcementWhenRepositoryProvidesOne() {
        // given
        Long defendantAccountId = 123L;
        String lastEnforcement = "RESULT_1";
        EnforcementEntity enforcement = mock(EnforcementEntity.class);

        when(enforcementRepository
            .findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId, lastEnforcement))
            .thenReturn(Optional.of(enforcement));

        // when
        Optional<EnforcementEntity> result = service.getEnforcementMostRecent(defendantAccountId, lastEnforcement);

        // then
        assertThat(result).isPresent();
        assertThat(result.get()).isSameAs(enforcement);
        verify(enforcementRepository).findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId,
            lastEnforcement);
    }

    @Test
    void shouldReturnEmptyWhenRepositoryReturnsEmpty() {
        // given
        Long defendantAccountId = 456L;
        String lastEnforcement = "RESULT_NONE";

        when(enforcementRepository
            .findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId, lastEnforcement))
            .thenReturn(Optional.empty());

        // when
        Optional<EnforcementEntity> result = service.getEnforcementMostRecent(defendantAccountId, lastEnforcement);

        // then
        assertThat(result).isEmpty();
        verify(enforcementRepository).findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId,
            lastEnforcement);
    }

    @Test
    void shouldCallRepositoryWhenArgumentsAreNull() {
        // given
        Long defendantAccountId = null;
        String lastEnforcement = null;

        when(enforcementRepository
            .findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId, lastEnforcement))
            .thenReturn(Optional.empty());

        // when
        Optional<EnforcementEntity> result = service.getEnforcementMostRecent(defendantAccountId, lastEnforcement);

        // then
        assertThat(result).isEmpty();
        verify(enforcementRepository).findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(defendantAccountId,
            lastEnforcement);
    }
}
