package uk.gov.hmcts.opal.util;

import java.math.BigInteger;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.helpers.MessageFormatter;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.exception.ResourceConflictException;

import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

@Slf4j(topic = "opal.VersionUtils")
public class VersionUtils {

    private static final Pattern NON_NEGATIVE_VERSION = Pattern.compile("[0-9]+|\"[0-9]+\"");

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
        verifyVersions(existingFromDB, dto.getVersion(), id, method);
    }

    public static void verifyVersions(Versioned existingFromDB, BigInteger dto, Object id, String method) {
        if (versionsAreNotEqual(existingFromDB, dto)) {
            String msg = MessageFormatter.arrayFormat(
                ":{}: Versions do not match for: {} '{}'; DB version: {}, supplied update version: {}",
                new Object[] { method, existingFromDB.getClass().getSimpleName(),
                    id, existingFromDB.getVersion(), dto
                })
                .getMessage();
            log.warn(msg);
            throw new ObjectOptimisticLockingFailureException(DraftAccountEntity.class, id, msg, null);
        }
    }

    public static void verifyUpdated(Versioned updatedFromDB, Versioned dto, Object id, String method) {
        verifyUpdated(updatedFromDB, dto.getVersion(), id, method);
    }

    public static void verifyUpdated(Versioned updatedFromDB, BigInteger dto, Object id, String method) {
        if (versionsAreEqual(updatedFromDB, dto)) {
            log.warn(":{}: NO differences detected in Entity '{}',  ID: '{}'. DB has NOT been updated from version :{}",
                     method, updatedFromDB.getClass().getSimpleName(), id, updatedFromDB.getVersion());
            throw new ResourceConflictException(updatedFromDB.getClass().getSimpleName(), id,
                "No differences detected between DB state and requested update.", updatedFromDB);
        } else {
            log.debug(":{}: Updated Entity '{}' - '{}", method, updatedFromDB.getClass().getSimpleName(), id);
        }
    }

    public static boolean versionsAreEqual(Versioned fromDB, Versioned other) {
        return fromDB.getVersion().equals(other.getVersion());
    }

    public static boolean versionsAreEqual(Versioned fromDB, BigInteger other) {
        return fromDB.getVersion().equals(other);
    }

    public static boolean versionsAreNotEqual(Versioned fromDB, BigInteger other) {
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
            .map(s -> s.replace("\"", "").trim())
            .map(BigInteger::new);
    }

    public static OptionalLong extractNonNegativeLongVersion(String ifMatch) {
        if (ifMatch == null || !NON_NEGATIVE_VERSION.matcher(ifMatch.trim()).matches()) {
            return OptionalLong.empty();
        }

        BigInteger version = extractBigInteger(ifMatch);
        return version.bitLength() <= Long.SIZE - 1 ? OptionalLong.of(version.longValue()) : OptionalLong.empty();
    }

    public static void verifyIfMatch(Versioned existingFromDB, BigInteger ifMatch, Object id, String method) {
        verifyVersions(existingFromDB, ifMatch, id, method);
    }

    public static void verifyIfMatch(Versioned existingFromDB, String ifMatch, Object id, String method) {
        verifyVersions(existingFromDB, () -> extractOptionalBigInteger(ifMatch)
            .orElseThrow(() -> new ResourceConflictException(existingFromDB.getClass().getSimpleName(), id,
                  "Could not parse 'ifMatch': " + ifMatch + " in method: " + method, existingFromDB)), id, method);
    }
}
