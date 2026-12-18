package uk.gov.hmcts.opal.dto;

import java.math.BigDecimal;
import java.util.List;

public record WriteOffCommand(
    long expectedVersion,
    String category,
    String reasonCode,
    String details,
    List<ImpositionAmount> impositions
) {
    public WriteOffCommand {
        impositions = List.copyOf(impositions);
    }

    public record ImpositionAmount(long id, BigDecimal amount) {
    }
}
