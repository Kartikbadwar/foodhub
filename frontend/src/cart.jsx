import { createContext, useContext, useEffect, useState } from 'react';

const CartContext = createContext(null);
export const useCart = () => useContext(CartContext);

function load() {
  try { return JSON.parse(localStorage.getItem('cart')) || { restaurant: null, items: [] }; } catch { return { restaurant: null, items: [] }; }
}

/** The cart lives in the browser (localStorage) until checkout. An order can only contain one restaurant. */
export function CartProvider({ children }) {
  const [cart, setCart] = useState(load);
  useEffect(() => { try { localStorage.setItem('cart', JSON.stringify(cart)); } catch { /* ignore */ } }, [cart]);

  const add = (restaurant, item) => {
    if (cart.restaurant && cart.restaurant.id !== restaurant.id && cart.items.length > 0) {
      if (!window.confirm(`Your cart has items from ${cart.restaurant.name}. Start a new cart from ${restaurant.name}?`)) return;
      setCart({ restaurant: { id: restaurant.id, name: restaurant.name }, items: [{ menuItemId: item.id, name: item.name, price: item.price, quantity: 1 }] });
      return;
    }
    const existing = cart.items.find((i) => i.menuItemId === item.id);
    const items = existing
      ? cart.items.map((i) => (i.menuItemId === item.id ? { ...i, quantity: Math.min(i.quantity + 1, 20) } : i))
      : [...cart.items, { menuItemId: item.id, name: item.name, price: item.price, quantity: 1 }];
    setCart({ restaurant: { id: restaurant.id, name: restaurant.name }, items });
  };
  const setQuantity = (menuItemId, quantity) => {
    const items = cart.items.filter((i) => i.menuItemId !== menuItemId || quantity > 0)
      .map((i) => (i.menuItemId === menuItemId ? { ...i, quantity: Math.min(quantity, 20) } : i));
    setCart({ restaurant: items.length ? cart.restaurant : null, items });
  };
  const replaceCart = (restaurant, items) => setCart({ restaurant: { id: restaurant.id, name: restaurant.name }, items });
  const clear = () => setCart({ restaurant: null, items: [] });
  const count = cart.items.reduce((n, i) => n + i.quantity, 0);
  const total = cart.items.reduce((sum, i) => sum + Number(i.price) * i.quantity, 0);

  return <CartContext.Provider value={{ cart, add, setQuantity, replaceCart, clear, count, total }}>{children}</CartContext.Provider>;
}
