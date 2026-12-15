package uk.gov.hmcts.opal.util;

import java.math.BigInteger;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.helpers.MessageFormatter;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.exception.ResourceConflictException;

@Slf4j(topic = "opal.VersionUtils")
public class VersionUtils {

    private VersionUtils() {
    }

    /**
     * Ensure that DB updates are only done on Entities with synchronized version numbers.
     * Although JPA does provide some level of Transactional consistency out of the box, when updates are
     * done over a longer timeframe, e.g. within a web app, then we need to perform extra validation against
     * the version numbers of the Entity in the DB and the DTO providing dto parameters.
     * @param existingFromDB the latest entity from the DB, obtained within a transactional context.
     * @param dto the object containing the new data for the entity, typically a dto.
     * @param id the id of the entity being updated, only used in the exceptional 'mismatch' case.
     * @param method the name of the method from where this is being called, only used in the error log.
     */
    public static void verifyVersions(Versioned existingFromDB, Versioned dto, Object id, String method) {
        checkExpectedVersion(existingFromDB, versionOf(dto), id, method);
    }

    public static void verifyVersions(Versioned existingFromDB, BigInteger dto, Object id, String method) {
        checkExpectedVersion(existingFromDB, dto, id, method);
    }

    public static void verifyVersions(Versioned existingFromDB, Long dto, Object id, String method) {
        checkExpectedVersion(existingFromDB, dto, id, method);
    }

    private static void checkExpectedVersion(Versioned existingFromDB, Number expected, Object id, String method) {
        Number current = versionOf(existingFromDB);
        if (!equalVersions(current, expected)) {
            String msg = MessageFormatter.arrayFormat(
                ":{}: Versions do not match for: {} '{}'; DB version: {}, supplied update version: {}",
                new Object[] { method, existingFromDB.getClass().getSimpleName(),
                    id, current, expected
                })
                .getMessage();
            log.warn(msg);
            throw new ObjectOptimisticLockingFailureException(DraftAccountEntity.class, id, msg, null);
        }
    }

    public static void verifyUpdated(Versioned updatedFromDB, Versioned dto, Object id, String method) {
        checkVersionChanged(updatedFromDB, versionOf(dto), id, method);
    }

    public static void verifyUpdated(Versioned updatedFromDB, BigInteger dto, Object id, String method) {
        checkVersionChanged(updatedFromDB, dto, id, method);
    }

    public static void verifyUpdated(Versioned updatedFromDB, Long dto, Object id, String method) {
        checkVersionChanged(updatedFromDB, dto, id, method);
    }

    private static void checkVersionChanged(Versioned updatedFromDB, Number previous, Object id, String method) {
        Number current = versionOf(updatedFromDB);
        if (equalVersions(current, previous)) {
            log.warn(":{}: NO differences detected in Entity '{}',  ID: '{}'. DB has NOT been updated from version :{}",
                     method, updatedFromDB.getClass().getSimpleName(), id, current);
            throw new ResourceConflictException(updatedFromDB.getClass().getSimpleName(), id,
                "No differences detected between DB state and requested update.", updatedFromDB);
        } else {
            log.debug(":{}: Updated Entity '{}' - '{}", method, updatedFromDB.getClass().getSimpleName(), id);
        }
    }

    public static boolean versionsAreEqual(Versioned fromDB, Versioned other) {
        return equalVersions(versionOf(fromDB), versionOf(other));
    }

    public static boolean versionsAreEqual(Versioned fromDB, BigInteger other) {
        return equalVersions(versionOf(fromDB), other);
    }

    public static boolean versionsAreEqual(Versioned fromDB, Long other) {
        return equalVersions(versionOf(fromDB), other);
    }

    public static boolean versionsAreNotEqual(Versioned fromDB, BigInteger other) {
        return !versionsAreEqual(fromDB, other);
    }

    public static boolean versionsAreNotEqual(Versioned fromDB, Long other) {
        return !versionsAreEqual(fromDB, other);
    }

    public static String createETag(Versioned versioned) {
        return "\"" + versioned.getVersion() + "\"";
    }

    public static BigInteger extractBigInteger(String ifMatch) {
        return extractOptionalBigInteger(ifMatch).orElseThrow(() ->
            new NumberFormatException("Could not parse 'ifMatch': " + ifMatch));
    }

    public static Optional<BigInteger> extractOptionalBigInteger(String ifMatch) {
        return Optional.ofNullable(ifMatch)
            .map(VersionUtils::stripQuotes)
            .map(BigInteger::new);
    }

    public static Long extractLong(String ifMatch) {
        return extractOptionalLong(ifMatch).orElseThrow(() ->
            new NumberFormatException("Could not parse 'ifMatch': " + ifMatch));
    }

    public static Optional<Long> extractOptionalLong(String ifMatch) {
        return Optional.ofNullable(ifMatch)
            .map(VersionUtils::stripQuotes)
            .map(Long::valueOf);
    }

    public static void verifyIfMatch(Versioned existingFromDB, BigInteger ifMatch, Object id, String method) {
        verifyVersions(existingFromDB, ifMatch, id, method);
    }

    public static void verifyIfMatch(Versioned existingFromDB, Long ifMatch, Object id, String method) {
        verifyVersions(existingFromDB, ifMatch, id, method);
    }

    public static void verifyIfMatch(Versioned existingFromDB, String ifMatch, Object id, String method) {
        if (ifMatch == null) {
            throw new ResourceConflictException(existingFromDB.getClass().getSimpleName(), id,
                "Could not parse 'ifMatch': null in method: " + method, existingFromDB);
        }

        checkExpectedVersion(existingFromDB, parseExpectedVersion(existingFromDB, ifMatch), id, method);
    }

    private static Number parseExpectedVersion(Versioned entity, String ifMatch) {
        String value = stripQuotes(ifMatch);
        if (entity instanceof VersionedLong) {
            try {
                return Long.valueOf(value);
            } catch (NumberFormatException ex) {
                // A valid oversized version is a mismatch. Malformed input still fails numeric parsing.
                return new BigInteger(value);
            }
        }
        return new BigInteger(value);
    }

    private static String stripQuotes(String value) {
        return value.replace("\"", "").trim();
    }

    private static Number versionOf(Versioned entity) {
        return entity instanceof VersionedLong nativeEntity ? nativeEntity.getVersionNumber() : entity.getVersion();
    }

    private static boolean equalVersions(Number current, Number supplied) {
        if (current instanceof Long nativeVersion && supplied instanceof BigInteger legacyVersion) {
            return equalsLong(legacyVersion, nativeVersion);
        }
        if (current instanceof BigInteger legacyVersion && supplied instanceof Long nativeVersion) {
            return equalsLong(legacyVersion, nativeVersion);
        }
        return current.equals(supplied);
    }

    private static boolean equalsLong(BigInteger version, long other) {
        return version.bitLength() < Long.SIZE && version.longValue() == other;
    }
}
