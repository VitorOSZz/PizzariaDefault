import { createStoredImage, getSlug } from "../../core/utils.js";

const SETTINGS_ENDPOINT = `/${getSlug()}/api/admin/settings`;

function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>\'"]/g, character => ({
        "&": "&amp;",
        "<": "&lt;",
        ">": "&gt;",
        "'": "&#039;",
        '"': "&quot;"
    })[character]);
}

async function request(url, options = {}) {
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
    const response = await fetch(url, {
        ...options,
        headers: {
            Accept: "application/json",
            ...(options.body ? { "Content-Type": "application/json" } : {}),
            ...(csrfToken && csrfHeader ? { [csrfHeader]: csrfToken } : {}),
            ...options.headers
        }
    });
    if (!response.ok) {
        let message = `Falha na solicitação (${response.status}).`;
        try {
            const body = await response.json();
            message = body.detail || body.message || message;
        } catch { }
        throw new Error(message);
    }
    return response.status === 204 ? null : response.json();
}

function renderCategoryOptions(categories) {
    const select = document.getElementById("settings-category");
    const activeCategories = [...categories].sort(compareCategoryOrder).filter(category => category.active);
    select.replaceChildren(new Option("Selecione a categoria", ""), ...activeCategories.map(category =>
        new Option(category.name, category.id)
    ));
}

function compareCategoryOrder(first, second) {
    const orderDifference = Number(first.sortOrder ?? 0) - Number(second.sortOrder ?? 0);
    return orderDifference || String(first.name).localeCompare(String(second.name), "pt-BR", { sensitivity: "base" });
}

function renderCatalogSettings(settings) {
    const list = document.getElementById("settings-categories");
    const categories = [...settings.categories].sort(compareCategoryOrder);
    if (!categories.length) {
        list.innerHTML = '<p class="settings-empty">Nenhuma categoria cadastrada.</p>';
        return;
    }

    list.innerHTML = categories.map(category => `<article class="settings-category-card">
        <div class="settings-category-heading">
            <h3>${escapeHtml(category.name)}</h3>
            <button type="button" class="settings-item-action" data-edit-category="${escapeHtml(category.id)}">Editar categoria</button>
        </div>
        ${category.sizes.length ? `<div class="settings-size-list">${category.sizes.map(size => `<article class="settings-size-card">
            <div class="settings-size-preview" data-size-preview="${escapeHtml(size.id)}"></div>
            <div class="settings-size-details">
                <div class="settings-size-title"><h4>${escapeHtml(size.name)}</h4><button type="button" class="settings-item-status ${size.active ? "active" : "inactive"}" data-toggle-size="${escapeHtml(size.id)}" aria-pressed="${size.active}" aria-label="${size.active ? "Desativar" : "Ativar"} tamanho ${escapeHtml(size.name)}">${size.active ? "Ativo" : "Desativado"}</button></div>
                <p class="settings-size-summary">Até ${escapeHtml(size.maxFlavors ?? 1)} ${Number(size.maxFlavors ?? 1) === 1 ? "sabor" : "sabores"} <span>·</span> Ordem ${escapeHtml(size.sortOrder ?? 0)}</p>
                <div class="settings-size-actions"><button type="button" class="settings-item-action" data-edit-size="${escapeHtml(size.id)}">Editar</button><button type="button" class="settings-item-action settings-delete-action" data-delete-size="${escapeHtml(size.id)}">Excluir</button></div>
            </div>
        </article>`).join("")}</div>` : '<p class="settings-empty">Sem tamanhos cadastrados.</p>'}
    </article>`).join("");

    categories.forEach(category => category.sizes.forEach(size => {
        const preview = list.querySelector(`[data-size-preview="${CSS.escape(String(size.id))}"]`);
        if (preview && size.imageUrl) preview.appendChild(createStoredImage(size.imageUrl, `Imagem de ${size.name}`, "cover"));
        else if (preview) preview.innerHTML = '<span class="settings-size-image-placeholder">Sem imagem</span>';
    }));
}

async function loadCatalogSettings(statusMessage = "") {
    const status = document.getElementById("settings-status");
    status.textContent = statusMessage;
    try {
        const settings = await request(SETTINGS_ENDPOINT);
        renderCatalogSettings(settings);
        renderCategoryOptions(settings.categories);
        return settings;
    } catch (error) {
        status.textContent = error.message || "Não foi possível carregar as configurações.";
        throw error;
    }
}

export function renderSettingsPage() {
    const page = document.getElementById("settings-page");
    if (!page) return;

    page.innerHTML = `<section class="settings-page-content">
        <div class="settings-header">
            <div>
                <h2>Configurações do cardápio</h2>
                <p>Gerencie as categorias e os tamanhos disponíveis na sua pizzaria.</p>
            </div>
        </div>
        <form id="settings-create-form" class="settings-create-form">
            <div class="settings-form-field">
                <label for="settings-item-type">O que deseja adicionar?</label>
                <select id="settings-item-type" name="type">
                    <option value="category">Categoria</option>
                    <option value="size">Tamanho ou opção</option>
                </select>
            </div>
            <div id="settings-category-field" hidden>
                <label for="settings-category">Categoria</label>
                <select id="settings-category" name="categoryId"></select>
            </div>
            <div class="settings-form-field">
                <label for="settings-item-name">Nome</label>
                <input id="settings-item-name" name="name" type="text" maxlength="50" placeholder="Ex.: Bebidas, Pizzas, Média, Água" required>
            </div>
            <button type="submit" class="settings-add">Adicionar</button>
        </form>
        <p id="settings-status" class="settings-status" role="status" aria-live="polite"></p>
        <div id="settings-categories" class="settings-category-list" aria-live="polite">Carregando categorias e tamanhos...</div>
        <div id="settings-editor-backdrop" class="settings-editor-backdrop" hidden></div>
        <aside id="settings-size-editor" class="settings-size-editor" aria-hidden="true"></aside>
    </section>`;

    const form = document.getElementById("settings-create-form");
    const typeSelect = document.getElementById("settings-item-type");
    const categoryField = document.getElementById("settings-category-field");
    const nameInput = document.getElementById("settings-item-name");

    typeSelect.addEventListener("change", () => {
        categoryField.hidden = typeSelect.value !== "size";
        nameInput.placeholder = typeSelect.value === "category"
            ? "Ex.: Bebidas, Pizzas"
            : "Ex.: Média, Grande, Água, Refrigerante";
    });

    form.addEventListener("submit", async event => {
        event.preventDefault();
        const button = form.querySelector("button[type=submit]");
        button.disabled = true;
        try {
            const type = typeSelect.value;
            const body = type === "category"
                ? { name: nameInput.value.trim() }
                : { categoryId: document.getElementById("settings-category").value, name: nameInput.value.trim() };
            if (type === "size" && !body.categoryId) throw new Error("Selecione a categoria do novo tamanho ou opção.");
            await request(`${SETTINGS_ENDPOINT}/${type === "category" ? "categories" : "sizes"}`, {
                method: "POST",
                body: JSON.stringify(body)
            });
            nameInput.value = "";
            await loadCatalogSettings("Item adicionado.");
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) {
            document.getElementById("settings-status").textContent = error.message || "Não foi possível adicionar o item.";
        } finally {
            button.disabled = false;
        }
    });

    if (!page.dataset.settingsActionsBound) {
        page.dataset.settingsActionsBound = "true";
        page.addEventListener("click", async event => {
            const button = event.target.closest("button[data-edit-category], button[data-edit-size], button[data-delete-size], button[data-delete-category], button[data-toggle-category], button[data-toggle-size]");
            if (!button) return;
            if (button.dataset.editCategory) { openCategoryEditor(button.dataset.editCategory); return; }
            if (button.dataset.editSize) { openSizeEditor(button.dataset.editSize); return; }
            if (button.dataset.toggleCategory || button.dataset.toggleSize) {
                const isCategoryToggle = Boolean(button.dataset.toggleCategory);
                const id = isCategoryToggle ? button.dataset.toggleCategory : button.dataset.toggleSize;
                const kind = isCategoryToggle ? "categories" : "sizes";
                const isActive = button.getAttribute("aria-pressed") === "true";
                button.disabled = true;
                try {
                    await request(`${SETTINGS_ENDPOINT}/${kind}/${encodeURIComponent(id)}/${isActive ? "deactivate" : "reactivate"}`, { method: "PUT" });
                    await loadCatalogSettings(`${isCategoryToggle ? "Categoria" : "Tamanho"} ${isActive ? "desativado" : "ativado"}.`);
                    window.dispatchEvent(new Event("admin-catalog-refresh"));
                } catch (error) {
                    document.getElementById("settings-status").textContent = error.message || "Não foi possível alterar o status.";
                    button.disabled = false;
                }
                return;
            }
            const isCategory = Boolean(button.dataset.deleteCategory);
            const itemName = isCategory ? button.closest(".settings-category-card").querySelector("h3").textContent : button.closest(".settings-size-card").querySelector("h4").textContent;
            if (!window.confirm(`Excluir ${isCategory ? "a categoria" : "o tamanho"} ${itemName}?`)) return;
            button.disabled = true;
            try {
                const kind = isCategory ? "categories" : "sizes";
                const id = isCategory ? button.dataset.deleteCategory : button.dataset.deleteSize;
                await request(`${SETTINGS_ENDPOINT}/${kind}/${encodeURIComponent(id)}`, { method: "DELETE" });
                await loadCatalogSettings("Item excluído."); window.dispatchEvent(new Event("admin-catalog-refresh"));
            } catch (error) { document.getElementById("settings-status").textContent = error.message || "Não foi possível excluir."; button.disabled = false; }
            return;
        });
        document.getElementById("settings-editor-backdrop").addEventListener("click", closeSizeEditor);
    }

    loadCatalogSettings().catch(() => {});
}

async function openSizeEditor(sizeId) {
    const settings = await request(SETTINGS_ENDPOINT);
    const size = settings.categories.flatMap(category => category.sizes).find(item => String(item.id) === String(sizeId));
    if (!size) return;
    const editor = document.getElementById("settings-size-editor");
    const backdrop = document.getElementById("settings-editor-backdrop");
    editor.innerHTML = `<header class="settings-editor-header"><div><span>Editar tamanho</span><h3>${escapeHtml(size.name)}</h3></div><button type="button" class="settings-editor-close" aria-label="Fechar">×</button></header>
        <form class="settings-editor-form">
            <label>Máximo de sabores<input name="maxFlavors" type="number" min="1" step="1" value="${escapeHtml(size.maxFlavors ?? 1)}" required></label>
            <label>Ordem de exibição<input name="sortOrder" type="number" step="1" value="${escapeHtml(size.sortOrder ?? 0)}" required></label>
            <label>Ajuste da imagem<select name="imageFit"><option value="COVER" ${size.imageFit === "COVER" ? "selected" : ""}>Cobrir bordas</option><option value="CONTAIN" ${size.imageFit === "CONTAIN" ? "selected" : ""}>Mostrar imagem inteira</option><option value="FILL" ${size.imageFit === "FILL" ? "selected" : ""}>Esticar imagem</option></select></label>
            <div class="settings-editor-image"><div class="settings-size-preview" data-editor-preview></div><label class="settings-size-upload" for="settings-editor-image">${size.imageUrl ? "Enviar nova imagem" : "Adicionar imagem"}</label><input id="settings-editor-image" type="file" accept="image/jpeg,image/png,image/webp" hidden></div>
            <button type="submit" class="settings-add">Salvar alterações</button>
        </form>`;
    const preview = editor.querySelector("[data-editor-preview]");
    const fitSelect = editor.querySelector('[name="imageFit"]');
    if (size.imageUrl) preview.appendChild(createStoredImage(size.imageUrl, `Imagem de ${size.name}`, "cover"));
    else preview.innerHTML = '<span class="settings-size-image-placeholder">Sem imagem</span>';
    preview.querySelector("img")?.style.setProperty("object-fit", (size.imageFit || "COVER").toLowerCase());
    fitSelect.addEventListener("change", () => preview.querySelector("img")?.style.setProperty("object-fit", fitSelect.value.toLowerCase()));
    editor.classList.add("open");
    editor.setAttribute("aria-hidden", "false");
    backdrop.hidden = false;
    editor.querySelector(".settings-editor-close").addEventListener("click", closeSizeEditor);
    editor.querySelector("[data-editor-toggle-size]").addEventListener("click", async event => {
        const button = event.currentTarget;
        const active = button.getAttribute("aria-pressed") === "true";
        button.disabled = true;
        try {
            await request(`${SETTINGS_ENDPOINT}/sizes/${encodeURIComponent(size.id)}/${active ? "deactivate" : "reactivate"}`, { method: "PUT" });
            closeSizeEditor();
            await loadCatalogSettings(`Tamanho ${active ? "desativado" : "ativado"}.`);
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) {
            document.getElementById("settings-status").textContent = error.message || "Não foi possível alterar o status.";
            button.disabled = false;
        }
    });
    editor.querySelector("[data-editor-delete-size]").addEventListener("click", async event => {
        if (!window.confirm(`Excluir o tamanho ${size.name}?`)) return;
        const button = event.currentTarget;
        button.disabled = true;
        try {
            await request(`${SETTINGS_ENDPOINT}/sizes/${encodeURIComponent(size.id)}`, { method: "DELETE" });
            closeSizeEditor();
            await loadCatalogSettings("Tamanho excluído.");
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) {
            document.getElementById("settings-status").textContent = error.message || "Não foi possível excluir o tamanho.";
            button.disabled = false;
        }
    });
    editor.querySelector("#settings-editor-image").addEventListener("change", async event => {
        const file = event.target.files[0];
        if (!file) return;
        try {
            await uploadSizeImage(size.id, file);
            const refreshed = await request(SETTINGS_ENDPOINT);
            const updated = refreshed.categories.flatMap(category => category.sizes).find(item => String(item.id) === String(size.id));
            if (updated?.imageUrl) preview.replaceChildren(createStoredImage(updated.imageUrl, `Imagem de ${size.name}`, "cover"));
            document.getElementById("settings-status").textContent = "Imagem do tamanho atualizada.";
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) {
            document.getElementById("settings-status").textContent = error.message || "Não foi possível enviar a imagem.";
        }
    });
    editor.querySelector("form").addEventListener("submit", async event => {
        event.preventDefault();
        const form = event.currentTarget;
        const maxFlavors = Number(form.elements.maxFlavors.value);
        const sortOrder = Number(form.elements.sortOrder.value);
        if (!Number.isInteger(maxFlavors) || maxFlavors < 1 || !Number.isInteger(sortOrder)) return;
        try {
            await request(`${SETTINGS_ENDPOINT}/sizes/${encodeURIComponent(size.id)}`, { method: "PUT", body: JSON.stringify({ maxFlavors, sortOrder, imageFit: fitSelect.value }) });
            closeSizeEditor();
            await loadCatalogSettings("Tamanho atualizado.");
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) { document.getElementById("settings-status").textContent = error.message || "Não foi possível salvar o tamanho."; }
    });
}

async function openCategoryEditor(categoryId) {
    const editor = document.getElementById("settings-size-editor");
    const backdrop = document.getElementById("settings-editor-backdrop");
    editor.innerHTML = `<header class="settings-editor-header"><div><span class="settings-editor-skeleton settings-editor-skeleton-caption"></span><span class="settings-editor-skeleton settings-editor-skeleton-title"></span></div><span class="settings-editor-skeleton settings-editor-skeleton-close"></span></header><div class="settings-editor-skeleton-form"><span></span><span></span><span></span><span></span></div>`;
    editor.classList.add("open");
    editor.setAttribute("aria-hidden", "false");
    backdrop.hidden = false;
    let settings;
    try {
        settings = await request(SETTINGS_ENDPOINT);
    } catch (error) {
        closeSizeEditor();
        document.getElementById("settings-status").textContent = error.message || "Não foi possível carregar a categoria.";
        return;
    }
    const category = settings.categories.find(item => String(item.id) === String(categoryId));
    if (!category) { closeSizeEditor(); return; }
    editor.innerHTML = `<header class="settings-editor-header"><div><span>Editar categoria</span><h3>${escapeHtml(category.name)}</h3></div><button type="button" class="settings-editor-close" aria-label="Fechar">×</button></header>
        <form class="settings-editor-form">
            <label>Nome<input name="name" type="text" maxlength="50" value="${escapeHtml(category.name)}" required></label>
            <label>Ordem de exibição<input name="sortOrder" type="number" step="1" value="${escapeHtml(category.sortOrder ?? 0)}" required></label>
            <label class="settings-category-active-control"><span>Status da categoria</span><button type="button" class="settings-category-active-toggle ${category.active ? "is-active" : "is-inactive"}" data-editor-toggle-category aria-pressed="${category.active}"><span class="settings-category-active-indicator"></span><span data-status-label>${category.active ? "Ativa" : "Desativada"}</span></button></label>
            <button type="button" class="settings-item-action settings-delete-action" data-editor-delete-category>Excluir categoria</button>
            <button type="submit" class="settings-add">Salvar alterações</button>
        </form>`;
    editor.classList.add("open");
    editor.setAttribute("aria-hidden", "false");
    backdrop.hidden = false;
    editor.querySelector(".settings-editor-close").addEventListener("click", closeSizeEditor);
    editor.querySelector("[data-editor-toggle-category]").addEventListener("click", event => {
        const button = event.currentTarget;
        const active = button.getAttribute("aria-pressed") !== "true";
        button.setAttribute("aria-pressed", String(active));
        button.classList.toggle("is-active", active);
        button.classList.toggle("is-inactive", !active);
        button.querySelector("[data-status-label]").textContent = active ? "Ativa" : "Desativada";
    });
    editor.querySelector("[data-editor-delete-category]").addEventListener("click", async event => {
        if (!window.confirm(`Excluir a categoria ${category.name}?`)) return;
        const button = event.currentTarget;
        button.disabled = true;
        try {
            await request(`${SETTINGS_ENDPOINT}/categories/${encodeURIComponent(category.id)}`, { method: "DELETE" });
            closeSizeEditor();
            await loadCatalogSettings("Categoria excluída.");
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) {
            document.getElementById("settings-status").textContent = error.message || "Não foi possível excluir a categoria.";
            button.disabled = false;
        }
    });
    editor.querySelector("form").addEventListener("submit", async event => {
        event.preventDefault();
        const form = event.currentTarget;
        const name = form.elements.name.value.trim();
        const sortOrder = Number(form.elements.sortOrder.value);
        const active = editor.querySelector("[data-editor-toggle-category]").getAttribute("aria-pressed") === "true";
        if (!name || name.length > 50 || !Number.isInteger(sortOrder)) return;
        try {
            await request(`${SETTINGS_ENDPOINT}/categories/${encodeURIComponent(category.id)}`, { method: "PUT", body: JSON.stringify({ name, sortOrder, active }) });
            closeSizeEditor();
            await loadCatalogSettings("Categoria atualizada.");
            window.dispatchEvent(new Event("admin-catalog-refresh"));
        } catch (error) { document.getElementById("settings-status").textContent = error.message || "Não foi possível salvar a categoria."; }
    });
}

function closeSizeEditor() {
    const editor = document.getElementById("settings-size-editor");
    editor.classList.remove("open");
    editor.setAttribute("aria-hidden", "true");
    document.getElementById("settings-editor-backdrop").hidden = true;
}

async function uploadSizeImage(sizeId, file) {
    if (!file.type.match(/^image\/(jpeg|png|webp)$/) && !/\.(jpe?g|png|webp)$/i.test(file.name)) {
        throw new Error("Selecione uma imagem JPEG, PNG ou WebP.");
    }
    if (file.size > 10 * 1024 * 1024) throw new Error("A imagem deve ter no máximo 10 MB.");
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
    const headers = { Accept: "application/json" };
    if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
    const data = new FormData();
    data.append("file", file);
    const response = await fetch(`${SETTINGS_ENDPOINT}/sizes/${encodeURIComponent(sizeId)}/image`, {
        method: "PUT", headers, body: data
    });
    if (!response.ok) {
        let message = `Falha no envio da imagem (${response.status}).`;
        try { const body = await response.json(); message = body.detail || body.message || message; } catch { }
        throw new Error(message);
    }
    return response.json();
}
