package uk.gov.hmcts.opal.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "opal.ant-csv-processor.service-bus")
public class AntCsvProcessorServiceBusProperties {

    private String queueName;
}
