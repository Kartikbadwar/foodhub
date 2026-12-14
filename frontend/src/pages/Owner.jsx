import { useEffect, useState } from 'react';
import api, { errMsg } from '../api';
import Message from '../components/Message.jsx';

const NEXT = { CONFIRMED: 'PREPARING', PREPARING: 'OUT_FOR_DELIVERY', OUT_FOR_DELIVERY: 'DELIVERED' };
const blankRestaurant = { name: '', description: '', city: '', address: '', imageUrl: '' };

export default function Owner() {
  const [restaurants, setRestaurants] = useState([]);
  const [menus, setMenus] = useState({});
  const [orders, setOrders] = useState([]);
  const [form, setForm] = useState(blankRestaurant);
  const [editingId, setEditingId] = useState(null);
  const [itemForms, setItemForms] = useState({});
  const [msg, setMsg] = useState(null);
  const ok = (text) => setMsg({ type: 'success', text });
  const fail = (e) => setMsg({ type: 'error', text: errMsg(e) });

  const loadMenu = (id) => api.get(`/api/v1/restaurants/${id}/menu`).then((r) => setMenus((m) => ({ ...m, [id]: r.data })));
  const loadRestaurants = () => api.get('/api/v1/owner/restaurants').then((r) => { setRestaurants(r.data); r.data.forEach((x) => loadMenu(x.id)); }).catch(fail);
  const loadOrders = () => api.get('/api/v1/owner/orders', { params: { size: 20 } }).then((r) => setOrders(r.data.content)).catch(() => {});

  useEffect(() => {
    loadRestaurants();
    loadOrders();
    const t = setInterval(loadOrders, 4000); // new paid orders show up by themselves
    return () => clearInterval(t);
  }, []);

  const saveRestaurant = async (e) => {
    e.preventDefault();
    try {
      if (editingId) {
        await api.put(`/api/v1/owner/restaurants/${editingId}`, form);
        ok('Restaurant updated');
      } else {
        await api.post('/api/v1/owner/restaurants', form);
        ok('Restaurant created');
      }
      setForm(blankRestaurant); setEditingId(null); loadRestaurants();
    } catch (err) { fail(err); }
  };
  const editRestaurant = (r) => {
    setEditingId(r.id);
    setForm({ name: r.name, description: r.description || '', city: r.city, address: r.address, imageUrl: r.imageUrl || '' });
    window.scrollTo({ top: 0, behavior: 'smooth' });
  };
  const cancelEdit = () => { setEditingId(null); setForm(blankRestaurant); };
  const editItem = async (r, item) => {
    const name = window.prompt('Item name', item.name);
    if (name === null) return;
    const price = window.prompt('Price (₹)', item.price);
    if (price === null) return;
    const description = window.prompt('Description (optional)', item.description || '');
    if (description === null) return;
    try {
      await api.put(`/api/v1/owner/menu/${item.id}`, { name, description, price: Number(price), available: item.available, veg: item.veg });
      loadMenu(r.id);
    } catch (err) { fail(err); }
  };
  const toggleOpen = async (r) => {
    try { await api.patch(`/api/v1/owner/restaurants/${r.id}/open`, null, { params: { value: !r.open } }); loadRestaurants(); } catch (err) { fail(err); }
  };
  const addItem = async (e, r) => {
    e.preventDefault();
    const f = itemForms[r.id] || {};
    try {
      await api.post(`/api/v1/owner/restaurants/${r.id}/menu`, { name: f.name, price: Number(f.price), veg: f.veg !== false });
      setItemForms({ ...itemForms, [r.id]: { name: '', price: '' } });
      loadMenu(r.id);
    } catch (err) { fail(err); }
  };
  const toggleAvailable = async (r, item) => {
    try { await api.patch(`/api/v1/owner/menu/${item.id}/availability`, null, { params: { value: !item.available } }); loadMenu(r.id); } catch (err) { fail(err); }
  };
  const advance = async (o) => {
    try { await api.patch(`/api/v1/owner/orders/${o.id}/status`, null, { params: { status: NEXT[o.status] } }); loadOrders(); } catch (err) { fail(err); }
  };

  return (
    <>
      <h2>Restaurant dashboard</h2>
      <Message msg={msg} />

      <div className="card">
        <h3>Incoming orders</h3>
        <p className="muted">Orders appear here once the customer has paid (the order service confirms them after the payment event).</p>
        {orders.length === 0 && <p className="muted">No orders yet.</p>}
        <table>
          <thead><tr><th>#</th><th>Restaurant</th><th>Items</th><th>Total</th><th>Status</th><th /></tr></thead>
          <tbody>
            {orders.map((o) => (
              <tr key={o.id}>
                <td>{o.id}</td>
                <td>{o.restaurantName}</td>
                <td>{o.items.map((i) => `${i.name} x${i.quantity}`).join(', ')}</td>
                <td>₹{Number(o.totalAmount).toFixed(2)}</td>
                <td><span className={`status ${o.status}`}>{o.status.replaceAll('_', ' ')}</span></td>
                <td>{NEXT[o.status] && <button className="btn small" onClick={() => advance(o)}>Mark {NEXT[o.status].replaceAll('_', ' ').toLowerCase()}</button>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <form className="card form" style={{ maxWidth: 'none' }} onSubmit={saveRestaurant}>
        <h3>{editingId ? 'Edit restaurant' : 'Add a restaurant'}</h3>
        <div className="row">
          <input style={{ flex: 1 }} placeholder="Name" required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
          <input style={{ flex: 1 }} placeholder="City" required value={form.city} onChange={(e) => setForm({ ...form, city: e.target.value })} />
        </div>
        <input placeholder="Address" required value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} />
        <input placeholder="Description" value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
        <input type="url" placeholder="Photo link (https://...) - optional" value={form.imageUrl} onChange={(e) => setForm({ ...form, imageUrl: e.target.value })} />
        <div className="row">
          <button className="btn">{editingId ? 'Save changes' : 'Create restaurant'}</button>
          {editingId && <button type="button" className="btn secondary" onClick={cancelEdit}>Cancel</button>}
        </div>
      </form>

      {restaurants.map((r) => (
        <div className="card" key={r.id}>
          <div className="row between">
            <h3>{r.name} <span className="muted">· {r.city}</span></h3>
            <div className="row">
              <button className="btn small secondary" onClick={() => editRestaurant(r)}>Edit</button>
              <button className={`btn small ${r.open ? 'danger' : ''}`} onClick={() => toggleOpen(r)}>{r.open ? 'Close restaurant' : 'Open restaurant'}</button>
            </div>
          </div>
          <table>
            <tbody>
              {(menus[r.id] || []).map((m) => (
                <tr key={m.id}>
                  <td><span className={`vegmark ${m.veg ? 'veg' : 'nonveg'}`} />{m.name}</td><td>₹{Number(m.price).toFixed(2)}</td>
                  <td style={{ textAlign: 'right' }} className="row">
                    <button className="btn small secondary" onClick={() => editItem(r, m)}>Edit</button>
                    <button className="btn small secondary" onClick={() => toggleAvailable(r, m)}>{m.available ? 'Mark unavailable' : 'Mark available'}</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <form className="row" style={{ marginTop: 10 }} onSubmit={(e) => addItem(e, r)}>
            <input style={{ flex: 2 }} placeholder="New item name" required value={itemForms[r.id]?.name || ''}
                   onChange={(e) => setItemForms({ ...itemForms, [r.id]: { ...itemForms[r.id], name: e.target.value } })} />
            <input style={{ flex: 1 }} type="number" step="0.01" min="0.01" placeholder="Price (₹)" required value={itemForms[r.id]?.price || ''}
                   onChange={(e) => setItemForms({ ...itemForms, [r.id]: { ...itemForms[r.id], price: e.target.value } })} />
            <label className="small"><input type="checkbox" checked={itemForms[r.id]?.veg !== false}
              onChange={(e) => setItemForms({ ...itemForms, [r.id]: { ...itemForms[r.id], veg: e.target.checked } })} /> Veg</label>
            <button className="btn small">Add item</button>
          </form>
        </div>
      ))}
    </>
  );
}
