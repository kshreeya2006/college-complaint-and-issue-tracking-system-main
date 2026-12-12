(() => {
	const body = document.body;
	const sidebar = document.getElementById("app-sidebar");
	const openButton = document.querySelector("[data-sidebar-open]");
	const closeButton = document.querySelector("[data-sidebar-close]");
	const backdrop = document.querySelector("[data-sidebar-backdrop]");
	const collapseButton = document.querySelector("[data-sidebar-collapse]");

	if (!sidebar || !openButton || !closeButton || !backdrop || !collapseButton) {
		return;
	}

	const mobileQuery = window.matchMedia("(max-width: 767px)");
	const focusableSelector = "a[href], button:not([disabled])";
	let wasCollapsed = false;
	try {
		wasCollapsed = window.localStorage.getItem("campuscare-sidebar-collapsed") === "true";
	} catch {
		wasCollapsed = false;
	}

	function updateCollapseState(collapsed) {
		body.classList.toggle("sidebar-collapsed", collapsed);
		collapseButton.setAttribute("aria-expanded", String(!collapsed));
		collapseButton.setAttribute("aria-label", collapsed ? "Expand sidebar" : "Collapse sidebar");
		collapseButton.setAttribute("title", collapsed ? "Expand sidebar" : "Collapse sidebar");
	}

	function setDrawerOpen(open, restoreFocus) {
		body.classList.toggle("sidebar-open", open);
		backdrop.hidden = !open;
		openButton.setAttribute("aria-expanded", String(open));
		openButton.setAttribute("aria-label", open ? "Close navigation" : "Open navigation");
		sidebar.inert = mobileQuery.matches && !open;
		sidebar.setAttribute("aria-hidden", String(mobileQuery.matches && !open));
		if (open) {
			const firstLink = sidebar.querySelector("a[href]");
			if (firstLink) {
				firstLink.focus();
			}
		} else if (restoreFocus) {
			openButton.focus();
		}
	}

	updateCollapseState(wasCollapsed);
	setDrawerOpen(false, false);
	openButton.addEventListener("click", () => setDrawerOpen(true, false));
	closeButton.addEventListener("click", () => setDrawerOpen(false, true));
	backdrop.addEventListener("click", () => setDrawerOpen(false, true));
	collapseButton.addEventListener("click", () => {
		wasCollapsed = !body.classList.contains("sidebar-collapsed");
		updateCollapseState(wasCollapsed);
		try {
			window.localStorage.setItem("campuscare-sidebar-collapsed", String(wasCollapsed));
		} catch {
			wasCollapsed = body.classList.contains("sidebar-collapsed");
		}
	});

	sidebar.querySelectorAll("a[href]").forEach((link) => {
		link.addEventListener("click", () => {
			if (mobileQuery.matches) {
				setDrawerOpen(false, true);
			}
		});
	});

	document.addEventListener("keydown", (event) => {
		if (!body.classList.contains("sidebar-open")) {
			return;
		}
		if (event.key === "Escape") {
			event.preventDefault();
			setDrawerOpen(false, true);
			return;
		}
		if (event.key !== "Tab") {
			return;
		}
		const focusable = Array.from(sidebar.querySelectorAll(focusableSelector))
			.filter((element) => element.getClientRects().length > 0);
		if (focusable.length === 0) {
			event.preventDefault();
			return;
		}
		const first = focusable[0];
		const last = focusable[focusable.length - 1];
		if (event.shiftKey && document.activeElement === first) {
			event.preventDefault();
			last.focus();
		} else if (!event.shiftKey && document.activeElement === last) {
			event.preventDefault();
			first.focus();
		}
	});

	mobileQuery.addEventListener("change", (event) => {
		if (!event.matches) {
			setDrawerOpen(false, false);
		}
	});

	const studentDashboardLink = sidebar.querySelector("[data-student-dashboard-link]");
	const studentComplaintsLink = sidebar.querySelector("[data-student-complaints-link]");
	if (studentDashboardLink && studentComplaintsLink && window.location.hash === "#student-complaints") {
		studentDashboardLink.classList.remove("is-active");
		studentDashboardLink.removeAttribute("aria-current");
		studentComplaintsLink.classList.add("is-active");
		studentComplaintsLink.setAttribute("aria-current", "page");
	}
})();
