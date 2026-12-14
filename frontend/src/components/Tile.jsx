import { useState } from 'react';

const ICONS = ['🍕', '🍛', '🥗', '🍜', '🍣', '🌮', '🥘', '🍰'];

/** Real photo when the restaurant has an imageUrl, otherwise a colourful placeholder tile. */
export default function Tile({ id = 0, imageUrl, name = '', large }) {
  const [broken, setBroken] = useState(false);
  if (imageUrl && !broken) {
    return (
      <img className={`tile tile-img${large ? ' large' : ''}`} src={imageUrl} alt={name}
           loading="lazy" referrerPolicy="no-referrer" onError={() => setBroken(true)} />
    );
  }
  const hue = (id * 47) % 360;
  return (
    <div className={`tile${large ? ' large' : ''}`}
         style={{ background: `linear-gradient(135deg, hsl(${hue} 85% 92%), hsl(${hue} 70% 78%))` }}>
      {ICONS[id % ICONS.length]}
    </div>
  );
}
