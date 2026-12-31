package com.hdfc.cern.workfloworch.service;

import com.hdfc.cern.workfloworch.entity.DailyNonAmbCustomer;
import com.hdfc.cern.workfloworch.model.Customer;
import java.math.BigDecimal;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Turns the account rows of one customer (same batch) into what the workflow works with. */
final class CustomerMapper {

	private static final String COUNTRY_CODE = "91";

	private CustomerMapper() {
	}

	/**
	 * One {@link Customer} for all of a customer's accounts: name and channel come from the lowest account number, the
	 * phone from the first account (in that order) that has a usable one. {@code phone} and {@code waId} are null when
	 * no account has a usable number.
	 */
	static Customer toCustomer(List<DailyNonAmbCustomer> accounts) {
		List<DailyNonAmbCustomer> ordered = accounts.stream()
				.sorted(Comparator.comparing(DailyNonAmbCustomer::getCodAcctNo))
				.toList();
		DailyNonAmbCustomer first = ordered.get(0);
		String waId = ordered.stream()
				.map(a -> toWaId(a.getRefPhoneMobile()))
				.filter(Objects::nonNull)
				.findFirst()
				.orElse(null);
		return new Customer(toCustomerId(first.getCodCust()), first.getNamCustShrt(), waId == null ? null : "+" + waId,
				waId, first.getCommunicationChannel().trim().toUpperCase(Locale.ROOT));
	}

	static String toCustomerId(BigDecimal codCust) {
		return codCust.toBigInteger().toString();
	}

	/** True when the month-to-date average balance of the account has reached the required minimum. */
	static boolean isBalanceMaintained(DailyNonAmbCustomer account) {
		return account.getMtdAvgBalance().compareTo(BigDecimal.valueOf(account.getRequiredMinBal())) >= 0;
	}

	/**
	 * Digits only with the country code (what WhatsApp wants): a 10-digit number (a leading 0 is dropped) gets 91,
	 * 11 to 15 digits are taken as already having a country code, anything else is unusable (null).
	 */
	static String toWaId(String mobile) {
		if (mobile == null) {
			return null;
		}
		String digits = mobile.replaceAll("\\D", "").replaceFirst("^0+", "");
		if (digits.length() == 10) {
			return COUNTRY_CODE + digits;
		}
		return digits.length() > 10 && digits.length() <= 15 ? digits : null;
	}
}
