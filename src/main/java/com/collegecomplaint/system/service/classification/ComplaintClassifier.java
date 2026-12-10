package com.collegecomplaint.system.service.classification;

public interface ComplaintClassifier {

	ClassificationSuggestion classify(String title, String description);
}