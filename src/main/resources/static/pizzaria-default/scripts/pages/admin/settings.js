function escapeSettingsHtml(value) {
    return String(value ?? "").replace(/[&<>\'"]/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        "'": "&#039;",
        '"': "&quot;"
    })[character]);
}

function renderSettingsPage() {
    const page = document.getElementById("settings-page");
    if (!page) return;

    page.innerHTML = `<section class="settings-page-content">
        <div class="settings-header">
            <div>
                <h2>Configurações</h2>
                <p>Configurações da pizzaria serão disponibilizadas aqui.</p>
            </div>
        </div>
    </section>`;
}
