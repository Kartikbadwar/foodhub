import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { useCart } from '../cart.jsx';

export default function Navbar() {
  const { user, logout } = useAuth();
  const { count } = useCart();
  const navigate = useNavigate();
  const isOwner = user && (user.role === 'RESTAURANT_OWNER' || user.role === 'ADMIN');

  return (
    <nav className="navbar">
      <Link to="/" className="brand">🍔 FoodHub</Link>
      <div className="nav-links">
        <Link to="/">Restaurants</Link>
        {user && <Link to="/cart">Cart{count > 0 ? ` (${count})` : ''}</Link>}
        {user && <Link to="/orders">My orders</Link>}
        {user && <Link to="/notifications">Notifications</Link>}
        {isOwner && <Link to="/owner">Restaurant dashboard</Link>}
        {user ? (
          <>
            <span className="muted">{user.email} ({user.role.replace('_', ' ').toLowerCase()})</span>
            <button className="btn small secondary" onClick={async () => { await logout(); navigate('/'); }}>Logout</button>
          </>
        ) : (
          <>
            <Link to="/login">Login</Link>
            <Link to="/register">Register</Link>
          </>
        )}
      </div>
    </nav>
  );
}
