package uk.gov.hmcts.opal.legacyrolemapping.service;

import com.azure.storage.blob.BlobClient;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.legacyrolemapping.dto.MappingFileProcessingResultDto;

@Service
@RequiredArgsConstructor
public class UserRoleUploadService {

    private final BlobClient blobClient;
    private final UserRoleMappingParserService userRoleMappingParser;

    public MappingFileProcessingResultDto validateAndUploadRoleMappingCsv(MultipartFile file) {
        MappingFileProcessingResultDto roleMappingResponseDto;
        try (Reader reader = new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8)) {
            roleMappingResponseDto = userRoleMappingParser.parse(reader);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to parse role mapping file", e);
        }

        if (!roleMappingResponseDto.validUsers().isEmpty()
            && roleMappingResponseDto.invalidEmails().isEmpty()) {
            try (InputStream inputStream = file.getInputStream()) {
                blobClient.upload(inputStream, file.getSize(), true);
            } catch (IOException | RuntimeException e) {
                // The SDK can propagate transport exceptions outside its own exception hierarchy.
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Failed to store role mapping file");
            }
        }

        return roleMappingResponseDto;
    }

}
