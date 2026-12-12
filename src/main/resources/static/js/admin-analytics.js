(() => {
	"use strict";

	const analytics = window.campuscareAnalytics;
	if (!analytics) {
		return;
	}

	if (!window.Chart) {
		const fallback = document.getElementById("analytics-chart-fallback");
		if (fallback) {
			fallback.hidden = false;
		}
		return;
	}

	const categoryColors = ["#5367c5", "#4385c5", "#3b9b91", "#d49735", "#8a68c4", "#d16d78"];
	const statusColors = {
		SUBMITTED: "#4b82cc",
		ASSIGNED: "#8068c8",
		IN_PROGRESS: "#d49735",
		RESOLVED: "#379579",
		REJECTED: "#ce6471"
	};
	const feedbackColors = ["#d49735", "#379579", "#ce6471"];
	const numberFormat = new Intl.NumberFormat();
	const statusLabels = {
		SUBMITTED: "Submitted",
		ASSIGNED: "Assigned",
		IN_PROGRESS: "In Progress",
		RESOLVED: "Resolved",
		REJECTED: "Rejected"
	};

	function formatNumber(value) {
		return numberFormat.format(Number(value) || 0);
	}

	function percentage(value, total) {
		return total > 0 ? `${((value / total) * 100).toFixed(1)}%` : "0.0%";
	}

	function chartColors() {
		const styles = getComputedStyle(document.body);
		return {
			text: styles.getPropertyValue("--app-text").trim() || "#17243b",
			muted: styles.getPropertyValue("--app-muted").trim() || "#65738a",
			border: styles.getPropertyValue("--app-border").trim() || "#e2e7f1",
			surface: styles.getPropertyValue("--app-surface").trim() || "#ffffff"
		};
	}

	function commonOptions() {
		const colors = chartColors();
		return {
			responsive: true,
			maintainAspectRatio: false,
			animation: false,
			plugins: {
				legend: {
					labels: {
						color: colors.text,
						usePointStyle: true,
						padding: 18
					}
				},
				tooltip: {
					backgroundColor: colors.surface,
					titleColor: colors.text,
					bodyColor: colors.text,
					borderColor: colors.border,
					borderWidth: 1,
					padding: 12
				}
			}
		};
	}

	function doughnutOptions(total) {
		const options = commonOptions();
		options.cutout = "64%";
		options.plugins.tooltip.callbacks = {
			label(context) {
				const value = Number(context.raw) || 0;
				return `${context.label.split(" (")[0]}: ${formatNumber(value)} (${percentage(value, total)})`;
			}
		};
		options.plugins.legend.position = "bottom";
		return options;
	}

	function axisOptions() {
		const colors = chartColors();
		return {
			x: {
				beginAtZero: true,
				ticks: {
					color: colors.muted,
					precision: 0
				},
				grid: {
					color: colors.border
				}
			},
			y: {
				ticks: {
					color: colors.muted
				},
				grid: {
					display: false
				}
			}
		};
	}

	function chartFor(id, config) {
		const canvas = document.getElementById(id);
		return canvas ? new Chart(canvas, config) : null;
	}

	const charts = [];
	const categories = analytics.categoryDistribution || [];
	const categoryTotal = categories.reduce((total, item) => total + Number(item.count || 0), 0);
	if (categoryTotal > 0) {
		const chart = chartFor("category-chart", {
			type: "doughnut",
			data: {
				labels: categories.map((item) => `${item.label} (${formatNumber(item.count)})`),
				datasets: [{
					data: categories.map((item) => Number(item.count) || 0),
					backgroundColor: categories.map((_, index) => categoryColors[index % categoryColors.length]),
					borderColor: chartColors().surface,
					borderWidth: 3,
					hoverOffset: 7
				}]
			},
			options: doughnutOptions(categoryTotal)
		});
		if (chart) charts.push(chart);
	}

	const statuses = analytics.statusDistribution || [];
	const statusTotal = statuses.reduce((total, item) => total + Number(item.count || 0), 0);
	if (statusTotal > 0) {
		const orderedStatuses = Object.keys(statusLabels)
			.map((status) => statuses.find((item) => item.status === status))
			.filter(Boolean);
		const options = commonOptions();
		options.plugins.legend.display = false;
		options.scales = {
			x: {
				ticks: { color: chartColors().muted },
				grid: { display: false }
			},
			y: {
				beginAtZero: true,
				ticks: { color: chartColors().muted, precision: 0 },
				grid: { color: chartColors().border }
			}
		};
		options.plugins.tooltip.callbacks = {
			label(context) {
				return ` ${formatNumber(context.raw)} complaints`;
			}
		};
		const chart = chartFor("status-chart", {
			type: "bar",
			data: {
				labels: orderedStatuses.map((item) => statusLabels[item.status]),
				datasets: [{
					data: orderedStatuses.map((item) => Number(item.count) || 0),
					backgroundColor: orderedStatuses.map((item) => statusColors[item.status]),
					borderRadius: 6,
					maxBarThickness: 46
				}]
			},
			options
		});
		if (chart) charts.push(chart);
	}

	const monthlyTrends = [...(analytics.monthlyTrends || [])]
		.sort((left, right) => left.year - right.year || left.month - right.month);
	if (monthlyTrends.length > 0) {
		const monthFormat = new Intl.DateTimeFormat(undefined, { month: "short", timeZone: "UTC" });
		const options = commonOptions();
		options.plugins.legend.display = false;
		options.scales = {
			x: {
				ticks: {
					color: chartColors().muted,
					maxRotation: 45,
					minRotation: 0
				},
				grid: { display: false }
			},
			y: {
				beginAtZero: true,
				ticks: { color: chartColors().muted, precision: 0 },
				grid: { color: chartColors().border }
			}
		};
		options.plugins.tooltip.callbacks = {
			label(context) {
				return ` ${formatNumber(context.raw)} complaints submitted`;
			}
		};
		const chart = chartFor("monthly-chart", {
			type: "line",
			data: {
				labels: monthlyTrends.map((item) =>
					`${monthFormat.format(new Date(Date.UTC(item.year, item.month - 1, 1)))} ${item.year}`),
				datasets: [{
					label: "Complaints",
					data: monthlyTrends.map((item) => Number(item.count) || 0),
					borderColor: "#5367c5",
					backgroundColor: "rgba(83, 103, 197, 0.14)",
					fill: true,
					tension: 0.25,
					pointRadius: 3,
					pointHoverRadius: 5
				}]
			},
			options
		});
		if (chart) charts.push(chart);
	}

	const departments = analytics.departmentDistribution || [];
	if (departments.length > 0) {
		const departmentFrame = document.querySelector(".analytics-department-chart-frame");
		if (departmentFrame) {
			departmentFrame.style.height = `${Math.min(640, Math.max(300, departments.length * 38 + 80))}px`;
		}
		const options = commonOptions();
		options.indexAxis = "y";
		options.plugins.legend.display = false;
		options.scales = axisOptions();
		options.scales.y.ticks.autoSkip = false;
		options.scales.y.ticks.callback = function (value) {
			const label = String(this.getLabelForValue(value));
			const words = label.split(/\s+/);
			const lines = [];
			let line = "";
			words.forEach((word) => {
				if (line && `${line} ${word}`.length > 20) {
					lines.push(line);
					line = word;
				} else {
					line = line ? `${line} ${word}` : word;
				}
			});
			if (line) lines.push(line);
			return lines;
		};
		options.plugins.tooltip.callbacks = {
			label(context) {
				return ` ${formatNumber(context.raw)} complaints`;
			}
		};
		const chart = chartFor("department-chart", {
			type: "bar",
			data: {
				labels: departments.map((item) => item.departmentName),
				datasets: [{
					label: "Complaints",
					data: departments.map((item) => Number(item.count) || 0),
					backgroundColor: departments.map((_, index) => categoryColors[index % categoryColors.length]),
					borderRadius: 6,
					maxBarThickness: 26
				}]
			},
			options
		});
		if (chart) charts.push(chart);
	}

	const feedback = analytics.resolutionFeedback || {};
	const feedbackLabels = ["Pending", "Confirmed", "Not Resolved"];
	const feedbackValues = [
		Number(feedback.pendingConfirmations) || 0,
		Number(feedback.confirmedResponses) || 0,
		Number(feedback.notResolvedResponses) || 0
	];
	const feedbackTotal = feedbackValues.reduce((total, value) => total + value, 0);
	if (feedbackTotal > 0) {
		const chart = chartFor("feedback-chart", {
			type: "doughnut",
			data: {
				labels: feedbackLabels.map((label, index) => `${label} (${formatNumber(feedbackValues[index])})`),
				datasets: [{
					data: feedbackValues,
					backgroundColor: feedbackColors,
					borderColor: chartColors().surface,
					borderWidth: 3,
					hoverOffset: 7
				}]
			},
			options: doughnutOptions(feedbackTotal)
		});
		if (chart) charts.push(chart);
	}

	function updateTheme() {
		const colors = chartColors();
		charts.forEach((chart) => {
			if (chart.options.plugins.legend.labels) {
				chart.options.plugins.legend.labels.color = colors.text;
			}
			if (chart.options.scales) {
				Object.values(chart.options.scales).forEach((scale) => {
					scale.ticks.color = colors.muted;
					if (scale.grid && scale.grid.display !== false) {
						scale.grid.color = colors.border;
					}
				});
			}
			chart.options.plugins.tooltip.backgroundColor = colors.surface;
			chart.options.plugins.tooltip.titleColor = colors.text;
			chart.options.plugins.tooltip.bodyColor = colors.text;
			chart.options.plugins.tooltip.borderColor = colors.border;
			chart.data.datasets.forEach((dataset) => {
				if (dataset.borderWidth === 3) {
					dataset.borderColor = colors.surface;
				}
			});
			chart.update("none");
		});
	}

	new MutationObserver(updateTheme).observe(document.documentElement, {
		attributes: true,
		attributeFilter: ["data-theme"]
	});
})();
