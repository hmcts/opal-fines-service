package uk.gov.hmcts.opal.service.persistence;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlOutParameter;
import org.springframework.jdbc.core.SqlParameter;
import org.springframework.jdbc.support.JdbcUtils;
import org.springframework.jdbc.support.SqlArrayValue;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.dto.WriteOffCommand;
import uk.gov.hmcts.opal.dto.WriteOffCommand.ImpositionAmount;

@Repository
@RequiredArgsConstructor
public class WriteOffProcedureRepository {

    private static final String CATEGORY_LOOKUP = """
        SELECT EXISTS (
            SELECT 1 FROM public.write_off_codes
            WHERE write_off_code_id = ? AND UPPER(category::text) = ?
        )
        """;

    // Provisional test procedure signature, including the trailing version OUT parameter.
    private static final String CREATE_WRITE_OFF = "CALL public.p_create_write_off(?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String ADVANCED_VERSION = "advanced_version";
    private static final List<SqlParameter> WRITE_OFF_PARAMETERS = List.of(
        new SqlParameter("account_id", Types.BIGINT),
        new SqlParameter("business_unit_id", Types.SMALLINT),
        new SqlParameter("version_number", Types.BIGINT),
        new SqlParameter("reason_code", Types.VARCHAR),
        new SqlParameter("imposition_ids", Types.ARRAY),
        new SqlParameter("amounts", Types.ARRAY),
        new SqlParameter("details", Types.VARCHAR),
        new SqlParameter("posted_by", Types.VARCHAR),
        new SqlParameter("posted_by_name", Types.VARCHAR),
        new SqlOutParameter(ADVANCED_VERSION, Types.BIGINT));

    private final JdbcTemplate jdbcTemplate;

    public boolean isReasonInCategory(String reasonCode, String category) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(CATEGORY_LOOKUP, Boolean.class,
            reasonCode, category));
    }

    public long createWriteOff(
        long accountId, short businessUnitId, String postedBy, String postedByName, WriteOffCommand command
    ) {
        var impositions = command.impositions();
        Object[] impositionIds = impositions.stream().map(ImpositionAmount::id).toArray(Long[]::new);
        Object[] writeOffAmounts = impositions.stream().map(ImpositionAmount::amount).toArray(BigDecimal[]::new);
        var ids = new SqlArrayValue("int8", impositionIds);
        var amounts = new SqlArrayValue("numeric", writeOffAmounts);

        try {
            var result = jdbcTemplate.call(connection -> {
                CallableStatement statement = connection.prepareCall(CREATE_WRITE_OFF);
                try {
                    statement.setLong(1, accountId);
                    statement.setShort(2, businessUnitId);
                    statement.setLong(3, command.expectedVersion());
                    statement.setString(4, command.reasonCode());
                    if (impositions.isEmpty()) {
                        statement.setNull(5, Types.ARRAY);
                        statement.setNull(6, Types.ARRAY);
                    } else {
                        ids.setValue(statement, 5);
                        amounts.setValue(statement, 6);
                    }
                    statement.setString(7, command.details());
                    statement.setString(8, postedBy);
                    statement.setString(9, postedByName);
                    statement.registerOutParameter(10, Types.BIGINT);
                    return statement;
                } catch (SQLException failure) {
                    JdbcUtils.closeStatement(statement);
                    throw failure;
                }
            }, WRITE_OFF_PARAMETERS);

            if (result.get(ADVANCED_VERSION) instanceof Long version) {
                return version;
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                "The write-off could not be completed.");
        } catch (DataAccessException failure) {
            throw translateProcedureFailure(failure);
        } finally {
            try {
                amounts.cleanup();
            } finally {
                ids.cleanup();
            }
        }
    }

    private static RuntimeException translateProcedureFailure(DataAccessException failure) {
        if (!(failure.getCause() instanceof SQLException sqlFailure) || sqlFailure.getSQLState() == null) {
            return failure;
        }

        return switch (sqlFailure.getSQLState()) {
            case "PWO01", "P3101", "P3102", "P3103", "P3104", "P3105" ->
                new ResponseStatusException(HttpStatus.BAD_REQUEST, "The write-off request is invalid.");
            case "PWO02" -> new ResponseStatusException(HttpStatus.CONFLICT, "The account version is stale.");
            case "PWO03" -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                "The account is not eligible for write-off.");
            case "P3106" -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
                "A write-off amount exceeds the outstanding balance of a selected imposition.");
            default -> failure;
        };
    }
}
