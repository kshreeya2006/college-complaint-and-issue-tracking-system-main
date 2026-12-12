package com.collegecomplaint.system.entity;

import java.util.Arrays;
import java.util.List;

public enum StudentDepartment {
	COMPUTER_SCIENCE_ENGINEERING("Computer Science Engineering"),
	ELECTRICAL_AND_ELECTRONICS_ENGINEERING("Electrical and Electronics Engineering"),
	ELECTRONICS_AND_COMMUNICATION_ENGINEERING("Electronics and Communication Engineering"),
	CIVIL_ENGINEERING("Civil Engineering"),
	MECHANICAL_ENGINEERING("Mechanical Engineering"),
	INFORMATION_TECHNOLOGY("Information Technology"),
	ARTIFICIAL_INTELLIGENCE_AND_MACHINE_LEARNING("Artificial Intelligence & Machine Learning"),
	DATA_SCIENCE("Data Science"),
	CYBER_SECURITY("Cyber Security"),
	INTERNET_OF_THINGS("Internet of Things");

	private final String displayName;

	StudentDepartment(String displayName) {
		this.displayName = displayName;
	}

	public String getDisplayName() {
		return displayName;
	}

	public static List<String> names() {
		return Arrays.stream(values()).map(StudentDepartment::getDisplayName).toList();
	}
}
