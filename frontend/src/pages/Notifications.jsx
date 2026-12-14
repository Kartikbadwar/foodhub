import { useEffect, useState } from 'react';
import api, { errMsg } from '../api';
import Message from '../components/Message.jsx';

export default function Notifications() {
  const [items, setItems] = useState(null);
  const [msg, setMsg] = useState(null);

  const load = () => api.get('/api/v1/notifications').then((r) => setItems(r.data)).catch((e) => setMsg({ type: 'error', text: errMsg(e) }));
  useEffect(() => {
    load();
    const t = setInterval(load, 5000);
    return () => clearInterval(t);
  }, []);

  return (
    <>
      <h2>Notifications</h2>
      <p className="muted">Created by notification-service from the order and payment events it receives through Kafka (e-mails are simulated).</p>
      <Message msg={msg} />
      {items?.length === 0 && <p className="muted">Nothing yet. Place an order!</p>}
      {items?.map((n) => (
        <div className="card" key={n.id}>
          <strong>{n.subject}</strong>
          <p>{n.message}</p>
          <span className="muted small">{new Date(n.createdAt).toLocaleString()}</span>
        </div>
      ))}
    </>
  );
}
