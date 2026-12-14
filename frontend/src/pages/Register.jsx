import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../auth.jsx';
import { errMsg } from '../api';
import Message from '../components/Message.jsx';

export default function Register() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: '', email: '', password: '', role: 'CUSTOMER' });
  const [msg, setMsg] = useState(null);
  const [busy, setBusy] = useState(false);
  const set = (k) => (e) => setForm({ ...form, [k]: e.target.value });

  const submit = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await register(form);
      navigate(form.role === 'RESTAURANT_OWNER' ? '/owner' : '/');
    } catch (err) {
      setMsg({ type: 'error', text: errMsg(err) });
    } finally {
      setBusy(false);
    }
  };

  return (
    <form className="card form" onSubmit={submit}>
      <h2>Create account</h2>
      <Message msg={msg} />
      <input placeholder="Full name" required value={form.name} onChange={set('name')} />
      <input type="email" placeholder="Email" required value={form.email} onChange={set('email')} />
      <input type="password" placeholder="Password (min 8 characters)" required minLength={8} value={form.password} onChange={set('password')} />
      <select value={form.role} onChange={set('role')}>
        <option value="CUSTOMER">I want to order food (Customer)</option>
        <option value="RESTAURANT_OWNER">I run a restaurant (Owner)</option>
      </select>
      <button className="btn" disabled={busy}>{busy ? 'Creating...' : 'Register'}</button>
      <p className="muted">Already registered? <Link to="/login">Login</Link></p>
    </form>
  );
}
