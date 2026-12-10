(() => {
	const storageKey = "campuscare-theme";
	const savedTheme = window.localStorage.getItem(storageKey);
	const initialTheme = savedTheme === "light" || savedTheme === "dark"
		? savedTheme
		: window.matchMedia("(prefers-color-scheme: dark)").matches ? "dark" : "light";

	document.documentElement.dataset.theme = initialTheme;

	document.addEventListener("DOMContentLoaded", () => {
		document.querySelectorAll("[data-theme-toggle]").forEach((toggle) => {
			const label = toggle.querySelector("[data-theme-toggle-label]");

			function updateControl() {
				const isDark = document.documentElement.dataset.theme === "dark";
				toggle.setAttribute("aria-pressed", String(isDark));
				toggle.setAttribute("aria-label", isDark ? "Switch to light mode" : "Switch to dark mode");
				if (label) {
					label.textContent = isDark ? "Light mode" : "Dark mode";
				}
			}

			updateControl();
			toggle.addEventListener("click", () => {
				const nextTheme = document.documentElement.dataset.theme === "dark" ? "light" : "dark";
				document.documentElement.dataset.theme = nextTheme;
				window.localStorage.setItem(storageKey, nextTheme);
				updateControl();
			});
		});
	});
})();
