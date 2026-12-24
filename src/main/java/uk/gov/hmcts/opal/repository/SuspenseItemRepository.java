package uk.gov.hmcts.opal.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import uk.gov.hmcts.opal.entity.SuspenseItemEntity;

@Repository
public interface SuspenseItemRepository extends JpaRepository<SuspenseItemEntity, Long> {

    @Query(value = """
        SELECT si.suspense_item_id FROM public.suspense_items si
        JOIN public.suspense_accounts sa
          ON sa.suspense_account_id = si.suspense_account_id
        WHERE si.suspense_item_id = :suspenseItemId
          AND sa.business_unit_id = :businessUnitId
        """, nativeQuery = true)
    Optional<Long> findItemIdForBusinessUnit(
        @Param("suspenseItemId") Long suspenseItemId,
        @Param("businessUnitId") Short businessUnitId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<SuspenseItemEntity> findBySuspenseItemId(Long suspenseItemId);

    @Modifying(flushAutomatically = true)
    @Query(value = "CALL p_suspense_court_fees_and_control_totals(:itemId, :version, :amount)", nativeQuery = true)
    void recordRepayment(@Param("itemId") Long itemId, @Param("version") long version,
                         @Param("amount") BigDecimal amount);

    @Query(value = """
        SELECT control_total_id FROM control_totals
        WHERE business_unit_id = :businessUnitId
          AND item_number = 82
          AND associated_record_type = 'suspense_transactions'
          AND associated_record_id = :transactionId
        """, nativeQuery = true)
    Optional<Long> findRepaymentControlTotalId(@Param("businessUnitId") Short businessUnitId,
                                               @Param("transactionId") String transactionId);

    @Query(value = """
        SELECT court_fee_received_id FROM court_fees_received
        WHERE suspense_transaction_id = :transactionId AND overpayment
        """, nativeQuery = true)
    Long findRepaymentCourtFeeReceivedId(@Param("transactionId") Long transactionId);
}
