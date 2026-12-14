package com.food.restaurant.service;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ForbiddenException;
import com.food.common.exception.ResourceNotFoundException;
import com.food.common.web.CurrentUser;
import com.food.common.web.PageResult;
import com.food.common.web.Roles;
import com.food.restaurant.dto.*;
import com.food.restaurant.entity.MenuItem;
import com.food.restaurant.entity.Restaurant;
import com.food.restaurant.repository.MenuItemRepository;
import com.food.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RestaurantService {

    static final int MAX_QUANTITY_PER_ITEM = 20;

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;

    // ---------- public browsing ----------

    @Transactional(readOnly = true)
    public PageResult<RestaurantResponse> search(String q, String city, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 50), Sort.by("name"));
        return PageResult.from(restaurantRepository.search(blankToEmpty(q), blankToEmpty(city), pageable), RestaurantResponse::from);
    }

    @Transactional(readOnly = true)
    public RestaurantResponse get(Long id) {
        return RestaurantResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<MenuItemResponse> menu(Long restaurantId) {
        find(restaurantId);
        return menuItemRepository.findByRestaurantIdOrderByIdAsc(restaurantId).stream().map(MenuItemResponse::from).toList();
    }

    // ---------- owner / admin management ----------

    @Transactional(readOnly = true)
    public List<RestaurantResponse> mine(CurrentUser user) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        return restaurantRepository.findByOwnerIdOrderByIdDesc(user.id()).stream().map(RestaurantResponse::from).toList();
    }

    @Transactional
    public RestaurantResponse create(CurrentUser user, RestaurantRequest req) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        Restaurant r = new Restaurant();
        r.setOwnerId(user.id());
        apply(r, req);
        return RestaurantResponse.from(restaurantRepository.save(r));
    }

    @Transactional
    public RestaurantResponse update(CurrentUser user, Long id, RestaurantRequest req) {
        Restaurant r = findOwned(user, id);
        apply(r, req);
        return RestaurantResponse.from(r);
    }

    @Transactional
    public RestaurantResponse setOpen(CurrentUser user, Long id, boolean open) {
        Restaurant r = findOwned(user, id);
        r.setOpen(open);
        return RestaurantResponse.from(r);
    }

    @Transactional
    public MenuItemResponse addMenuItem(CurrentUser user, Long restaurantId, MenuItemRequest req) {
        Restaurant r = findOwned(user, restaurantId);
        MenuItem item = new MenuItem();
        item.setRestaurant(r);
        apply(item, req);
        return MenuItemResponse.from(menuItemRepository.save(item));
    }

    @Transactional
    public MenuItemResponse updateMenuItem(CurrentUser user, Long itemId, MenuItemRequest req) {
        MenuItem item = findOwnedItem(user, itemId);
        apply(item, req);
        return MenuItemResponse.from(item);
    }

    @Transactional
    public MenuItemResponse setAvailability(CurrentUser user, Long itemId, boolean available) {
        MenuItem item = findOwnedItem(user, itemId);
        item.setAvailable(available);
        return MenuItemResponse.from(item);
    }

    // ---------- internal: price quote for order-service ----------

    /**
     * Checks that the restaurant is open and every requested item exists, belongs to it and is available,
     * and returns the CURRENT prices. order-service never trusts prices sent by the browser.
     */
    @Transactional(readOnly = true)
    public QuoteResponse quote(Long restaurantId, QuoteRequest req) {
        Restaurant restaurant = find(restaurantId);
        if (!restaurant.isOpen()) {
            throw new ConflictException(restaurant.getName() + " is closed right now");
        }
        if (req == null || req.items() == null || req.items().isEmpty()) {
            throw new BadRequestException("An order needs at least one item");
        }
        Map<Long, Integer> wanted = new LinkedHashMap<>();
        for (QuoteRequest.Line line : req.items()) {
            if (line.menuItemId() == null || line.quantity() < 1 || line.quantity() > MAX_QUANTITY_PER_ITEM) {
                throw new BadRequestException("Quantity must be between 1 and " + MAX_QUANTITY_PER_ITEM);
            }
            wanted.merge(line.menuItemId(), line.quantity(), Integer::sum);
        }
        Map<Long, MenuItem> found = new LinkedHashMap<>();
        menuItemRepository.findByRestaurantIdAndIdIn(restaurantId, wanted.keySet()).forEach(m -> found.put(m.getId(), m));

        List<QuoteResponse.Item> items = wanted.entrySet().stream().map(e -> {
            MenuItem m = found.get(e.getKey());
            if (m == null) {
                throw new ConflictException("Menu item " + e.getKey() + " does not exist in this restaurant");
            }
            if (!m.isAvailable()) {
                throw new ConflictException("'" + m.getName() + "' is not available right now");
            }
            return new QuoteResponse.Item(m.getId(), m.getName(), m.getPrice(), e.getValue());
        }).toList();
        return new QuoteResponse(restaurant.getId(), restaurant.getName(), restaurant.getOwnerId(), items);
    }

    // ---------- helpers ----------

    private Restaurant find(Long id) {
        return restaurantRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Restaurant not found: " + id));
    }

    private Restaurant findOwned(CurrentUser user, Long id) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        Restaurant r = find(id);
        assertOwner(user, r);
        return r;
    }

    private MenuItem findOwnedItem(CurrentUser user, Long itemId) {
        user.requireRole(Roles.RESTAURANT_OWNER, Roles.ADMIN);
        MenuItem item = menuItemRepository.findById(itemId)
                .orElseThrow(() -> new ResourceNotFoundException("Menu item not found: " + itemId));
        assertOwner(user, item.getRestaurant());
        return item;
    }

    private void assertOwner(CurrentUser user, Restaurant r) {
        if (!user.isAdmin() && !r.getOwnerId().equals(user.id())) {
            throw new ForbiddenException("This is not your restaurant");
        }
    }

    private void apply(Restaurant r, RestaurantRequest req) {
        r.setName(req.name());
        r.setDescription(req.description());
        r.setCity(req.city());
        r.setAddress(req.address());
        r.setImageUrl(req.imageUrl() == null || req.imageUrl().isBlank() ? null : req.imageUrl().trim());
    }

    private void apply(MenuItem item, MenuItemRequest req) {
        item.setName(req.name());
        item.setDescription(req.description());
        item.setPrice(req.price());
        if (req.available() != null) item.setAvailable(req.available());
        if (req.veg() != null) item.setVeg(req.veg());
        item.setImageUrl(req.imageUrl() == null || req.imageUrl().isBlank() ? null : req.imageUrl().trim());
    }

    private String blankToEmpty(String s) {
        return (s == null || s.isBlank()) ? "" : s.trim(); // "" = no filter (a null parameter breaks PostgreSQL)
    }
}
