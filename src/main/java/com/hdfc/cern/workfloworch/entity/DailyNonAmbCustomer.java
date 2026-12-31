package com.hdfc.cern.workfloworch.entity;

import com.hdfc.cern.workfloworch.model.Customer;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One row of orch.customers. Read-only: the table is written by another system, so the service never inserts or updates it. */
@Entity
@Immutable
@Table(name = "daily_non_amb_customers", schema = "cern")
@IdClass(DailyNonAmbCustomer.Key.class)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DailyNonAmbCustomer {

	public record Key(String codAcctNo, LocalDate businessDt) implements Serializable {
	}

	@Id
	@Column(name = "cod_acct_no", nullable = false, columnDefinition = "text")
	private String codAcctNo;

	@Id
	@Column(name = "business_dt", nullable = false)
	private LocalDate businessDt;

	@Column(name = "cod_cust", nullable = false, precision = 10, scale = 0)
	private BigDecimal codCust;

	@Column(name = "nam_cust_shrt", nullable = false, columnDefinition = "text")
	private String namCustShrt;

	@Column(name = "cod_cc_brn", nullable = false, precision = 5, scale = 0)
	private BigDecimal codCcBrn;

	@Column(name = "cod_prod", nullable = false)
	private Integer codProd;

	@Column(name = "eod_balance", nullable = false, precision = 38, scale = 6)
	private BigDecimal eodBalance;

	@Column(name = "mtd_avg_balance", nullable = false, precision = 18, scale = 2)
	private BigDecimal mtdAvgBalance;

	@Column(name = "required_min_bal", nullable = false)
	private Long requiredMinBal;

	@Column(name = "fd_cushion_req", nullable = false)
	private Double fdCushionReq;

	@Column(name = "balance_frequency", nullable = false, columnDefinition = "text")
	private String balanceFrequency;

	@Column(name = "rbi_class", nullable = false, columnDefinition = "text")
	private String rbiClass;

	@Column(name = "total_fd_balance", nullable = false, precision = 18, scale = 2)
	private BigDecimal totalFdBalance;

	@Column(name = "ref_phone_mobile", columnDefinition = "text")
	private String refPhoneMobile;

	@Column(name = "ref_cust_email", columnDefinition = "text")
	private String refCustEmail;

	@Column(name = "flg_cust_typ", columnDefinition = "text")
	private String flgCustTyp;

	@Column(name = "cod_group_id", precision = 10, scale = 0)
	private BigDecimal codGroupId;

	@Column(name = "cod_group", columnDefinition = "text")
	private String codGroup;

	@Column(name = "txt_group_desc", columnDefinition = "text")
	private String txtGroupDesc;

	@Column(name = "flg_hnw", columnDefinition = "text")
	private String flgHnw;

	@Column(name = "flg_managed", columnDefinition = "text")
	private String flgManaged;

	@Column(name = "communication_channel", nullable = false, columnDefinition = "text")
	private String communicationChannel;

	@Column(name = "batch_id", nullable = false, columnDefinition = "text")
	private String batchId;

	@Column(name = "batch_date_time", nullable = false)
	private LocalDateTime batchDateTime;

	@Column(name = "flg_target_customer", nullable = false)
	private Boolean flgTargetCustomer;

	@Column(name = "flg_communication_triggered", nullable = false)
	private Boolean flgCommunicationTriggered;

	@Column(name = "flg_sms_sent", nullable = false)
	private Boolean flgSmsSent;

	@Column(name = "flg_email_sent", nullable = false)
	private Boolean flgEmailSent;
}
