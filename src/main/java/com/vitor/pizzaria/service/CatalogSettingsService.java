package com.vitor.pizzaria.service;

import com.vitor.pizzaria.model.entity.Category;
import com.vitor.pizzaria.model.entity.Size;
import com.vitor.pizzaria.repository.CategoryRepository;
import com.vitor.pizzaria.repository.SizeRepository;
import com.vitor.pizzaria.service.tenants.TenantContext;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class CatalogSettingsService {

    private final CategoryRepository categoryRepository;
    private final SizeRepository sizeRepository;
    private final TenantContext tenantContext;

    public CatalogSettingsService(CategoryRepository categoryRepository, SizeRepository sizeRepository, TenantContext tenantContext) {
        this.categoryRepository = categoryRepository;
        this.sizeRepository = sizeRepository;
        this.tenantContext = tenantContext;
    }

    @Transactional(readOnly = true)
    public SettingsResponse getSettings() {
        UUID tenantId = requireTenant();
        List<CategorySetting> categories = categoryRepository.getCategoriesByRestaurantIdAndDeletedAtIsNull(tenantId).stream()
                .sorted(Comparator.comparing(Category::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Category::getName, String.CASE_INSENSITIVE_ORDER))
                .map(category -> new CategorySetting(
                        category.getId(), category.getName(), Boolean.TRUE.equals(category.getActive()), category.getSortOrder(),
                        sizeRepository.getSizesByRestaurantIdAndCategoryIdAndDeletedAtIsNull(tenantId, category.getId()).stream()
                                .sorted(Comparator.comparing(Size::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
                                        .thenComparing(Size::getName, String.CASE_INSENSITIVE_ORDER))
                                .map(size -> new SizeSetting(size.getId(), size.getName(), size.getImageUrl(), size.getImageFit() == null ? "COVER" : size.getImageFit().name(), size.getMaxFlavors(), size.getSortOrder(), Boolean.TRUE.equals(size.getActive())))
                                .toList()))
                .toList();
        return new SettingsResponse(categories);
    }

    @Transactional
    public CategorySetting createCategory(CategoryRequest request) {
        UUID tenantId = requireTenant();
        String name = validateName(request == null ? null : request.name());
        List<Category> categories = categoryRepository.getCategoriesByRestaurantIdAndDeletedAtIsNull(tenantId);
        Category existing = categories.stream().filter(category -> category.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (existing != null) {
            if (Boolean.TRUE.equals(existing.getActive())) throw duplicateName();
            existing.setActive(true);
            existing.setUpdatedAt(OffsetDateTime.now());
            return categorySetting(categoryRepository.save(existing));
        }

        OffsetDateTime now = OffsetDateTime.now();
        Category category = new Category();
        category.setRestaurantId(tenantId);
        category.setName(name);
        category.setDescription("");
        category.setActive(true);
        category.setSortOrder(categories.stream().map(Category::getSortOrder).filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(-1) + 1);
        category.setCreatedAt(now);
        category.setUpdatedAt(now);
        return categorySetting(categoryRepository.save(category));
    }

    @Transactional
    public CategorySetting updateCategory(UUID categoryId, CategoryUpdateRequest request) {
        UUID tenantId = requireTenant();
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(categoryId, tenantId);
        if (category == null || category.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (request == null) throw badRequest("Informe os dados da categoria.");
        String name = validateName(request.name());
        boolean duplicate = categoryRepository.getCategoriesByRestaurantIdAndDeletedAtIsNull(tenantId).stream()
                .anyMatch(existing -> !existing.getId().equals(categoryId) && existing.getName().equalsIgnoreCase(name));
        if (duplicate) throw duplicateName();
        if (request.sortOrder() == null) throw badRequest("Informe a ordem da categoria.");
        category.setName(name);
        category.setSortOrder(request.sortOrder());
        if (request.active() == null) throw badRequest("Informe o status da categoria.");
        category.setActive(request.active());
        category.setUpdatedAt(OffsetDateTime.now());
        return categorySetting(categoryRepository.save(category));
    }

    @Transactional
    public SizeSetting createSize(SizeRequest request) {
        UUID tenantId = requireTenant();
        if (request == null || request.categoryId() == null) throw badRequest("Selecione uma categoria.");
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(request.categoryId(), tenantId);
        if (category == null || !Boolean.TRUE.equals(category.getActive())) throw badRequest("Categoria inválida ou desativada.");
        String name = validateName(request.name());
        List<Size> sizes = sizeRepository.getSizesByRestaurantIdAndCategoryIdAndDeletedAtIsNull(tenantId, category.getId());
        Size existing = sizes.stream().filter(size -> size.getName().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (existing != null) {
            if (Boolean.TRUE.equals(existing.getActive())) throw duplicateName();
            existing.setActive(true);
            if (request.maxFlavors() != null) existing.setMaxFlavors(validatePositive(request.maxFlavors(), "O máximo de sabores deve ser maior que zero."));
            if (request.sortOrder() != null) existing.setSortOrder(request.sortOrder());
            existing.setUpdatedAt(OffsetDateTime.now());
            return sizeSetting(sizeRepository.save(existing));
        }

        OffsetDateTime now = OffsetDateTime.now();
        Size size = new Size();
        size.setId(UUID.randomUUID());
        size.setRestaurant(tenantId);
        size.setCategory(category.getId());
        size.setName(name);
        size.setActive(true);
        size.setMaxFlavors(request.maxFlavors() == null ? 1 : validatePositive(request.maxFlavors(), "O máximo de sabores deve ser maior que zero."));
        size.setSortOrder(request.sortOrder() == null ? sizes.stream().map(Size::getSortOrder).filter(java.util.Objects::nonNull).max(Integer::compareTo).orElse(-1) + 1 : request.sortOrder());
        size.setCreatedAt(now);
        size.setUpdatedAt(now);
        size.setImageFit(com.vitor.pizzaria.enums.ImageFitType.COVER.name());
        return sizeSetting(sizeRepository.save(size));
    }

    @Transactional
    public void deactivateCategory(UUID categoryId) {
        UUID tenantId = requireTenant();
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(categoryId, tenantId);
        if (category == null || category.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        OffsetDateTime now = OffsetDateTime.now();
        category.setActive(false);
        category.setUpdatedAt(now);
        categoryRepository.save(category);
    }

    @Transactional
    public void deactivateSize(UUID sizeId) {
        UUID tenantId = requireTenant();
        Size size = sizeRepository.findById(sizeId)
                .filter(existing -> tenantId.equals(existing.getRestaurantId()) && existing.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        OffsetDateTime now = OffsetDateTime.now();
        size.setActive(false);
        size.setUpdatedAt(now);
        sizeRepository.save(size);
        boolean hasActiveSizes = sizeRepository.getSizesByRestaurantIdAndCategoryIdAndActiveTrueAndDeletedAtIsNull(tenantId, size.getCategoryId()).stream()
                .anyMatch(existing -> Boolean.TRUE.equals(existing.getActive()));
        if (!hasActiveSizes) {
            Category category = categoryRepository.getCategoryByIdAndRestaurantId(size.getCategoryId(), tenantId);
            if (category != null && category.getDeletedAt() == null && Boolean.TRUE.equals(category.getActive())) {
                category.setActive(false);
                category.setUpdatedAt(OffsetDateTime.now());
                categoryRepository.save(category);
            }
        }
    }

    @Transactional
    public void deleteCategory(UUID categoryId) {
        UUID tenantId = requireTenant();
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(categoryId, tenantId);
        if (category == null || category.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        OffsetDateTime now = OffsetDateTime.now();
        category.setDeletedAt(now);
        category.setActive(false);
        category.setUpdatedAt(now);
        categoryRepository.save(category);
    }

    @Transactional
    public void deleteSize(UUID sizeId) {
        UUID tenantId = requireTenant();
        Size size = sizeRepository.findById(sizeId)
                .filter(existing -> tenantId.equals(existing.getRestaurantId()) && existing.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        OffsetDateTime now = OffsetDateTime.now();
        size.setDeletedAt(now);
        size.setActive(false);
        size.setUpdatedAt(now);
        sizeRepository.save(size);
    }

    @Transactional
    public CategorySetting reactivateCategory(UUID categoryId) {
        UUID tenantId = requireTenant();
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(categoryId, tenantId);
        if (category == null || category.getDeletedAt() != null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        category.setActive(true);
        category.setUpdatedAt(OffsetDateTime.now());
        return categorySetting(categoryRepository.save(category));
    }

    @Transactional
    public SizeSetting reactivateSize(UUID sizeId) {
        UUID tenantId = requireTenant();
        Size size = sizeRepository.findById(sizeId)
                .filter(existing -> tenantId.equals(existing.getRestaurantId()) && existing.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        size.setActive(true);
        size.setUpdatedAt(OffsetDateTime.now());
        sizeRepository.save(size);
        Category category = categoryRepository.getCategoryByIdAndRestaurantId(size.getCategoryId(), tenantId);
        if (category == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!Boolean.TRUE.equals(category.getActive())) {
            category.setActive(true);
            category.setUpdatedAt(OffsetDateTime.now());
            categoryRepository.save(category);
        }
        return sizeSetting(size);
    }

    @Transactional
    public SizeSetting updateSize(UUID sizeId, SizeUpdateRequest request) {
        UUID tenantId = requireTenant();
        Size size = sizeRepository.findById(sizeId)
                .filter(existing -> tenantId.equals(existing.getRestaurantId()) && existing.getDeletedAt() == null)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        if (request == null) throw badRequest("Informe os dados do tamanho.");
        String name = validateName(request.name());
        List<Size> sizes = sizeRepository.getSizesByRestaurantIdAndCategoryIdAndDeletedAtIsNull(tenantId, size.getCategoryId());
        boolean duplicate = sizes.stream().anyMatch(existing -> !existing.getId().equals(sizeId) && existing.getName().equalsIgnoreCase(name));
        if (duplicate) throw duplicateName();
        size.setName(name);
        size.setMaxFlavors(validatePositive(request.maxFlavors(), "O máximo de sabores deve ser maior que zero."));
        if (request.sortOrder() == null) throw badRequest("Informe a ordem do tamanho.");
        size.setSortOrder(request.sortOrder());
        if (request.imageFit() != null) {
            try { size.setImageFit(request.imageFit()); }
            catch (IllegalArgumentException exception) { throw badRequest("Escolha um ajuste de imagem válido."); }
        }
        size.setUpdatedAt(OffsetDateTime.now());
        return sizeSetting(sizeRepository.save(size));
    }

    private CategorySetting categorySetting(Category category) {
        return new CategorySetting(category.getId(), category.getName(), Boolean.TRUE.equals(category.getActive()), category.getSortOrder(), List.of());
    }

    private SizeSetting sizeSetting(Size size) {
        return new SizeSetting(size.getId(), size.getName(), size.getImageUrl(), size.getImageFit() == null ? "COVER" : size.getImageFit().name(), size.getMaxFlavors(), size.getSortOrder(), Boolean.TRUE.equals(size.getActive()));
    }

    private UUID requireTenant() {
        UUID tenantId = tenantContext.getTenantId();
        if (tenantId == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return tenantId;
    }

    private String validateName(String value) {
        if (value == null || value.isBlank() || value.trim().length() > 50) throw badRequest("Informe um nome de até 50 caracteres.");
        return value.trim();
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private ResponseStatusException duplicateName() {
        return badRequest("Já existe um item ativo com esse nome.");
    }

    private int validatePositive(Integer value, String message) {
        if (value == null || value < 1) throw badRequest(message);
        return value;
    }

    public record SettingsResponse(List<CategorySetting> categories) {}
    public record CategorySetting(UUID id, String name, boolean active, Integer sortOrder, List<SizeSetting> sizes) {}
    public record SizeSetting(UUID id, String name, String imageUrl, String imageFit, Integer maxFlavors, Integer sortOrder, boolean active) {}
    public record CategoryRequest(String name) {}
    public record CategoryUpdateRequest(String name, Integer sortOrder, Boolean active) {}
    public record SizeRequest(UUID categoryId, String name, Integer maxFlavors, Integer sortOrder) {}
    public record SizeUpdateRequest(String name, Integer maxFlavors, Integer sortOrder, String imageFit) {}

    @Transactional
    public SizeSetting updateSizeImage(UUID sizeId, String imageUrl) {
        UUID tenantId = requireTenant();
        Size size = sizeRepository.findById(sizeId)
                .filter(existing -> tenantId.equals(existing.getRestaurantId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        size.setImageUrl(imageUrl);
        size.setUpdatedAt(OffsetDateTime.now());
        return sizeSetting(sizeRepository.save(size));
    }
}
