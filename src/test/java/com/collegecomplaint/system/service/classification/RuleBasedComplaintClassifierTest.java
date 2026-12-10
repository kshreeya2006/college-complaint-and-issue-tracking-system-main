package com.collegecomplaint.system.service.classification;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.UrgencyLevel;

class RuleBasedComplaintClassifierTest {

	private final RuleBasedComplaintClassifier classifier = new RuleBasedComplaintClassifier();

	@Test
	void classifiesAllCategoriesAndTheirMappedDepartments() {
		assertSuggestion("Exam grade is incorrect", ComplaintCategory.ACADEMIC, "Academic Affairs");
		assertSuggestion("Broken elevator needs repair", ComplaintCategory.FACILITIES, "Maintenance");
		assertSuggestion("Hostel room allocation issue", ComplaintCategory.HOSTEL, "Hostel Administration");
		assertSuggestion("Tuition refund not received", ComplaintCategory.FINANCE, "Accounts");
		assertSuggestion("Campus wifi login fails", ComplaintCategory.IT, "IT Support");
		assertSuggestion("Request for campus event support", ComplaintCategory.OTHER, "General Administration");
	}

	@Test
	void classifiesEachUrgencyLevel() {
		assertEquals(UrgencyLevel.HIGH, classifier.classify("Gas leak", "There is a dangerous smell").urgency());
		assertEquals(UrgencyLevel.MEDIUM, classifier.classify("Wifi outage", "Students cannot access the portal").urgency());
		assertEquals(UrgencyLevel.LOW, classifier.classify("Request for a library chair", "A routine furniture request").urgency());
	}

	@Test
	void usesMultipleSignalsToResolveOverlappingCategories() {
		assertEquals(ComplaintCategory.IT,
				classifier.classify("Payment portal login failure", "The campus network login is not working").category());
	}

	@Test
	void prioritizesHighUrgencyOverMediumSignals() {
		assertEquals(UrgencyLevel.HIGH,
				classifier.classify("Exposed wire during class disruption", "The outage is affecting lectures").urgency());
		assertEquals(UrgencyLevel.HIGH,
				classifier.classify("Campus-wide power outage", "The entire building has lost electricity").urgency());
	}

	@Test
	void fallsBackToOtherAndLowUrgencyWhenNoRulesMatch() {
		ClassificationSuggestion suggestion = classifier.classify("Campus event suggestion", "Please consider a student art display.");

		assertEquals(ComplaintCategory.OTHER, suggestion.category());
		assertEquals(UrgencyLevel.LOW, suggestion.urgency());
		assertEquals("General Administration", suggestion.departmentName());
	}

	private void assertSuggestion(String title, ComplaintCategory category, String departmentName) {
		ClassificationSuggestion suggestion = classifier.classify(title, "Please review this issue.");
		assertEquals(category, suggestion.category());
		assertEquals(departmentName, suggestion.departmentName());
	}
}