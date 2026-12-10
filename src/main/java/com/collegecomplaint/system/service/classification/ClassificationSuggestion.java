package com.collegecomplaint.system.service.classification;

import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.UrgencyLevel;

public record ClassificationSuggestion(ComplaintCategory category, UrgencyLevel urgency, String departmentName) {
}