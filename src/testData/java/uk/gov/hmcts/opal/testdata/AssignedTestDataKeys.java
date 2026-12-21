package uk.gov.hmcts.opal.testdata;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * Allocates assigned keys across threads in the test JVM, which owns its disposable database.
 */
final class AssignedTestDataKeys {

    private static final AtomicInteger NEXT_BUSINESS_UNIT_ID = new AtomicInteger(-1);
    private static final AtomicInteger NEXT_RESULT_ID = new AtomicInteger(1);

    private AssignedTestDataKeys() {
    }

    static short businessUnitId() {
        int id = NEXT_BUSINESS_UNIT_ID.getAndDecrement();
        if (id < Short.MIN_VALUE) {
            throw new IllegalStateException("Test business-unit key range exhausted");
        }
        return (short) id;
    }

    static String resultId() {
        int id = NEXT_RESULT_ID.getAndIncrement();
        if (id > 0xFFFFF) {
            throw new IllegalStateException("Test result key range exhausted");
        }
        return "~%05X".formatted(id);
    }
}
