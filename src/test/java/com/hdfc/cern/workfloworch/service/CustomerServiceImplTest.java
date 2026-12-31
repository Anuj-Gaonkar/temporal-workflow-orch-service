package com.hdfc.cern.workfloworch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.hdfc.cern.workfloworch.definition.ContactGuard;
import com.hdfc.cern.workfloworch.entity.DailyNonAmbCustomer;
import com.hdfc.cern.workfloworch.model.Customer;
import com.hdfc.cern.workfloworch.repository.DailyNonAmbCustomerRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CustomerServiceImplTest {

	private static final LocalDate LATEST = LocalDate.of(2026, 12, 30);

	private final DailyNonAmbCustomerRepository repository = mock(DailyNonAmbCustomerRepository.class);
	private final CustomerServiceImpl service = new CustomerServiceImpl(repository);

	@BeforeEach
	void latestBatch() {
		when(repository.findLatestBusinessDt()).thenReturn(Optional.of(LATEST));
	}

	/** An account row with a required minimum balance of 10000. */
	private static DailyNonAmbCustomer account(String accountNo, long customer, String mobile, String mtdAverage) {
		DailyNonAmbCustomer row = mock(DailyNonAmbCustomer.class);
		when(row.getCodAcctNo()).thenReturn(accountNo);
		when(row.getCodCust()).thenReturn(BigDecimal.valueOf(customer));
		when(row.getNamCustShrt()).thenReturn("Test " + accountNo);
		when(row.getRefPhoneMobile()).thenReturn(mobile);
		when(row.getCommunicationChannel()).thenReturn(" whatsapp ");
		when(row.getMtdAvgBalance()).thenReturn(new BigDecimal(mtdAverage));
		when(row.getRequiredMinBal()).thenReturn(10000L);
		return row;
	}

	private void accountsOf(long customer, DailyNonAmbCustomer... rows) {
		when(repository.findByCodCustAndBusinessDtAndFlgTargetCustomerTrue(BigDecimal.valueOf(customer), LATEST))
				.thenReturn(List.of(rows));
	}

	@Test
	void findByIdMapsTheAccountsToOneCustomer() {
		accountsOf(1001, account("B", 1001, "9000000002", "0"), account("A", 1001, "90000 00001", "0"));

		assertThat(service.findById("1001"))
				.contains(new Customer("1001", "Test A", "+919000000001", "919000000001", "WHATSAPP"));
	}

	@Test
	void thePhoneComesFromTheFirstAccountThatHasAUsableOne() {
		accountsOf(1001, account("A", 1001, null, "0"), account("B", 1001, "+91 90000-00002", "0"));

		assertThat(service.findById("1001")).map(Customer::waId).contains("919000000002");
	}

	@Test
	void mobileNumbersGetTheCountryCodeOrAreUnusable() {
		assertThat(CustomerMapper.toWaId("9000000001")).isEqualTo("919000000001");
		assertThat(CustomerMapper.toWaId("09000000001")).isEqualTo("919000000001");
		assertThat(CustomerMapper.toWaId("919000000001")).isEqualTo("919000000001");
		assertThat(CustomerMapper.toWaId("12345")).isNull();
		assertThat(CustomerMapper.toWaId("")).isNull();
		assertThat(CustomerMapper.toWaId(null)).isNull();
	}

	@Test
	void findByIdIsEmptyForAnUnknownCustomerOrABadId() {
		assertThat(service.findById("9999")).isEmpty();
		assertThat(service.findById("C1001")).isEmpty();
		assertThat(service.findById(null)).isEmpty();
	}

	@Test
	void findAllGivesOneCustomerEachInNumericIdOrder() {
		List<DailyNonAmbCustomer> rows = List.of(account("C", 10000, "9000000001", "0"),
				account("B", 999, "9000000001", "0"), account("A", 10000, "9000000001", "0"));
		when(repository.findByBusinessDtAndFlgTargetCustomerTrue(LATEST)).thenReturn(rows);

		assertThat(service.findAll()).extracting(Customer::customerId).containsExactly("999", "10000");
	}

	@Test
	void findAllIsEmptyForAnEmptyTable() {
		when(repository.findLatestBusinessDt()).thenReturn(Optional.empty());

		assertThat(service.findAll()).isEmpty();
	}

	@Test
	void balanceIsMaintainedOnlyWhenEveryAccountReachesTheMinimum() {
		accountsOf(1001, account("A", 1001, null, "10000.00"), account("B", 1001, null, "25000"));
		accountsOf(1002, account("C", 1002, null, "25000"), account("D", 1002, null, "9999.99"));

		assertThat(service.isFlagSet("1001", "balance_maintained")).isTrue();
		assertThat(service.isFlagSet("1002", "balance_maintained")).isFalse();
	}

	@Test
	void aCustomerMissingFromTheLatestBatchCountsAsMaintained() {
		assertThat(service.isFlagSet("1003", "balance_maintained")).isTrue();
	}

	@Test
	void anEmptyTableIsNotAnAnswer() {
		when(repository.findLatestBusinessDt()).thenReturn(Optional.empty());

		assertThatThrownBy(() -> service.isFlagSet("1001", "balance_maintained")).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void everyColumnTheYamlMayNameCanBeRead() {
		accountsOf(1001, account("A", 1001, null, "10000"));

		ContactGuard.SUPPORTED_COLUMNS.forEach(column -> assertThat(service.isFlagSet("1001", column)).isTrue());
	}

	@Test
	void aColumnThatIsNotAFlagIsRejected() {
		assertThatThrownBy(() -> service.isFlagSet("1001", "phone"))
				.isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("phone");
		assertThatThrownBy(() -> service.isFlagSet("1001", null)).isInstanceOf(IllegalArgumentException.class);
	}
}
