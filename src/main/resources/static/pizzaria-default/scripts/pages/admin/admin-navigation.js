document.addEventListener("DOMContentLoaded", () => {
    const productsButton = document.getElementById("products-page-button");
    const settingsButton = document.getElementById("settings-page-button");

    function showPage(page, activeButton) {
        document.getElementById("products-page").hidden = page !== "products";
        document.getElementById("settings-page").hidden = page !== "settings";
        document.querySelector("#aside-and-content aside button.active")?.classList.remove("active");
        activeButton.classList.add("active");
    }

    productsButton.addEventListener("click", () => showPage("products", productsButton));
    settingsButton.addEventListener("click", () => {
        if (typeof renderSettingsPage === "function") renderSettingsPage();
        showPage("settings", settingsButton);
    });
});
