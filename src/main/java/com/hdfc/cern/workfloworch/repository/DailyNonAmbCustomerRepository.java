package com.hdfc.cern.workfloworch.repository;

import com.hdfc.cern.workfloworch.entity.DailyNonAmbCustomer;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

/** Access to cern.daily_non_amb_customers. Only the read methods are used: the service never inserts or updates. */
public interface DailyNonAmbCustomerRepository extends JpaRepository<DailyNonAmbCustomer, DailyNonAmbCustomer.Key> {

	/** The business date of the latest batch; empty when the table has no rows. */
	@Query("select max(c.businessDt) from DailyNonAmbCustomer c")
	Optional<LocalDate> findLatestBusinessDt();

	/** One customer's target accounts in the batch of {@code businessDt}. */
	List<DailyNonAmbCustomer> findByCodCustAndBusinessDtAndFlgTargetCustomerTrue(BigDecimal codCust, LocalDate businessDt);

	/** Every target account in the batch of {@code businessDt}. */
	List<DailyNonAmbCustomer> findByBusinessDtAndFlgTargetCustomerTrue(LocalDate businessDt);
}
