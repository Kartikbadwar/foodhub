package com.food.restaurant.service;

import com.food.restaurant.entity.MenuItem;
import com.food.restaurant.entity.Restaurant;
import com.food.restaurant.repository.MenuItemRepository;
import com.food.restaurant.repository.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Optional demo data. The restaurants belong to user id 2, which auth-service creates as owner@food.com
 * right after the admin (on a fresh database) when demo data is on.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DemoDataSeeder implements CommandLineRunner {

    private final RestaurantRepository restaurantRepository;
    private final MenuItemRepository menuItemRepository;

    @Value("${app.seed.demo-data:false}") private boolean demoData;

    @Override
    public void run(String... args) {
        if (!demoData || restaurantRepository.count() > 0) return;
        seed("Spice Garden", "North Indian favourites, cooked fresh.", "Pune", "12 MG Road, Pune",
                new String[][]{{"Paneer Butter Masala", "280"}, {"Dal Makhani", "220"}, {"Butter Naan", "45"}, {"Jeera Rice", "140"}, {"Gulab Jamun", "90"}});
        seed("Pizza Corner", "Wood-fired pizzas and pastas.", "Mumbai", "5 Hill Road, Bandra, Mumbai",
                new String[][]{{"Margherita Pizza", "299"}, {"Farmhouse Pizza", "399"}, {"Penne Arrabbiata", "260"}, {"Garlic Bread", "129"}});
        seed("Dosa Delight", "South Indian breakfast all day.", "Nashik", "3 College Road, Nashik",
                new String[][]{{"Masala Dosa", "120"}, {"Idli Sambar", "80"}, {"Medu Vada", "70"}, {"Filter Coffee", "40"}});
        seed("Biryani House", "Hyderabadi biryani and kebabs.", "Pune", "21 FC Road, Pune",
                new String[][]{{"Chicken Biryani", "320", "N"}, {"Veg Biryani", "240"}, {"Mutton Curry", "380", "N"}, {"Raita", "50"}});
        log.info("Seeded demo restaurants and menus");
    }

    private void seed(String name, String description, String city, String address, String[][] items) {
        Restaurant r = new Restaurant();
        r.setOwnerId(2L);
        r.setName(name);
        r.setDescription(description);
        r.setCity(city);
        r.setAddress(address);
        r.setImageUrl(photo(name));
        restaurantRepository.save(r);
        for (String[] i : items) {
            MenuItem m = new MenuItem();
            m.setRestaurant(r);
            m.setName(i[0]);
            m.setPrice(new BigDecimal(i[1]));
            m.setImageUrl(photo(i[0]));
            m.setVeg(!(i.length > 2 && "N".equals(i[2]))); // third value "N" = non-veg
            menuItemRepository.save(m);
        }
    }

    /** "Paneer Butter Masala" -> /images/paneer-butter-masala.jpg (file lives in frontend/public/images). */
    private static String photo(String name) {
        return "/images/" + name.toLowerCase().replaceAll("[^a-z0-9]+", "-") + ".jpg";
    }
}
