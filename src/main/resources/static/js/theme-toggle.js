(() => {
	const root = document.documentElement;
	const storageKey = "campuscare-theme";
	let savedTheme = null;
	try {
		savedTheme = window.localStorage.getItem(storageKey);
	} catch {
		// Theme switching remains available when browser storage is restricted.
	}
	const prefersDark = typeof window.matchMedia === "function"
		&& window.matchMedia("(prefers-color-scheme: dark)").matches;
	const initialTheme = savedTheme === "light" || savedTheme === "dark"
		? savedTheme
		: prefersDark ? "dark" : "light";

	root.dataset.theme = initialTheme;

	document.addEventListener("DOMContentLoaded", () => {
		root.dataset.themeReady = "true";
		document.querySelectorAll("[data-theme-toggle]").forEach((toggle) => {
			const label = toggle.querySelector("[data-theme-toggle-label]");

			function updateControl() {
				const isDark = root.dataset.theme === "dark";
				toggle.setAttribute("aria-pressed", String(isDark));
				toggle.setAttribute("aria-label", isDark ? "Switch to light mode" : "Switch to dark mode");
				if (label) {
					label.textContent = isDark ? "Light mode" : "Dark mode";
				}
			}

			updateControl();
			toggle.addEventListener("click", () => {
				const nextTheme = root.dataset.theme === "dark" ? "light" : "dark";
				root.dataset.theme = nextTheme;
				try {
					window.localStorage.setItem(storageKey, nextTheme);
				} catch {
					// The active page still switches theme without persistent storage.
				}
				updateControl();
			});
		});
	});
})();
