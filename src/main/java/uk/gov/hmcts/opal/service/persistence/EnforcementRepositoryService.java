package uk.gov.hmcts.opal.service.persistence;


import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.postgresql.util.PGobject;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.common.exceptions.standard.InternalServerErrorException;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.enforcement.EnforcementEntity;
import uk.gov.hmcts.opal.repository.EnforcementRepository;

@Service
@Slf4j(topic = "opal.EnforcementRepositoryService")
@RequiredArgsConstructor
public class EnforcementRepositoryService {

    private final EnforcementRepository enforcementRepository;

    private final DataSource dataSource;

    @Transactional(readOnly = true)
    public Optional<EnforcementEntity> getEnforcementMostRecent(Long defendantAccountId, String lastEnforcement) {
        return enforcementRepository.findFirstByDefendantAccountIdAndResultIdOrderByPostedDateDesc(
            defendantAccountId, lastEnforcement);
    }

    @Transactional(readOnly = true)
    public Optional<EnforcementEntity> getEnforcementMostRecent(Long defendantAccountId) {
        return enforcementRepository.findTopByDefendantAccountIdOrderByPostedDateDescEnforcementIdDesc(
            defendantAccountId);
    }

    @Transactional(readOnly = true)
    public List<EnforcementEntity> findAll(Specification<EnforcementEntity> specification) {
        return enforcementRepository.findAll(specification);
    }

    @Transactional(readOnly = true)
    public List<EnforcementEntity> findHistoryByDefendantAccountId(Long defendantAccountId) {
        return enforcementRepository.findHistoryRowsByDefendantAccountId(defendantAccountId);
    }

    public Long addDefendantAccountEnforcement(
        String resultId,
        Long defendantAccountId,
        Short businessUnitId,
        String caseReference,
        String functionCode,
        Integer jailDays,
        String postedBy,
        String postedByName,
        String reason,
        Short enforcerCode,
        String resultResponses,
        LocalDateTime earliestReleaseDate,
        Long lastHearingCourtId, //last hearing id
        LocalDateTime lastHearingCourtDate, //last hearing date
        Long hearingCourtId, //hearing id
        LocalDateTime hearingCourtDate, //hearing date
        Long versionNumber
    ) {

        String sql = """
            CALL p_add_defendant_account_enforcement(
                ?, ?, ?, CAST(? AS t_associated_record_type_enum), ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS timestamp), ?,
                CAST(? AS timestamp), ?, CAST(? AS timestamp), ?, ?, ?)
            """;

        Connection connection = DataSourceUtils.getConnection(dataSource);

        try (CallableStatement cs = connection.prepareCall(sql)) {
            cs.setString(1, resultId);
            cs.setLong(2, defendantAccountId);
            cs.setShort(3, businessUnitId);
            cs.setString(4, AssociatedRecordType.DEFENDANT_ACCOUNTS.toString());
            cs.setString(5, caseReference);
            cs.setString(6, functionCode);
            setNullableInteger(cs, 7, jailDays);
            cs.setString(8, postedBy);
            cs.setString(9, postedByName);
            cs.setString(10, reason);
            setNullableShort(cs, 11, enforcerCode);
            cs.setObject(12, toJsonObject(resultResponses), Types.OTHER);
            setNullableTimestamp(cs, 13, earliestReleaseDate);

            cs.setObject(14, lastHearingCourtId);
            setNullableTimestamp(cs, 15, lastHearingCourtDate);
            cs.setObject(16, hearingCourtId);
            setNullableTimestamp(cs, 17, hearingCourtDate);

            cs.setLong(18, versionNumber);
            cs.registerOutParameter(19, Types.BIGINT);
            cs.registerOutParameter(20, Types.ARRAY);

            cs.execute();

            return cs.getLong(19);
        } catch (Exception e) {
            throw new InternalServerErrorException("Failed to call stored procedure",
                                                   "p_add_defendant_account_enforcement", e);
        } finally {
            DataSourceUtils.releaseConnection(connection, dataSource);
        }
    }

    private void setNullableInteger(CallableStatement cs, int parameterIndex, Integer value) throws SQLException {
        if (value == null) {
            cs.setNull(parameterIndex, Types.INTEGER);
        } else {
            cs.setInt(parameterIndex, value);
        }
    }

    private void setNullableShort(CallableStatement cs, int parameterIndex, Short value) throws SQLException {
        if (value == null) {
            cs.setNull(parameterIndex, Types.SMALLINT);
        } else {
            cs.setShort(parameterIndex, value);
        }
    }

    private void setNullableTimestamp(
        CallableStatement cs,
        int parameterIndex,
        LocalDateTime value
    ) throws SQLException {
        if (value == null) {
            cs.setNull(parameterIndex, Types.TIMESTAMP);
        } else {
            cs.setTimestamp(parameterIndex, Timestamp.valueOf(value));
        }
    }

    private PGobject toJsonObject(String value) throws SQLException {
        PGobject json = new PGobject();
        json.setType("json");
        json.setValue(value);
        return json;
    }
}
