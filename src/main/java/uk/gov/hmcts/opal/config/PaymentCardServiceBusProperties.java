package uk.gov.hmcts.opal.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "opal.payment-card-requests.service-bus")
@Data
public class PaymentCardServiceBusProperties {

    private String queueName;
}