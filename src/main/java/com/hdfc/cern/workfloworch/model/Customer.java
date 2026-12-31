package com.hdfc.cern.workfloworch.model;

/** One customer of cern.daily_non_amb_customers. {@code waId} is the WhatsApp number (digits only, e.g. 910000000001). Also the customer snapshot handed to the workflow as input. */
public record Customer(String customerId, String name, String phone, String waId, String initialChannel) {
}
