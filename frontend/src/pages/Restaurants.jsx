import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import api, { errMsg } from '../api';
import Message from '../components/Message.jsx';
import Tile from '../components/Tile.jsx';

export default function Restaurants() {
  const [q, setQ] = useState('');
  const [city, setCity] = useState('');
  const [applied, setApplied] = useState({ q: '', city: '' });
  const [page, setPage] = useState(0);
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [msg, setMsg] = useState(null);

  useEffect(() => {
    setLoading(true);
    api.get('/api/v1/restaurants', { params: { q: applied.q || undefined, city: applied.city || undefined, page, size: 12 } })
      .then((r) => setData(r.data))
      .catch((e) => setMsg({ type: 'error', text: errMsg(e) }))
      .finally(() => setLoading(false));
  }, [applied, page]);

  const search = (e) => { e.preventDefault(); setPage(0); setApplied({ q, city }); };

  return (
    <>
      <section className="hero">
        <h1>Hungry? Order from local restaurants</h1>
        <p>Browse menus, order in a minute, track it live.</p>
      </section>

      <form className="card row" onSubmit={search}>
        <input style={{ flex: 2 }} placeholder="Search restaurants..." value={q} onChange={(e) => setQ(e.target.value)} />
        <input style={{ flex: 1 }} placeholder="City" value={city} onChange={(e) => setCity(e.target.value)} />
        <button className="btn">Search</button>
      </form>

      <Message msg={msg} />
      {loading && <p className="muted">Loading...</p>}
      {!loading && data?.content.length === 0 && <p className="muted">No restaurants found.</p>}

      <div className="grid">
        {data?.content.map((r) => (
          <Link to={`/restaurants/${r.id}`} className="card restaurant" key={r.id}>
            <Tile id={r.id} imageUrl={r.imageUrl} name={r.name} />
            <h3>{r.name}</h3>
            <p className="muted">{r.city}</p>
            <p>{r.description}</p>
            <span className={`status ${r.open ? 'CONFIRMED' : 'CANCELLED'}`}>{r.open ? 'Open' : 'Closed'}</span>
          </Link>
        ))}
      </div>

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
