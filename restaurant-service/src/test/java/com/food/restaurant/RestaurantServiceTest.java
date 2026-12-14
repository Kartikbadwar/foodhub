package com.food.restaurant;

import com.food.common.api.QuoteRequest;
import com.food.common.api.QuoteResponse;
import com.food.common.exception.BadRequestException;
import com.food.common.exception.ConflictException;
import com.food.common.exception.ForbiddenException;
import com.food.common.web.CurrentUser;
import com.food.restaurant.dto.RestaurantRequest;
import com.food.restaurant.entity.MenuItem;
import com.food.restaurant.entity.Restaurant;
import com.food.restaurant.repository.MenuItemRepository;
import com.food.restaurant.repository.RestaurantRepository;
import com.food.restaurant.service.RestaurantService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

class RestaurantServiceTest {

    private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
    private final MenuItemRepository menu = mock(MenuItemRepository.class);
    private final RestaurantService service = new RestaurantService(restaurants, menu);

    private Restaurant restaurant;
    private final CurrentUser owner = new CurrentUser(9L, "o@x.com", "RESTAURANT_OWNER");

    @BeforeEach
    void setUp() {
        restaurant = new Restaurant();
        restaurant.setId(1L);
        restaurant.setOwnerId(9L);
        restaurant.setName("Spice Garden");
        restaurant.setCity("Pune");
        restaurant.setAddress("MG Road");
        when(restaurants.findById(1L)).thenReturn(Optional.of(restaurant));
    }

    private MenuItem item(long id, String name, String price, boolean available) {
        MenuItem m = new MenuItem();
        m.setId(id);
        m.setRestaurant(restaurant);
        m.setName(name);
        m.setPrice(new BigDecimal(price));
        m.setAvailable(available);
        return m;
    }

    private QuoteRequest request(QuoteRequest.Line... lines) {
        return new QuoteRequest(List.of(lines));
    }

    @Test
    void quoteReturnsCurrentPricesAndMergesDuplicateLines() {
        when(menu.findByRestaurantIdAndIdIn(eq(1L), anyCollection()))
                .thenReturn(List.of(item(10, "Naan", "45.00", true), item(11, "Dal", "220.00", true)));

        QuoteResponse quote = service.quote(1L, request(
                new QuoteRequest.Line(10L, 1), new QuoteRequest.Line(11L, 2), new QuoteRequest.Line(10L, 2)));

        assertEquals("Spice Garden", quote.restaurantName());
        assertEquals(9L, quote.ownerId());
        assertEquals(2, quote.items().size());
        assertEquals(3, quote.items().get(0).quantity()); // 1 + 2 naan
        assertEquals(0, new BigDecimal("45.00").compareTo(quote.items().get(0).unitPrice()));
    }

    @Test
    void itemFromAnotherRestaurantIsRejected() {
        when(menu.findByRestaurantIdAndIdIn(eq(1L), anyCollection())).thenReturn(List.of()); // not in this restaurant
        assertThrows(ConflictException.class, () -> service.quote(1L, request(new QuoteRequest.Line(99L, 1))));
    }

    @Test
    void badQuantitiesAndEmptyOrdersAreRejected() {
        assertThrows(BadRequestException.class, () -> service.quote(1L, request(new QuoteRequest.Line(10L, 0))));
        assertThrows(BadRequestException.class, () -> service.quote(1L, request(new QuoteRequest.Line(10L, 21))));
        assertThrows(BadRequestException.class, () -> service.quote(1L, new QuoteRequest(List.of())));
    }

    @Test
    void anAdminCanEditAnyRestaurant() {
        RestaurantRequest req = new RestaurantRequest("Renamed", "d", "Pune", "Street 1", null);
        assertEquals("Renamed", service.update(new CurrentUser(1L, "a@x.com", "ADMIN"), 1L, req).name());
    }

}
