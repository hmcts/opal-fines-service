package uk.gov.hmcts.opal.util;

import java.math.BigInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import uk.gov.hmcts.opal.exception.ResourceConflictException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VersionUtilsTest {

    @Test
    void testVerifyVersions_success() {
        Versioned entity = new UtilVersioned(1L);
        Versioned dto = new UtilVersioned(1L);
        VersionUtils.verifyVersions(entity, dto, "test id", "testVerifyVersions_success");
    }

    @Test
    void testVerifyVersions_fail() {
        Versioned entity = new UtilVersioned(1L);
        Versioned dto = new UtilVersioned(2L);

        ObjectOptimisticLockingFailureException rte = assertThrows(ObjectOptimisticLockingFailureException.class, () ->
            VersionUtils.verifyVersions(entity, dto, "test id", "testVerifyVersions_fail")
        );

        assertEquals("uk.gov.hmcts.opal.entity.draft.DraftAccountEntity", rte.getPersistentClassName());
        assertEquals("test id", rte.getIdentifier());
        assertEquals(":testVerifyVersions_fail: Versions do not match for: UtilVersioned 'test id'; "
                         + "DB version: 1, supplied update version: 2", rte.getMessage());
    }

    @Test
    void testVerifyUpdated_success() {
        Versioned entity = new UtilVersioned(2L);
        Versioned dto = new UtilVersioned(1L);
        VersionUtils.verifyUpdated(entity, dto, "test id", "testVerifyVersions_success");
    }

    @Test
    void testVerifyUpdated_fail() {
        Versioned entity = new UtilVersioned(2L);
        Versioned dto = new UtilVersioned(2L);

        ResourceConflictException rte = assertThrows(ResourceConflictException.class, () ->
            VersionUtils.verifyUpdated(entity, dto, "test id", "testVerifyVersions_fail")
        );

        assertEquals("UtilVersioned", rte.getResourceType());
        assertEquals("test id", rte.getResourceId());
        assertEquals("No differences detected between DB state and requested update.",
                     rte.getConflictReason());
    }

    @Test
    void comparesLongValuesWithBigIntegerVersions() {
        Versioned entity = new UtilVersioned(1000L);

        assertTrue(VersionUtils.versionsAreEqual(entity, 1000L));
        assertFalse(VersionUtils.versionsAreEqual(entity, 1001L));
        assertTrue(VersionUtils.versionsAreNotEqual(entity, 1001L));
        assertFalse(VersionUtils.versionsAreNotEqual(entity, 1000L));
    }

    @Test
    void verifiesLongVersionsThroughExistingConflictHandling() {
        Versioned entity = new UtilVersioned(1000L);

        VersionUtils.verifyVersions(entity, 1000L, 1L, "update");
        VersionUtils.verifyIfMatch(entity, 1000L, 1L, "update");
        VersionUtils.verifyUpdated(new UtilVersioned(1001L), 1000L, 1L, "update");

        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyVersions(entity, 999L, 1L, "update"));
        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyIfMatch(entity, 999L, 1L, "update"));
        assertThrows(ResourceConflictException.class,
            () -> VersionUtils.verifyUpdated(entity, 1000L, 1L, "update"));
    }

    @Test
    void nullLongKeepsExistingBigIntegerComparisonBehaviour() {
        Versioned entity = new UtilVersioned(1000L);
        Long suppliedVersion = null;

        assertFalse(VersionUtils.versionsAreEqual(entity, suppliedVersion));
        assertTrue(VersionUtils.versionsAreNotEqual(entity, suppliedVersion));
        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyVersions(entity, suppliedVersion, 1L, "update"));
        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyIfMatch(entity, suppliedVersion, 1L, "update"));
        VersionUtils.verifyUpdated(entity, suppliedVersion, 1L, "update");
    }

    @Test
    void parsesQuotedLongAndRangeBoundaries() {
        assertEquals(42L, VersionUtils.extractLong(" \"42\" "));
        assertEquals(Long.MAX_VALUE, VersionUtils.extractLong(Long.toString(Long.MAX_VALUE)));
        assertEquals(Long.MIN_VALUE, VersionUtils.extractLong(Long.toString(Long.MIN_VALUE)));
        assertEquals(42L, VersionUtils.extractOptionalLong("42").orElseThrow());
    }

    @Test
    void missingLongIsOptionalOnlyWhenRequested() {
        assertTrue(VersionUtils.extractOptionalLong(null).isEmpty());
        assertThrows(NumberFormatException.class, () -> VersionUtils.extractLong(null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "abc", "9223372036854775808", "-9223372036854775809"})
    void rejectsInvalidOrOverflowingLong(String value) {
        assertThrows(NumberFormatException.class, () -> VersionUtils.extractLong(value));
        assertThrows(NumberFormatException.class, () -> VersionUtils.extractOptionalLong(value));
    }

    @Test
    void preservesOversizedBigIntegerVersions() {
        String value = "835509468493002959816526022013198014020000027379";
        BigInteger version = new BigInteger(value);
        Versioned entity = () -> version;

        assertEquals(version, VersionUtils.extractBigInteger("\"" + value + "\""));
        assertEquals(version, VersionUtils.extractOptionalBigInteger(value).orElseThrow());
        assertTrue(VersionUtils.versionsAreEqual(entity, version));
        assertFalse(VersionUtils.versionsAreEqual(entity, 1L));
        VersionUtils.verifyVersions(entity, version, 1L, "update");
        VersionUtils.verifyIfMatch(entity, "\"" + value + "\"", 1L, "update");
        assertEquals("\"" + value + "\"", VersionUtils.createETag(entity));
    }

    @Test
    void nativeVersionsUseLongValuesThroughTheSharedInterface() {
        Versioned current = new NativeVersion(1000L);
        Versioned supplied = new NativeVersion(1000L);

        assertEquals("\"1000\"", VersionUtils.createETag(current));
        assertTrue(VersionUtils.versionsAreEqual(current, supplied));
        VersionUtils.verifyVersions(current, supplied, 1L, "update");
        VersionUtils.verifyIfMatch(current, "\"1000\"", 1L, "update");
        VersionUtils.verifyUpdated(new NativeVersion(1001L), supplied, 1L, "update");
    }

    @Test
    void nativeVersionChecksReportConflicts() {
        Versioned entity = new NativeVersion(1000L);

        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyIfMatch(entity, 999L, 1L, "update"));
        assertThrows(ResourceConflictException.class,
            () -> VersionUtils.verifyUpdated(entity, 1000L, 1L, "update"));
    }

    @Test
    void nativeVersionCannotMatchLowBitsOfAnOversizedVersion() {
        Versioned entity = new NativeVersion(42L);
        BigInteger oversized = BigInteger.ONE.shiftLeft(Long.SIZE).add(BigInteger.valueOf(42L));

        assertTrue(VersionUtils.versionsAreEqual(entity, BigInteger.valueOf(42L)));
        assertFalse(VersionUtils.versionsAreEqual(entity, oversized));
        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyIfMatch(entity, oversized, 1L, "update"));
        assertThrows(ObjectOptimisticLockingFailureException.class,
            () -> VersionUtils.verifyIfMatch(entity, "\"" + oversized + "\"", 1L, "update"));
    }

    private record NativeVersion(Long versionNumber) implements VersionedLong {

        @Override
        public Long getVersionNumber() {
            return versionNumber;
        }

        @Override
        public BigInteger getVersion() {
            throw new AssertionError("Native version checks should read getVersionNumber()");
        }
    }

    private class UtilVersioned implements Versioned {

        private final BigInteger version;

        public UtilVersioned(Long v) {
            this.version = BigInteger.valueOf(v);
        }

        @Override
        public BigInteger getVersion() {
            return version;
        }
    }
}
