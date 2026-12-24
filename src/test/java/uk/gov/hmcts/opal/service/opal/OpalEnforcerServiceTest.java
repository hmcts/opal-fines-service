package uk.gov.hmcts.opal.service.opal;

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
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.mapper.OpalEnforcerMapper;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;

@ExtendWith(MockitoExtension.class)
class OpalEnforcerServiceTest {

    @Mock
    private OpalEnforcerRepository repository;
    private OpalEnforcerService service;

    @BeforeEach
    void setUp() {
        service = new OpalEnforcerService(repository, Mappers.getMapper(OpalEnforcerMapper.class));
    }

    @Test
    void detailMapsTheModeSpecificIdentifier() {
        var entity = OpalEnforcerEntity.builder().enforcerCode((short) 21)
            .name("Test enforcer").build();
        when(repository.findById((short) 21)).thenReturn(Optional.of(entity));
        var response = service.getEnforcerByCode((short) 21);
        assertThat(response.getEnforcerCode()).isEqualTo((short) 21);
        assertThat(response.getEnforcerId()).isNull();
    }

    @Test
    void missingDetailReturnsNotFound() {
        assertThatThrownBy(() -> service.getEnforcerByCode((short) 21))
            .isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    void wrongModeDetailReturnsNotFound() {
        assertThatThrownBy(() -> service.getEnforcerById(55L))
            .isInstanceOf(EntityNotFoundException.class);
    }
}
