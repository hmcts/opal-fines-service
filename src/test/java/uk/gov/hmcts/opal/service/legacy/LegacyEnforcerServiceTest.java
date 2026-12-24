package uk.gov.hmcts.opal.service.legacy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.entity.EnforcerLegacyEntity;
import uk.gov.hmcts.opal.mapper.LegacyEnforcerMapper;
import uk.gov.hmcts.opal.repository.EnforcerRepository;

@ExtendWith(MockitoExtension.class)
class LegacyEnforcerServiceTest {

    @Mock
    private EnforcerRepository repository;
    private LegacyEnforcerService service;

    @BeforeEach
    void setUp() {
        service = new LegacyEnforcerService(repository, Mappers.getMapper(LegacyEnforcerMapper.class));
    }

    @Test
    void detailMapsTheModeSpecificIdentifier() {
        var entity = EnforcerLegacyEntity.builder().enforcerCode((short) 21)
            .enforcerId(55L)
            .name("Test enforcer").build();
        when(repository.findById(55L)).thenReturn(Optional.of(entity));
        var response = service.getEnforcerById(55L);
        assertThat(response.getEnforcerCode()).isEqualTo((short) 21);
        assertThat(response.getEnforcerId()).isEqualTo(55L);
    }

    @Test
    void missingDetailReturnsNotFound() {
        assertThatThrownBy(() -> service.getEnforcerById(55L))
            .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void wrongModeDetailReturnsNotFound() {
        assertThatThrownBy(() -> service.getEnforcerByCode((short) 21))
            .isInstanceOf(EntityNotFoundException.class);
    }
}
