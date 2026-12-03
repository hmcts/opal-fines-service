package uk.gov.hmcts.opal.service.opal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.openapitools.jackson.nullable.JsonNullable;
import uk.gov.hmcts.opal.entity.OpalWriteOffCategory;
import uk.gov.hmcts.opal.entity.OpalWriteOffCodeEntity;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesCategory;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesEntry;
import uk.gov.hmcts.opal.mapper.WriteOffCodesMapper;
import uk.gov.hmcts.opal.repository.OpalWriteOffCodeRepository;

@ExtendWith(MockitoExtension.class)
class OpalWriteOffCodesServiceTest {

    @Mock
    private OpalWriteOffCodeRepository repository;

    @Spy
    private WriteOffCodesMapper mapper = Mappers.getMapper(WriteOffCodesMapper.class);

    @InjectMocks
    private OpalWriteOffCodesService service;

    @Test
    void returnsFullCatalogueWithStoredDescriptionsAndExplicitNulls() {
        when(repository.findAllByOrderByWriteOffCodeIdAsc()).thenReturn(List.of(
            new OpalWriteOffCodeEntity("AMTCON", "Consolidated", OpalWriteOffCategory.SYSTEM),
            new OpalWriteOffCodeEntity("JCAM-A", "Unknown Whereabouts", OpalWriteOffCategory.ADMIN),
            new OpalWriteOffCodeEntity("NULLFIX", null, null)
        ));

        List<WriteOffCodesEntry> entries = service.getWriteOffCodes(null).getWriteOffCodes();

        assertThat(entries).containsExactly(
            new WriteOffCodesEntry().writeOffCodeId("AMTCON").reasonDescription("Consolidated")
                .category(WriteOffCodesCategory.SYSTEM),
            new WriteOffCodesEntry().writeOffCodeId("JCAM-A").reasonDescription("Unknown Whereabouts")
                .category(WriteOffCodesCategory.ADMIN),
            new WriteOffCodesEntry().writeOffCodeId("NULLFIX").reasonDescription(null).category(null)
        );
        assertThat(entries.getLast().getReasonDescription()).isEqualTo(JsonNullable.of(null));
        assertThat(entries.getLast().getCategory()).isEqualTo(JsonNullable.of(null));
        verify(repository).findAllByOrderByWriteOffCodeIdAsc();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void filtersByTheDistinctRequestedCategories() {
        Set<OpalWriteOffCategory> categories = Set.of(OpalWriteOffCategory.ADMIN, OpalWriteOffCategory.JUDICIAL);
        when(repository.findByCategoryInOrderByWriteOffCodeIdAsc(categories)).thenReturn(List.of(
            new OpalWriteOffCodeEntity("JCAM-A", "Unknown Whereabouts", OpalWriteOffCategory.ADMIN),
            new OpalWriteOffCodeEntity("REMITT", "Remitted", OpalWriteOffCategory.JUDICIAL)
        ));

        List<WriteOffCodesEntry> entries = service.getWriteOffCodes(
            List.of(WriteOffCodesCategory.ADMIN, WriteOffCodesCategory.JUDICIAL, WriteOffCodesCategory.ADMIN)
        ).getWriteOffCodes();

        assertThat(entries).extracting(WriteOffCodesEntry::getWriteOffCodeId).containsExactly("JCAM-A", "REMITT");
        assertThat(entries.getLast().getCategory()).isEqualTo(JsonNullable.of(WriteOffCodesCategory.JUDICIAL));
        verify(repository).findByCategoryInOrderByWriteOffCodeIdAsc(categories);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void returnsAnEmptyListForNoMatchingRows() {
        when(repository.findByCategoryInOrderByWriteOffCodeIdAsc(Set.of(OpalWriteOffCategory.SYSTEM)))
            .thenReturn(List.of());

        assertThat(service.getWriteOffCodes(List.of(WriteOffCodesCategory.SYSTEM)).getWriteOffCodes()).isEmpty();
    }
}
