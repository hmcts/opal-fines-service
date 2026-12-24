package uk.gov.hmcts.opal.service.blobstore;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobServiceClient;
import com.azure.storage.blob.BlobServiceClientBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AzureStorageConfig {

    @Value("${opal.report.storage.connection-string}")
    private String connectionString;

    @Bean
    public BlobServiceClient blobServiceClient() {
        return new BlobServiceClientBuilder()
            .connectionString(connectionString)
            .buildClient();
    }

    @Bean
    public BlobClient roleMappingBlobClient(
        BlobServiceClient blobServiceClient,
        @Value("${opal.role-mapping.storage.container}") String container,
        @Value("${opal.role-mapping.storage.blob-name}") String blobName
    ) {
        return blobServiceClient.getBlobContainerClient(container).getBlobClient(blobName);
    }
}
