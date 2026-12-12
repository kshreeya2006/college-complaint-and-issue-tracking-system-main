package com.collegecomplaint.system.entity;

public enum AcademicYear {
	FIRST_YEAR("First Year"),
	SECOND_YEAR("Second Year"),
	THIRD_YEAR("Third Year"),
	FOURTH_YEAR("Fourth Year");

	private final String displayName;

	AcademicYear(String displayName) {
		this.displayName = displayName;
	}

	public String getDisplayName() {
		return displayName;
	}
}
