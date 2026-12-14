import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import api, { errMsg } from '../api';
import { useCart } from '../cart.jsx';
import Message from '../components/Message.jsx';

export default function Cart() {
  const { cart, setQuantity, clear, total } = useCart();
  const navigate = useNavigate();
  const [address, setAddress] = useState(() => { try { return localStorage.getItem('lastAddress') || ''; } catch { return ''; } });
  const [msg, setMsg] = useState(null);
  const [busy, setBusy] = useState(false);

  const placeOrder = async () => {
    setBusy(true);
    try {
      // only ids and quantities are sent: the server looks up the real prices itself
      await api.post('/api/v1/orders', {
        restaurantId: cart.restaurant.id,
        items: cart.items.map((i) => ({ menuItemId: i.menuItemId, quantity: i.quantity })),
        deliveryAddress: address,
      });
      try { localStorage.setItem('lastAddress', address); } catch { /* ignore */ }
      clear();
      navigate('/orders');
    } catch (e) {
      setMsg({ type: 'error', text: errMsg(e) });
    } finally {
      setBusy(false);
    }
  };

  if (cart.items.length === 0) {
    return <div className="card"><h2>Your cart is empty</h2><Link to="/">Browse restaurants</Link></div>;
  }

  return (
    <div className="card">
      <h2>Your cart · {cart.restaurant.name}</h2>
      <Message msg={msg} />
      <table>
        <thead><tr><th>Item</th><th>Price</th><th>Quantity</th><th>Subtotal</th></tr></thead>
        <tbody>
          {cart.items.map((i) => (
            <tr key={i.menuItemId}>
              <td>{i.name}</td>
              <td>₹{Number(i.price).toFixed(2)}</td>
              <td>
                <button className="btn small secondary" onClick={() => setQuantity(i.menuItemId, i.quantity - 1)}>-</button>
                <span className="qty">{i.quantity}</span>
                <button className="btn small secondary" onClick={() => setQuantity(i.menuItemId, i.quantity + 1)}>+</button>
              </td>
              <td>₹{(Number(i.price) * i.quantity).toFixed(2)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <h3 className="total">Total: ₹{total.toFixed(2)}</h3>
      <textarea placeholder="Delivery address" required value={address} onChange={(e) => setAddress(e.target.value)} />
      <div className="row" style={{ marginTop: 12 }}>
        <button className="btn" disabled={busy || address.trim().length < 5} onClick={placeOrder}>{busy ? 'Placing order...' : 'Place order'}</button>
        <button className="btn secondary" onClick={clear}>Clear cart</button>
      </div>
      <p className="muted">After placing the order you have 5 minutes to pay, otherwise it is cancelled automatically.</p>
    </div>
  );
}
