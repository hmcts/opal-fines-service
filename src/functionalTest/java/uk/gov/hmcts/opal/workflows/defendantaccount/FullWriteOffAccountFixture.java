package uk.gov.hmcts.opal.workflows.defendantaccount;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Clock;
import java.util.OptionalLong;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;

public final class FullWriteOffAccountFixture {

    private static final int SURNAME_SUFFIX_LENGTH = 6;
    private static final int ALPHABET_LENGTH = 26;
    private static final Set<String> USED_SUFFIXES = ConcurrentHashMap.newKeySet();

    private FullWriteOffAccountFixture() {
    }

    public static String nextSuffix() {
        return claimSuffix(Clock.systemUTC(), ThreadLocalRandom.current(), USED_SUFFIXES);
    }

    static String claimSuffix(Clock clock, RandomGenerator entropy, Set<String> usedSuffixes) {
        String candidate;
        do {
            RandomGenerator random = new SplittableRandom(clock.millis() ^ entropy.nextLong());
            StringBuilder suffix = new StringBuilder(SURNAME_SUFFIX_LENGTH);
            for (int index = 0; index < SURNAME_SUFFIX_LENGTH; index++) {
                suffix.append((char) ('A' + random.nextInt(ALPHABET_LENGTH)));
            }
            candidate = suffix.toString();
        } while (!usedSuffixes.add(candidate));
        return candidate;
    }

    public static JSONObject prepare(JSONObject request, String suffix, OptionalLong ordinaryMajorId,
                                     OptionalLong cpsMajorId) throws JSONException {
        JSONObject prepared = new JSONObject(request.toString());
        JSONObject account = prepared.getJSONObject("account");
        JSONObject defendant = account.getJSONObject("defendant");
        defendant.put("surname", defendant.getString("surname") + suffix);

        JSONArray offences = account.getJSONArray("offences");
        for (int index = 0; index < offences.length(); index++) {
            JSONObject offence = offences.getJSONObject(index);
            offence.put("impositions", resolveCreditors(offence.getJSONArray("impositions"),
                ordinaryMajorId, cpsMajorId));
        }
        return prepared;
    }

    private static JSONArray resolveCreditors(JSONArray template, OptionalLong ordinaryMajorId,
                                              OptionalLong cpsMajorId) throws JSONException {
        JSONArray resolved = new JSONArray();
        for (int index = 0; index < template.length(); index++) {
            JSONObject row = template.getJSONObject(index);
            switch (row.optString("major_creditor_id")) {
                case "ordinary-major" -> row.put("major_creditor_id", ordinaryMajorId.orElseThrow(
                    () -> new IllegalArgumentException("The write-off fixture requires a non-CPS major creditor")));
                case "cps-major" -> {
                    if (cpsMajorId.isEmpty()) {
                        continue;
                    }
                    row.put("major_creditor_id", cpsMajorId.getAsLong());
                }
                default -> {
                    // Central Fund, automatic CPS and minor creditors need no major creditor override.
                }
            }
            resolved.put(row);
        }
        return resolved;
    }
}
