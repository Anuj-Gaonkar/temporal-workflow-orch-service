package com.hdfc.cern.workfloworch.service;

import com.hdfc.cern.workfloworch.entity.DailyNonAmbCustomer;
import com.hdfc.cern.workfloworch.model.Customer;
import com.hdfc.cern.workfloworch.repository.DailyNonAmbCustomerRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customers are read from the latest batch (business date) of cern.daily_non_amb_customers, target accounts only. The
 * table has one row per account per day; here a customer ({@code cod_cust}) is one {@link Customer}.
 */
@Service
@Transactional(readOnly = true)
public class CustomerServiceImpl implements CustomerService {

	/** The flags a workflow's contactGuard may read, each decided from one account row. */
	private static final Map<String, Predicate<DailyNonAmbCustomer>> FLAGS = Map.of(
			"balance_maintained", CustomerMapper::isBalanceMaintained);

	/** cod_cust is numeric(10,0). */
	private static final Pattern CUSTOMER_ID = Pattern.compile("[1-9]\\d{0,9}");

	private final DailyNonAmbCustomerRepository customers;

	public CustomerServiceImpl(DailyNonAmbCustomerRepository customers) {
		this.customers = customers;
	}

	@Override
	public Optional<Customer> findById(String customerId) {
		if (!isCustomerId(customerId)) {
			return Optional.empty();
		}
		return customers.findLatestBusinessDt()
				.map(latest -> targetAccounts(customerId, latest))
				.filter(accounts -> !accounts.isEmpty())
				.map(CustomerMapper::toCustomer);
	}

	@Override
	public List<Customer> findAll() {
		Optional<LocalDate> latest = customers.findLatestBusinessDt();
		if (latest.isEmpty()) {
			return List.of();
		}
		return customers.findByBusinessDtAndFlgTargetCustomerTrue(latest.get()).stream()
				.collect(Collectors.groupingBy(DailyNonAmbCustomer::getCodCust, TreeMap::new, Collectors.toList()))
				.values().stream()
				.map(CustomerMapper::toCustomer)
				.toList();
	}

	/**
	 * True when every target account the customer has in the latest batch passes the flag, which includes a customer who
	 * is no longer in that batch at all.
	 *
	 * @throws IllegalStateException if the table is empty (for example while it is being reloaded): that says nothing
	 *                               about the customer, so the caller should try again
	 */
	@Override
	public boolean isFlagSet(String customerId, String column) {
		Predicate<DailyNonAmbCustomer> flag = column == null ? null : FLAGS.get(column);
		if (flag == null) {
			throw new IllegalArgumentException("Column '" + column + "' is not a customer flag; supported: " + FLAGS.keySet());
		}
		if (!isCustomerId(customerId)) {
			throw new IllegalArgumentException("'" + customerId + "' is not a customer id");
		}
		LocalDate latest = customers.findLatestBusinessDt()
				.orElseThrow(() -> new IllegalStateException("cern.daily_non_amb_customers is empty"));
		return targetAccounts(customerId, latest).stream().allMatch(flag);
	}

	private List<DailyNonAmbCustomer> targetAccounts(String customerId, LocalDate businessDt) {
		return customers.findByCodCustAndBusinessDtAndFlgTargetCustomerTrue(new BigDecimal(customerId), businessDt);
	}

	private static boolean isCustomerId(String customerId) {
		return customerId != null && CUSTOMER_ID.matcher(customerId).matches();
	}
}
