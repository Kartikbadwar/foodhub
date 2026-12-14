import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import api, { errMsg } from '../api';
import { useCart } from '../cart.jsx';
import Message from '../components/Message.jsx';
import OrderTimeline from '../components/OrderTimeline.jsx';

function Countdown({ until }) {
  const [left, setLeft] = useState(() => new Date(until) - Date.now());
  useEffect(() => {
    const t = setInterval(() => setLeft(new Date(until) - Date.now()), 1000);
    return () => clearInterval(t);
  }, [until]);
  if (left <= 0) return <span className="error-text">Payment window over</span>;
  const m = Math.floor(left / 60000), s = Math.floor((left % 60000) / 1000);
  return <span className="muted">Pay within {m}:{String(s).padStart(2, '0')}</span>;
}

export default function Orders() {
  const { cart, replaceCart } = useCart();
  const navigate = useNavigate();
  const [data, setData] = useState(null);
  const [page, setPage] = useState(0);
  const [msg, setMsg] = useState(null);
  const [method, setMethod] = useState('UPI');
  const [decline, setDecline] = useState(false);

  const load = () => api.get('/api/v1/orders', { params: { page, size: 10 } })
    .then((r) => setData(r.data))
    .catch((e) => setMsg({ type: 'error', text: errMsg(e) }));

  // The status of an order changes asynchronously (events travel through Kafka), so refresh every 3 seconds.
  useEffect(() => {
    load();
    const t = setInterval(load, 3000);
    return () => clearInterval(t);
  }, [page]);

  const pay = async (o) => {
    try {
      const r = await api.post('/api/v1/payments', {
        orderId: o.id, method, idempotencyKey: crypto.randomUUID(), simulateFailure: decline,
      });
      setMsg(r.data.status === 'SUCCESS'
        ? { type: 'success', text: `Payment received (${r.data.transactionId}). The order will be confirmed in a moment.` }
        : { type: 'error', text: 'Payment declined. The order will be cancelled automatically.' });
      load();
    } catch (e) {
      const text = errMsg(e);
      setMsg({ type: 'error', text: text.includes('not ready') ? `${text} - wait a second and try again.` : text });
    }
  };

  // "Order again": rebuild the cart from a past order, using today's prices and availability
  const reorder = async (o) => {
    if (cart.items.length > 0 && !window.confirm('Replace the items currently in your cart?')) return;
    try {
      const [{ data: r }, { data: menu }] = await Promise.all([
        api.get(`/api/v1/restaurants/${o.restaurantId}`),
        api.get(`/api/v1/restaurants/${o.restaurantId}/menu`),
      ]);
      if (!r.open) { setMsg({ type: 'error', text: `${r.name} is closed right now` }); return; }
      const byId = new Map(menu.map((m) => [m.id, m]));
      const items = o.items
        .filter((i) => byId.get(i.menuItemId)?.available)
        .map((i) => { const m = byId.get(i.menuItemId); return { menuItemId: m.id, name: m.name, price: m.price, quantity: i.quantity }; });
      if (items.length === 0) { setMsg({ type: 'error', text: 'None of the items from this order are available right now' }); return; }
      replaceCart(r, items);
      navigate('/cart');
    } catch (e) { setMsg({ type: 'error', text: errMsg(e) }); }
  };

  const cancel = async (o) => {
    try {
      await api.post(`/api/v1/orders/${o.id}/cancel`);
      setMsg({ type: 'success', text: `Order #${o.id} cancelled${o.status === 'CONFIRMED' ? ' - your refund is on its way' : ''}` });
      load();
    } catch (e) { setMsg({ type: 'error', text: errMsg(e) }); }
  };

  return (
    <>
      <h2>My orders</h2>
      <Message msg={msg} />
      <div className="card row">
        <label>Payment method
          <select value={method} onChange={(e) => setMethod(e.target.value)}>
            <option>UPI</option><option>CARD</option><option>NETBANKING</option>
          </select>
        </label>
        <label><input type="checkbox" checked={decline} onChange={(e) => setDecline(e.target.checked)} /> Simulate a declined payment (demo of the Saga compensation)</label>
      </div>

      {data?.content.length === 0 && <p className="muted">No orders yet.</p>}
      {data?.content.map((o) => (
        <div className="card" key={o.id}>
          <div className="row between">
            <strong>Order #{o.id} · {o.restaurantName}</strong>
            <span className={`status ${o.status}`}>{o.status.replaceAll('_', ' ')}</span>
          </div>
          <p className="muted">{new Date(o.createdAt).toLocaleString()} · deliver to {o.deliveryAddress}</p>
          <OrderTimeline order={o} />
          <ul>
            {o.items.map((i) => <li key={i.menuItemId}>{i.name} x {i.quantity} @ ₹{Number(i.unitPrice).toFixed(2)}</li>)}
          </ul>
          <div className="row between">
            <strong>Total ₹{Number(o.totalAmount).toFixed(2)}</strong>
            <div className="row">
              {o.status === 'PENDING_PAYMENT' && (
                <>
                  <Countdown until={o.paymentDeadline} />
                  <button className="btn small" onClick={() => pay(o)}>Pay now</button>
                  <button className="btn small danger" onClick={() => cancel(o)}>Cancel</button>
                </>
              )}
              {o.status === 'CONFIRMED' && <button className="btn small danger" onClick={() => cancel(o)}>Cancel and refund</button>}
              {o.status !== 'PENDING_PAYMENT' && <button className="btn small secondary" onClick={() => reorder(o)}>Order again</button>}
            </div>
          </div>
        </div>
      ))}

      {data && data.totalPages > 1 && (
        <div className="pager">
          <button className="btn secondary small" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
          <span>Page {data.page + 1} of {data.totalPages}</span>
          <button className="btn secondary small" disabled={page + 1 >= data.totalPages} onClick={() => setPage(page + 1)}>Next</button>
        </div>
      )}
    </>
  );
}
