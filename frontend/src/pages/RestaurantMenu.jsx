import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import api, { errMsg } from '../api';
import { useAuth } from '../auth.jsx';
import { useCart } from '../cart.jsx';
import Message from '../components/Message.jsx';
import Tile from '../components/Tile.jsx';

export default function RestaurantMenu() {
  const { id } = useParams();
  const { user } = useAuth();
  const { add, count, total } = useCart();
  const navigate = useNavigate();
  const [restaurant, setRestaurant] = useState(null);
  const [menu, setMenu] = useState([]);
  const [msg, setMsg] = useState(null);
  const [vegOnly, setVegOnly] = useState(false);

  useEffect(() => {
    api.get(`/api/v1/restaurants/${id}`).then((r) => setRestaurant(r.data)).catch((e) => setMsg({ type: 'error', text: errMsg(e) }));
    api.get(`/api/v1/restaurants/${id}/menu`).then((r) => setMenu(r.data)).catch(() => {});
  }, [id]);

  const addToCart = (item) => {
    if (!user) return navigate('/login');
    add(restaurant, item);
    setMsg({ type: 'success', text: `${item.name} added to your cart` });
  };

  if (!restaurant) return <Message msg={msg} />;

  return (
    <>
      <div className="card detail-row">
        <Tile id={restaurant.id} imageUrl={restaurant.imageUrl} name={restaurant.name} large />
        <div>
          <h2>{restaurant.name}</h2>
          <p className="muted">{restaurant.address}, {restaurant.city}</p>
          <p>{restaurant.description}</p>
          <span className={`status ${restaurant.open ? 'CONFIRMED' : 'CANCELLED'}`}>{restaurant.open ? 'Open now' : 'Closed'}</span>
        </div>
      </div>

      <Message msg={msg} />
      <div className="card">
        <div className="row between">
          <h3>Menu</h3>
          <label><input type="checkbox" checked={vegOnly} onChange={(e) => setVegOnly(e.target.checked)} /> Veg only</label>
        </div>
        {menu.length === 0 && <p className="muted">No items yet.</p>}
        <table>
          <tbody>
            {menu.filter((m) => !vegOnly || m.veg).map((m) => (
              <tr key={m.id} className={m.available ? '' : 'soldout'}>
                <td style={{ width: 72 }}>{m.imageUrl && <img className="dish-img" src={m.imageUrl} alt={m.name} loading="lazy" onError={(e) => { e.currentTarget.style.display = 'none'; }} />}</td>
                <td><span className={`vegmark ${m.veg ? 'veg' : 'nonveg'}`} title={m.veg ? 'Vegetarian' : 'Non-vegetarian'} /><strong>{m.name}</strong><br /><span className="muted">{m.description}</span></td>
                <td>₹{Number(m.price).toFixed(2)}</td>
                <td style={{ textAlign: 'right' }}>
                  <button className="btn small" disabled={!m.available || !restaurant.open} onClick={() => addToCart(m)}>
                    {m.available ? 'Add' : 'Unavailable'}
                  </button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {count > 0 && (
        <div className="cartbar">
          <span>{count} item{count > 1 ? 's' : ''} · ₹{total.toFixed(2)}</span>
          <Link to="/cart" className="btn">View cart</Link>
        </div>
      )}
    </>
  );
}
