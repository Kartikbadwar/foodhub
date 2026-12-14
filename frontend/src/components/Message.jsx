export default function Message({ msg }) {
  if (!msg) return null;
  return <div className={`message ${msg.type}`}>{msg.text}</div>;
}
