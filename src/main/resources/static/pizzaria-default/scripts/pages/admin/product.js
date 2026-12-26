import { createStoredImage, getSlug, getStoredImageUrl } from "../../core/utils.js";

const tenantSlug = getSlug();
const API = `/${tenantSlug}/api`;
const ADMIN_CATALOG_ENDPOINT = `${API}/admin/catalog`;
const form = document.querySelector("#product form");
const dialog = document.getElementById("product");
const nameInput = document.getElementById("name");
const descriptionInput = document.getElementById("desc");
const imageFileInput = document.getElementById("image_file");
const previewImage = document.getElementById("preview-image");
const previewLabel = document.querySelector("#image-preview span");
const imageFileName = document.getElementById("image-file-name");
const imageFitSelect = document.getElementById("image-fit");
const sizePrices = document.getElementById("size-prices");
const saveButton = document.getElementById("save-product");
const errorMessage = document.getElementById("product-form-error");

let catalog = [];
let productPageInitialized = false;
let editingProductId = null;
let existingImageUrl = "";

function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>\'"]/g, character => ({
        "&": "&amp;", "<": "&lt;", ">": "&gt;", "'": "&#039;", '"': "&quot;"
    })[character]);
}

function formatCatalogPrice(priceCents) {
    return (Number(priceCents || 0) / 100).toLocaleString("pt-BR", { style: "currency", currency: "BRL" });
}

function getCatalogProducts() {
    const products = new Map();
    catalog.forEach(category => (category.sizes || []).forEach(size => (size.products || []).forEach(product => {
        const key = String(product.id);
        let item = products.get(key);
        if (!item) {
            item = { ...product, categoryName: product.categoryName || category.name, categoryId: product.categoryId || category.id, sizes: [] };
            products.set(key, item);
        }
        if (!item.sizes.some(existing => String(existing.id) === String(size.id))) {
            item.sizes.push({ id: size.id, name: size.name, price: product.price });
        }
    })));
    return [...products.values()];
}

function renderSizeNavigation() {
    const nav = document.querySelector("#table-and-nav > nav");
    const sizeEntries = new Map();
    catalog.forEach(category => (category.sizes || []).forEach(size => {
        const id = String(size.id);
        if (!sizeEntries.has(id)) sizeEntries.set(id, { id, name: size.name, categories: new Set() });
        sizeEntries.get(id).categories.add(category.name);
    }));
    const filters = [{ id: "all", name: "Todos" }, ...[...sizeEntries.values()].map(size => ({
        id: size.id,
        name: size.categories.size > 1 ? `${[...size.categories].join(", ")} ${size.name}` : `${[...size.categories][0] || ""} ${size.name}`.trim()
    }))];
    nav.replaceChildren(...filters.map((size, index) => {
        const button = document.createElement("button");
        button.type = "button";
        button.textContent = size.name;
        button.classList.toggle("border-bottom-active", index === 0);
        button.addEventListener("click", () => {
            nav.querySelector(".border-bottom-active")?.classList.remove("border-bottom-active");
            button.classList.add("border-bottom-active");
            renderCatalogTable(size.id);
        });
        return button;
    }));
}

function bindProductActions(tableBody) {
    tableBody.addEventListener("click", async event => {
        const button = event.target.closest("button[data-edit-id], button[data-delete-id]");
        if (!button) return;
        if (button.dataset.editId) {
            const product = getCatalogProducts().find(item => String(item.id) === button.dataset.editId);
            if (product) openProductDialog(product);
            return;
        }
        const productName = button.getAttribute("aria-label")?.replace(/^Excluir\s+/, "") || "este produto";
        if (!window.confirm(`Deseja excluir ${productName}?`)) return;
        button.disabled = true;
        try {
            await request(`${API}/admin/products/${encodeURIComponent(button.dataset.deleteId)}`, { method: "DELETE" });
            await loadProductsFromBackend();
        } catch (error) {
            window.alert(error.message || "Não foi possível excluir o produto.");
            button.disabled = false;
        }
    });
}

function renderCatalogTable(sizeId = "all") {
    const tableBody = document.getElementById("products-list");
    const count = document.querySelector("#main-header h3");
    const allProducts = getCatalogProducts();
    const visibleProducts = sizeId === "all" ? allProducts : allProducts.filter(product => product.sizes.some(size => String(size.id) === sizeId));
    count.textContent = `${allProducts.length} ${allProducts.length === 1 ? "produto cadastrado" : "produtos cadastrados"}`;
    const rows = visibleProducts.map(product => {
        const prices = product.sizes.filter(size => sizeId === "all" || String(size.id) === sizeId).map(size => Number(size.price)).filter(Number.isFinite);
        const min = Math.min(...prices);
        const max = Math.max(...prices);
        const price = min === max ? formatCatalogPrice(min) : `${formatCatalogPrice(min)} – ${formatCatalogPrice(max)}`;
        const image = createStoredImage(product.imageUrl, product.name, product.imageFit);
        image.className = "catalog-product-image";
        const row = document.createElement("tr");
        row.innerHTML = `<td><div class="product-name"><div class="product-text"><h4>${escapeHtml(product.name)}</h4><p>${escapeHtml(product.description)}</p></div></div></td>
            <td class="price">${price}</td><td><span class="status ${product.active ? "active" : "inactive"}">${product.active ? "Ativo" : "Inativo"}</span></td>
            <td><div class="product-options"><button type="button" class="edit" data-edit-id="${escapeHtml(product.id)}" aria-label="Editar ${escapeHtml(product.name)}"><img src="/${tenantSlug}/api/images/icons-edit.svg" alt=""></button>
            <button type="button" class="delete" data-delete-id="${escapeHtml(product.id)}" aria-label="Excluir ${escapeHtml(product.name)}"><img src="/${tenantSlug}/api/images/icons-delete.svg" alt=""></button></div></td>`;
        row.querySelector(".product-name").prepend(image);
        return row;
    });
    if (rows.length) tableBody.replaceChildren(...rows);
    else tableBody.innerHTML = '<tr><td colspan="4">Nenhum produto encontrado.</td></tr>';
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
        try { message = (await response.json()).detail || message; } catch { }
        throw new Error(message);
    }
    return response.status === 204 ? null : response.json();
}

async function loadProductsFromBackend() {
    catalog = await request(ADMIN_CATALOG_ENDPOINT);
    renderSizeNavigation();
    renderCatalogTable();
}

function renderSizePrices(categoryId, existingPrices = []) {
    const selected = new Map(existingPrices.map(price => [String(price.sizeId), price.priceCents]));
    const category = catalog.find(item => String(item.id) === String(categoryId));
    const sizes = (category?.sizes || []).filter(size => size.active || selected.has(String(size.id)));
    sizePrices.replaceChildren(...sizes.map(size => {
        const row = document.createElement("div");
        row.className = "size-price-row";
        row.innerHTML = `<label class="size-checkbox"><input type="checkbox" data-size-id="${escapeHtml(size.id)}" ${selected.has(String(size.id)) ? "checked" : ""} aria-label="Disponibilizar ${escapeHtml(size.name)}"></label>
            <div class="size-price-content"><label>${escapeHtml(size.name)}</label><div class="price-input"><span>R$</span><input type="number" min="0" step="0.01" data-price-id="${escapeHtml(size.id)}" value="${selected.has(String(size.id)) ? (Number(selected.get(String(size.id))) / 100).toFixed(2) : ""}" placeholder="0,00" aria-label="Preço ${escapeHtml(size.name)}"></div></div>`;
        const checkbox = row.querySelector("input[type=checkbox]");
        const price = row.querySelector("input[type=number]");
        price.disabled = !checkbox.checked;
        checkbox.addEventListener("change", () => { price.disabled = !checkbox.checked; });
        return row;
    }));
}

function setPreview(url) {
    const requestedUrl = String(url || "").trim();
    previewImage.dataset.requestedUrl = requestedUrl;
    previewImage.onerror = null;
    if (!url) {
        previewImage.hidden = true;
        previewImage.removeAttribute("src");
        previewLabel.hidden = false;
        return;
    }
    previewImage.hidden = false;
    previewLabel.hidden = true;
    previewImage.style.objectFit = imageFitSelect.value.toLowerCase();
    previewImage.onerror = () => { previewImage.hidden = true; previewLabel.hidden = false; };
    getStoredImageUrl(requestedUrl).then(resolved => {
        if (previewImage.dataset.requestedUrl !== requestedUrl) return;
        previewImage.src = resolved;
    }).catch(() => {
        if (previewImage.dataset.requestedUrl === requestedUrl) {
            previewImage.hidden = true;
            previewLabel.hidden = false;
        }
    });
}

function openProductDialog(product = null) {
    editingProductId = product?.id || null;
    form.reset();
    errorMessage.hidden = true;
    imageFileInput.value = "";
    existingImageUrl = product?.imageUrl || "";
    imageFileName.textContent = "JPEG, PNG ou WebP · até 10 MB";
    imageFitSelect.value = product?.imageFit || "COVER";
    document.querySelector("#product_header h1").textContent = product ? "Editar produto" : "Adicionar produto";
    document.querySelector("#product_header p").textContent = product ? "Atualize os dados do produto" : "Preencha os dados do novo produto";
    saveButton.textContent = product ? "Salvar alterações" : "Adicionar produto";
    nameInput.value = product?.name || "";
    descriptionInput.value = product?.description || "";
    document.getElementById(product?.active === false ? "status_inactive" : "status_active").checked = true;
    const categorySelect = document.getElementById("product-category");
    categorySelect.replaceChildren(...catalog.filter(category => category.active || String(category.id) === String(product?.categoryId)).map(category => {
        const option = document.createElement("option");
        option.value = category.id;
        option.textContent = category.name;
        return option;
    }));
    if (product) categorySelect.value = product.categoryId;
    if (!categorySelect.value && catalog.length) categorySelect.selectedIndex = 0;
    const categoryId = categorySelect.value;
    const prices = product?.sizes.map(size => ({ sizeId: size.id, priceCents: size.price })) || [];
    renderSizePrices(categoryId, prices);
    setPreview(product?.imageUrl || "");
    dialog.showModal();
}

async function uploadImage(file) {
    const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
    const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
    const headers = { Accept: "application/json" };
    if (csrfToken && csrfHeader) headers[csrfHeader] = csrfToken;
    const response = await fetch(`${API}/admin/images`, {
        method: "POST",
        headers,
        body: (() => { const data = new FormData(); data.append("file", file); return data; })()
    });
    if (!response.ok) {
        let message = `Falha no envio da imagem (${response.status}).`;
        try { const body = await response.json(); message = body.detail || body.message || message; } catch { }
        throw new Error(message);
    }
    return (await response.json()).imageUrl;
}

async function submitProduct(event) {
    event.preventDefault();
    errorMessage.hidden = true;
    saveButton.disabled = true;
    try {
        let imageUrl = existingImageUrl;
        if (imageFileInput.files[0]) imageUrl = await uploadImage(imageFileInput.files[0]);
        const prices = [...sizePrices.querySelectorAll(".size-price-row")].flatMap(row => {
            console.log(row);
            const checkbox = row.querySelector("input[type=checkbox]");
            if (!checkbox.checked) return [];
            const raw = row.querySelector("input[type=number]").value;
            const parsed = Number(raw.replace(",", "."));
            if (!raw || !Number.isFinite(parsed) || parsed < 0) throw new Error("Informe um preço válido para cada tamanho selecionado.");
            return [{ sizeId: checkbox.dataset.sizeId, priceCents: Math.round(parsed * 100) }];
        });
        if (!prices.length) throw new Error("Selecione ao menos um tamanho e informe o preço.");
        const payload = {
            categoryId: document.getElementById("product-category").value,
            name: nameInput.value.trim(),
            description: descriptionInput.value.trim(),
            imageUrl,
            imageFit: imageFitSelect.value,
            active: document.getElementById("status_active").checked,
            prices
        };
        await request(editingProductId ? `${API}/admin/products/${encodeURIComponent(editingProductId)}` : `${API}/admin/products`, {
            method: editingProductId ? "PUT" : "POST",
            body: JSON.stringify(payload)
        });
        dialog.close();
        await loadProductsFromBackend();
    } catch (error) {
        errorMessage.textContent = error.message || "Não foi possível salvar o produto.";
        errorMessage.hidden = false;
    } finally {
        saveButton.disabled = false;
    }
}

function initializeProductPage() {
    if (productPageInitialized) return;
    productPageInitialized = true;
    bindProductActions(document.getElementById("products-list"));
    document.getElementById("add-product-button").addEventListener("click", () => openProductDialog());
    document.getElementById("product-category").addEventListener("change", event => renderSizePrices(event.target.value));
    form.addEventListener("submit", submitProduct);
    dialog.addEventListener("click", event => {
        if (event.target === dialog) dialog.close();
    });
    window.addEventListener("admin-catalog-refresh", () => {
        loadProductsFromBackend().catch(error => console.error("Não foi possível atualizar o catálogo administrativo.", error));
    });
    imageFileInput.addEventListener("change", () => {
        const file = imageFileInput.files[0];
        if (file) {
            if (!file.type.match(/^image\/(jpeg|png|webp)$/) && !/\.(jpe?g|png|webp)$/i.test(file.name)) {
                imageFileInput.value = "";
                errorMessage.textContent = "Selecione uma imagem JPEG, PNG ou WebP.";
                errorMessage.hidden = false;
                return;
            }
            if (file.size > 10 * 1024 * 1024) {
                imageFileInput.value = "";
                errorMessage.textContent = "A imagem deve ter no máximo 10 MB.";
                errorMessage.hidden = false;
                return;
            }
            errorMessage.hidden = true;
            imageFileName.textContent = file.name;
            const localUrl = URL.createObjectURL(file);
            previewImage.dataset.requestedUrl = localUrl;
            previewImage.onerror = null;
            previewImage.onload = () => {
                URL.revokeObjectURL(localUrl);
                previewImage.onload = null;
            };
            previewImage.onerror = () => {
                URL.revokeObjectURL(localUrl);
                previewImage.hidden = true;
                previewLabel.hidden = false;
                errorMessage.textContent = "Não foi possível exibir a prévia deste arquivo.";
                errorMessage.hidden = false;
            };
            previewImage.hidden = false;
            previewImage.style.objectFit = imageFitSelect.value.toLowerCase();
            previewLabel.hidden = true;
            previewImage.src = localUrl;
        } else {
            imageFileName.textContent = "JPEG, PNG ou WebP · até 10 MB";
        }
    });
    imageFitSelect.addEventListener("change", () => {
        previewImage.style.objectFit = imageFitSelect.value.toLowerCase();
    });
    loadProductsFromBackend().catch(error => {
        console.error("Não foi possível carregar o catálogo.", error);
        document.getElementById("products-list").innerHTML = '<tr><td colspan="4">Não foi possível carregar o catálogo.</td></tr>';
    });
}

document.addEventListener("DOMContentLoaded", initializeProductPage);
