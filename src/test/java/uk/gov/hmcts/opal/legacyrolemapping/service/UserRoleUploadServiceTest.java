package uk.gov.hmcts.opal.legacyrolemapping.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.azure.storage.blob.BlobClient;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.legacyrolemapping.dto.ParsedUserMappingDto;

@ExtendWith(MockitoExtension.class)
class UserRoleUploadServiceTest {

    private static final String HEADERS = "email_address,business_unit_id,role_id\n";
    private static final String FIRST_USER = "first@example.invalid,65,1\n";
    private static final String SECOND_USER = "second@example.invalid,66,2\n";
    private static final ParsedUserMappingDto FIRST_MAPPING =
        new ParsedUserMappingDto("first@example.invalid", Map.of("1", Set.of("65")));
    private static final ParsedUserMappingDto SECOND_MAPPING =
        new ParsedUserMappingDto("second@example.invalid", Map.of("2", Set.of("66")));

    @Mock
    private BlobClient blobClient;

    private UserRoleUploadService service;

    @BeforeEach
    void setUp() {
        service = new UserRoleUploadService(blobClient, new UserRoleMappingParserService());
    }

    @Test
    void uploadsOriginalCsvWhenAllMappingsAreValid() {
        MockMultipartFile file = csv(HEADERS + FIRST_USER);
        doAnswer(invocation -> {
            InputStream stream = invocation.getArgument(0);
            assertThat(stream.readAllBytes()).isEqualTo(file.getBytes());
            return null;
        }).when(blobClient).upload(any(InputStream.class), eq(file.getSize()), eq(true));

        var result = service.validateAndUploadRoleMappingCsv(file);

        assertThat(result.validUsers()).containsExactly(FIRST_MAPPING);
        assertThat(result.invalidEmails()).isEmpty();
        verify(blobClient).upload(any(InputStream.class), eq(file.getSize()), eq(true));
    }

    @Test
    void skipsUploadWhenFileHasNoMappings() {
        var result = service.validateAndUploadRoleMappingCsv(csv(HEADERS));

        assertThat(result.validUsers()).isEmpty();
        assertThat(result.invalidEmails()).isEmpty();
        verifyNoInteractions(blobClient);
    }

    @Test
    void skipsUploadWhenAUserIsInvalidEvenWithOtherValidMappings() {
        var result = service.validateAndUploadRoleMappingCsv(csv(HEADERS + FIRST_USER + SECOND_USER + FIRST_USER));

        assertThat(result.validUsers()).containsExactly(SECOND_MAPPING);
        assertThat(result.invalidEmails()).containsExactly("first@example.invalid");
        verifyNoInteractions(blobClient);
    }

    @Test
    void returnsBadRequestWhenFileCannotBeRead() throws IOException {
        MultipartFile file = mock(MultipartFile.class);
        IOException readFailure = new IOException("Could not read the upload");
        when(file.getInputStream()).thenThrow(readFailure);

        assertThatThrownBy(() -> service.validateAndUploadRoleMappingCsv(file))
            .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(exception.getReason()).isEqualTo("Failed to parse role mapping file");
                assertThat(exception).hasCause(readFailure);
            });
        verifyNoInteractions(blobClient);
    }

    private static MockMultipartFile csv(String content) {
        return new MockMultipartFile("file", "role-mapping.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }
}
