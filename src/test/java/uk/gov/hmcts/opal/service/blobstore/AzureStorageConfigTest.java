package uk.gov.hmcts.opal.service.blobstore;

import static org.assertj.core.api.Assertions.assertThat;

import com.azure.storage.blob.BlobClient;
import com.azure.storage.blob.BlobServiceClient;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class AzureStorageConfigTest {

    @Test
    void roleMappingUsesConfiguredBlobInTheSharedStorageAccount() {
        new ApplicationContextRunner()
            .withUserConfiguration(AzureStorageConfig.class)
            .withPropertyValues(
                "opal.report.storage.connection-string=UseDevelopmentStorage=true",
                "opal.role-mapping.storage.container=rolemapping",
                "opal.role-mapping.storage.blob-name=legacy-roles.csv")
            .run(context -> {
                assertThat(context).hasSingleBean(BlobClient.class);
                BlobClient client = context.getBean(BlobClient.class);
                BlobServiceClient storage = context.getBean(BlobServiceClient.class);

                assertThat(client.getBlobUrl()).isEqualTo(storage.getAccountUrl() + "/rolemapping/legacy-roles.csv");
            });
    }
}
