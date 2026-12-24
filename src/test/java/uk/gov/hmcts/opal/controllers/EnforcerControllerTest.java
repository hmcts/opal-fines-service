package uk.gov.hmcts.opal.controllers;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import uk.gov.hmcts.opal.generated.model.EnforcersReferenceDataResponse;
import uk.gov.hmcts.opal.generated.model.EnforcersSearchCriteria;
import uk.gov.hmcts.opal.generated.model.EnforcersObject;
import uk.gov.hmcts.opal.generated.model.EnforcersSummary;
import uk.gov.hmcts.opal.service.proxy.EnforcerServiceProxy;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcerControllerTest {

    @Mock
    private EnforcerServiceProxy enforcerService;

    @InjectMocks
    private EnforcerController enforcerController;

    @Test
    void testGetEnforcer_Success() {
        // Arrange
        EnforcersObject entity = EnforcersObject.builder().build();

        when(enforcerService.getEnforcerById(any(Long.class))).thenReturn(entity);

        // Act
        ResponseEntity<EnforcersObject> response = enforcerController.getEnforcerById(1L);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(entity, response.getBody());
        verify(enforcerService, times(1)).getEnforcerById(any(Long.class));
    }

    @Test
    void testSearchEnforcers_Success() {
        // Arrange
        EnforcersObject entity = EnforcersObject.builder().build();
        List<EnforcersObject> enforcerList = List.of(entity);

        when(enforcerService.searchEnforcers(any())).thenReturn(enforcerList);

        // Act
        EnforcersSearchCriteria searchDto = EnforcersSearchCriteria.builder().build();
        ResponseEntity<List<EnforcersObject>> response = enforcerController.postEnforcersSearch(searchDto);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(enforcerList, response.getBody());
        verify(enforcerService, times(1)).searchEnforcers(any());
    }

    @Test
    void testGetEnforcersRefData_Success() {
        // Arrange
        EnforcersSummary refData = EnforcersSummary.builder().enforcerId(1L).enforcerCode((short) 2)
            .name("Enforcers Ltd").nameCy("Enforcers Wales Ltd").build();
        List<EnforcersSummary> refDataList = List.of(refData);

        var data = EnforcersReferenceDataResponse.builder().count(1).refData(refDataList).build();
        when(enforcerService.getReferenceData(any())).thenReturn(data);

        // Act
        String filter = "Enforcers";
        ResponseEntity<EnforcersReferenceDataResponse> response = enforcerController
            .getEnforcersRefData(filter);

        // Assert
        assertEquals(HttpStatus.OK, response.getStatusCode());
        EnforcersReferenceDataResponse refDataResults = response.getBody();
        assertEquals(1, refDataResults.getCount());
        assertEquals(refDataList, refDataResults.getRefData());
        verify(enforcerService, times(1)).getReferenceData(any());
    }
}
