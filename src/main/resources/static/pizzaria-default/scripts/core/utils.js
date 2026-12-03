export function getSlug() {
    return window.location.pathname.split('/').filter(Boolean)[0] || "pizzaria-default";
}

export function formatPrice(priceCents) {
    return (priceCents / 100).toLocaleString("pt-BR", {
        style: "currency",
        currency: "BRL"
    });
}

let imageStoragePromise = null;

function normalizeStorageUrl(storageUrl) {
    const normalizedUrl = storageUrl.trim().replace(/\\+$/, "").replace(/\/+$/, "");
    const slugPrefix = `${getSlug()}/`;
    const slugSuffix = `/${getSlug()}`;

    if (normalizedUrl === getSlug()) return "";
    if (normalizedUrl.endsWith(slugSuffix)) return normalizedUrl.slice(0, -slugSuffix.length);
    if (!/^https?:\/\//i.test(normalizedUrl) && normalizedUrl.startsWith(slugPrefix)) {
        return normalizedUrl.slice(0, -slugPrefix.length);
    }
    return normalizedUrl;
}

function joinImageUrl(storageUrl, imageUrl = "") {
    const cleanImagePath = String(imageUrl || "").replace(/^\/+/, "");
    const tenantPath = `${getSlug()}/`;
    const path = cleanImagePath.startsWith(tenantPath) ? cleanImagePath : `${tenantPath}${cleanImagePath}`;
    const baseUrl = normalizeStorageUrl(storageUrl);
    const encodedPath = path.split("/").map(encodeURIComponent).join("/");
    return baseUrl ? `${baseUrl}/${encodedPath}` : encodedPath;
}

async function fetchImageStorage() {
    const response = await fetch(`/${getSlug()}/api/images/getImageStorage`, {
        headers: {
            Accept: "application/json, text/plain"
        }
    });

    if (!response.ok) {
        throw new Error(
            `Failed to load image storage: ${response.status} ${response.statusText}`
        );
    }

    return (await response.text()).trim().replace(/^"|"$/g, "");
}

export async function getImageStorage(imageUrl = "") {
    if (!imageStoragePromise) {
        imageStoragePromise = fetchImageStorage();
    }

    return joinImageUrl(await imageStoragePromise, imageUrl);
}

export async function getStoredImageUrl(imageUrl) {
    if (!imageUrl) {
        return "";
    }

    const normalizedImageUrl = String(imageUrl).trim();

    if (/^https?:\/\//i.test(normalizedImageUrl)) {
        return normalizedImageUrl;
    }

    if (/^(data:|blob:)/i.test(normalizedImageUrl)) {
        return normalizedImageUrl;
    }

    const path = normalizedImageUrl.replace(/^\/+/, "");
    if (path.startsWith(`${getSlug()}/api/images/`)) {
        return `/${path}`;
    }
    if (path.startsWith("api/images/")) {
        return `/${getSlug()}/${path}`;
    }

    return getImageStorage(path);
}

async function getImageCandidates(imageUrl) {
    const requestedUrl = String(imageUrl || "").trim();
    if (!requestedUrl) return [];

    if (/^(data:|blob:)/i.test(requestedUrl)) return [requestedUrl];

    if (/^https?:\/\//i.test(requestedUrl)) {
        const candidates = [];
        try {
            const parsedUrl = new URL(requestedUrl);
            const storageUrl = await getImageStorage();
            const storageHost = new URL(storageUrl, window.location.origin).host;
            const isStorageUrl = parsedUrl.host === storageHost;

            if (isStorageUrl) {
                const pathParts = parsedUrl.pathname.split("/").filter(Boolean);
                const tenantIndex = pathParts.indexOf(getSlug());
                const storagePath = tenantIndex >= 0
                    ? pathParts.slice(tenantIndex + 1).join("/")
                    : pathParts.slice(-2).join("/");
                if (storagePath) candidates.push(await getImageStorage(storagePath));
            } else {
                const path = parsedUrl.pathname.split("/").filter(Boolean).join("/");
                if (path) candidates.push(await getImageStorage(path));
            }
        } catch (error) {
            console.warn("Não foi possível gerar a URL da imagem no storage.", error);
        }
        candidates.push(requestedUrl);
        return candidates;
    }

    return [await getStoredImageUrl(requestedUrl)];
}

export function createStoredImage(imageUrl, alt = "", imageFit = null) {
    const image = document.createElement("img");
    const fallbackUrls = [];
    let fallbackIndex = 0;
    let imageResolved = false;
    let fallbackStarted = false;

    image.alt = alt;
    if (imageFit) image.style.objectFit = imageFit.toLowerCase();

    image.addEventListener("error", () => {
        if (!imageResolved || fallbackStarted) return;
        fallbackStarted = true;
        while (fallbackIndex < fallbackUrls.length && fallbackUrls[fallbackIndex] === image.src) fallbackIndex += 1;
        if (fallbackIndex < fallbackUrls.length) image.src = fallbackUrls[fallbackIndex++];
    });

    Promise.all([
        getImageCandidates(imageUrl),
        getImageStorage("default.webp")
    ]).then(([imageCandidates, defaultImageUrl]) => {
        fallbackUrls.push(...[...imageCandidates, defaultImageUrl].filter((url, index, urls) =>
            url && urls.indexOf(url) === index
        ));
        imageResolved = true;
        if (fallbackUrls.length) image.src = fallbackUrls[fallbackIndex++];
    }).catch(error => {
        console.warn("Não foi possível resolver a URL da imagem.", error);
        imageResolved = true;
        getImageCandidates(imageUrl).then(candidates => {
            fallbackUrls.push(...candidates);
            image.src = fallbackUrls[fallbackIndex++];
        }).catch(() => image.removeAttribute("src"));
    });

    return image;
}
