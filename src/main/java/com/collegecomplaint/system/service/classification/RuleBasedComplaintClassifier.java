package com.collegecomplaint.system.service.classification;

import java.text.Normalizer;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.collegecomplaint.system.entity.ComplaintCategory;
import com.collegecomplaint.system.entity.UrgencyLevel;

@Service
public class RuleBasedComplaintClassifier implements ComplaintClassifier {

	private static final Map<ComplaintCategory, List<String>> CATEGORY_KEYWORDS = categoryKeywords();
	private static final List<String> HIGH_URGENCY_KEYWORDS = List.of(
			"emergency", "critical", "life threatening", "fire", "smoke", "gas leak", "exposed wire",
			"sparking", "electric shock", "electrical shock", "power outage", "major water leak", "burst pipe",
			"structural crack", "structural damage", "infrastructure failure", "ceiling collapse", "wall collapse",
			"collapse", "flooding", "flood", "sewage overflow", "unsafe", "dangerous", "hazard", "hazardous",
			"injury", "injured");
	private static final List<String> MEDIUM_URGENCY_KEYWORDS = List.of(
			"disruption", "disrupted", "unable to", "cannot access", "can't access", "not working",
			"outage", "no water", "no electricity", "class cancelled", "exam delayed", "ongoing",
			"repeated", "blocking", "blocked", "affecting", "affects", "delay", "leaking");
	private static final Map<ComplaintCategory, String> DEPARTMENTS = Map.of(
			ComplaintCategory.ACADEMIC, "Academic Affairs",
			ComplaintCategory.FACILITIES, "Maintenance",
			ComplaintCategory.HOSTEL, "Hostel Administration",
			ComplaintCategory.FINANCE, "Accounts",
			ComplaintCategory.IT, "IT Support",
			ComplaintCategory.OTHER, "General Administration");

	@Override
	public ClassificationSuggestion classify(String title, String description) {
		String text = normalize((title == null ? "" : title) + " " + (description == null ? "" : description));
		ComplaintCategory category = classifyCategory(text);
		UrgencyLevel urgency = containsAny(text, HIGH_URGENCY_KEYWORDS)
				? UrgencyLevel.HIGH
				: containsAny(text, MEDIUM_URGENCY_KEYWORDS) ? UrgencyLevel.MEDIUM : UrgencyLevel.LOW;
		return new ClassificationSuggestion(category, urgency, DEPARTMENTS.get(category));
	}

	private static ComplaintCategory classifyCategory(String text) {
		ComplaintCategory bestCategory = ComplaintCategory.OTHER;
		int bestScore = 0;
		for (ComplaintCategory category : ComplaintCategory.values()) {
			if (category == ComplaintCategory.OTHER) {
				continue;
			}
			int score = countMatches(text, CATEGORY_KEYWORDS.get(category));
			if (score > bestScore) {
				bestCategory = category;
				bestScore = score;
			}
		}
		return bestCategory;
	}

	private static int countMatches(String text, List<String> keywords) {
		int matches = 0;
		for (String keyword : keywords) {
			if (contains(text, keyword)) {
				matches++;
			}
		}
		return matches;
	}

	private static boolean containsAny(String text, List<String> keywords) {
		return keywords.stream().anyMatch(keyword -> contains(text, keyword));
	}

	private static boolean contains(String normalizedText, String keyword) {
		return (" " + normalizedText + " ").contains(" " + normalize(keyword) + " ");
	}

	private static String normalize(String text) {
		return Normalizer.normalize(text, Normalizer.Form.NFKC)
				.toLowerCase(Locale.ROOT)
				.replaceAll("[^\\p{L}\\p{N}]+", " ")
				.trim();
	}

	private static Map<ComplaintCategory, List<String>> categoryKeywords() {
		Map<ComplaintCategory, List<String>> keywords = new EnumMap<>(ComplaintCategory.class);
		keywords.put(ComplaintCategory.ACADEMIC, List.of(
				"academic", "course", "class", "lecture", "exam", "examination", "grade", "marks",
				"syllabus", "professor", "faculty", "registration", "timetable", "attendance"));
		keywords.put(ComplaintCategory.FACILITIES, List.of(
				"facility", "facilities", "maintenance", "broken", "repair", "leak", "leaking", "water supply",
				"electricity", "power outage", "lighting", "light", "elevator", "lift", "plumbing",
				"air conditioning", "air conditioner", "classroom", "infrastructure", "washroom", "bathroom",
				"toilet", "building", "roof", "ceiling", "road"));
		keywords.put(ComplaintCategory.HOSTEL, List.of(
				"hostel", "warden", "dormitory", "dorm", "mess", "residence hall", "room allocation", "hostel room"));
		keywords.put(ComplaintCategory.FINANCE, List.of(
				"fee", "fees", "tuition", "payment", "refund", "billing", "invoice", "account", "accounts",
				"transaction", "charge", "receipt", "financial aid"));
		keywords.put(ComplaintCategory.IT, List.of(
				"wifi", "wi fi", "internet", "network", "computer", "laptop", "software", "portal", "login",
				"password", "email", "printer", "website", "system outage", "it support", "server", "application"));
		return keywords;
	}
}