package com.hdfc.cern.workfloworch.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hdfc.cern.workfloworch.definition.DefinitionLoader;
import com.hdfc.cern.workfloworch.dto.StartAllResult;
import com.hdfc.cern.workfloworch.dto.StartResult;
import com.hdfc.cern.workfloworch.exception.StartRejectedException;
import com.hdfc.cern.workfloworch.exception.StartRejectedException.Reason;
import com.hdfc.cern.workfloworch.model.Customer;
import com.hdfc.cern.workfloworch.temporal.activity.NoOpWhatsAppGateway;
import com.hdfc.cern.workfloworch.temporal.activity.OrchActivitiesImpl;
import com.hdfc.cern.workfloworch.temporal.workflow.OrchTaskQueue;
import com.hdfc.cern.workfloworch.temporal.workflow.YamlWorkflowImpl;
import io.temporal.testing.TestWorkflowEnvironment;
import io.temporal.worker.Worker;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class WorkflowStarterServiceTest {

	private static FakeCustomerService fakeCustomers() {
		return new FakeCustomerService(Map.of(
				"C1001", new Customer("C1001", "Test One", "+910000000001", "910000000001", "VOICE"),
				"C1002", new Customer("C1002", "Test Two", "+910000000002", "910000000001", "WHATSAPP")));
	}

	private TestWorkflowEnvironment env;
	private WorkflowStarterService starter;

	@BeforeEach
	void setUp() {
		DefinitionLoader loader = new DefinitionLoader("workflow-definitions");
		loader.load();
		env = TestWorkflowEnvironment.newInstance();
		Worker worker = env.newWorker(OrchTaskQueue.NAME);
		worker.registerWorkflowImplementationTypes(YamlWorkflowImpl.class);
		worker.registerActivitiesImplementations(new OrchActivitiesImpl(new com.hdfc.cern.workfloworch.temporal.activity.NoOpWhatsAppGateway(), new FakeCustomerService()));
		env.start();
		starter = new WorkflowStarterService(env.getWorkflowClient(), loader, fakeCustomers());
	}

	@AfterEach
	void tearDown() {
		env.close();
	}

	@Test
	void startsWorkflowWithDefinitionAndCustomerId() {
		StartResult result = starter.start("C1001", "OUTREACH_DEFAULT");

		assertThat(result.workflowId()).isEqualTo("OUTREACH_DEFAULT-C1001");
		assertThat(result.runId()).isNotBlank();
		assertThat(result.initialChannel()).isEqualTo("VOICE");
	}

	@Test
	void unknownDefinitionIs404() {
		assertRejected("C1001", "NOPE", Reason.DEFINITION_NOT_FOUND, 404);
	}

	@Test
	void unknownCustomerIs404() {
		assertRejected("C0000", "OUTREACH_DEFAULT", Reason.CUSTOMER_NOT_FOUND, 404);
	}

	@Test
	void definitionIsCheckedBeforeCustomer() {
		assertRejected("C0000", "NOPE", Reason.DEFINITION_NOT_FOUND, 404);
	}

	@Test
	void blankFieldsAre400() {
		assertRejected(" ", "OUTREACH_DEFAULT", Reason.BAD_REQUEST, 400);
		assertRejected("C1001", "", Reason.BAD_REQUEST, 400);
		assertRejected(null, null, Reason.BAD_REQUEST, 400);
	}

	@Test
	void startingSameCustomerWhileRunningIs409ButOthersRunInParallel() {
		starter.start("C1001", "OUTREACH_DEFAULT");

		assertRejected("C1001", "OUTREACH_DEFAULT", Reason.ALREADY_RUNNING, 409);
		assertThat(starter.start("C1002", "OUTREACH_DEFAULT").workflowId()).isEqualTo("OUTREACH_DEFAULT-C1002");
	}

	@Test
	void aCustomerChannelTheDefinitionDoesNotDeclareIs422AndStartAllCountsItAsFailed() {
		FakeCustomerService customers = fakeCustomers();
		customers.rows.put("C1003", new Customer("C1003", "Test Three", "+910000000003", "910000000003", "CHAT_BOT"));
		DefinitionLoader loader = new DefinitionLoader("workflow-definitions");
		loader.load();
		starter = new WorkflowStarterService(env.getWorkflowClient(), loader, customers);

		assertRejected("C1003", "OUTREACH_20_DAY", Reason.CHANNEL_NOT_SUPPORTED, 422);
		StartAllResult result = starter.startAll("OUTREACH_20_DAY");
		assertThat(result.started()).isEqualTo(2);
		assertThat(result.failed()).isEqualTo(1);
		assertThat(result.alreadyRunning()).isZero();
		assertThat(result.results()).filteredOn(i -> i.customerId().equals("C1003"))
				.extracting(StartAllResult.Item::status).containsExactly("CHANNEL_NOT_SUPPORTED");
	}

	@Test
	void aCustomerWithoutAUsablePhoneIs422() {
		FakeCustomerService customers = fakeCustomers();
		customers.rows.put("C1003", new Customer("C1003", "Test Three", null, null, "VOICE"));
		DefinitionLoader loader = new DefinitionLoader("workflow-definitions");
		loader.load();
		starter = new WorkflowStarterService(env.getWorkflowClient(), loader, customers);

		assertRejected("C1003", "OUTREACH_DEFAULT", Reason.NO_USABLE_PHONE, 422);
		assertThat(starter.startAll("OUTREACH_DEFAULT").failed()).isEqualTo(1);
	}

	@Test
	void startAllStartsEveryCustomer() {
		StartAllResult result = starter.startAll("OUTREACH_DEFAULT");

		assertThat(result.total()).isEqualTo(2);
		assertThat(result.started()).isEqualTo(2);
		assertThat(result.alreadyRunning()).isZero();
		assertThat(result.failed()).isZero();
		assertThat(result.results()).extracting(StartAllResult.Item::workflowId)
				.containsExactly("OUTREACH_DEFAULT-C1001", "OUTREACH_DEFAULT-C1002");
		assertThat(result.results()).extracting(StartAllResult.Item::status).containsOnly("STARTED");
	}

	@Test
	void startAllSkipsRunningCustomersAndStartsTheRest() {
		starter.start("C1001", "OUTREACH_DEFAULT");

		StartAllResult result = starter.startAll("OUTREACH_DEFAULT");

		assertThat(result.started()).isEqualTo(1);
		assertThat(result.alreadyRunning()).isEqualTo(1);
		assertThat(result.results()).extracting(StartAllResult.Item::status)
				.containsExactly("ALREADY_RUNNING", "STARTED");
	}

	@Test
	void startAllRejectsBlankAndUnknownDefinition() {
		assertThatThrownBy(() -> starter.startAll(" "))
				.isInstanceOfSatisfying(StartRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.BAD_REQUEST));
		assertThatThrownBy(() -> starter.startAll("NOPE"))
				.isInstanceOfSatisfying(StartRejectedException.class, e -> assertThat(e.reason()).isEqualTo(Reason.DEFINITION_NOT_FOUND));
	}

	private void assertRejected(String customerId, String definition, Reason reason, int status) {
		assertThatThrownBy(() -> starter.start(customerId, definition))
				.isInstanceOfSatisfying(StartRejectedException.class, e -> {
					assertThat(e.reason()).isEqualTo(reason);
					assertThat(e.reason().status().value()).isEqualTo(status);
				});
	}
}
