const STEPS = [
  ['PENDING_PAYMENT', 'Placed'],
  ['CONFIRMED', 'Paid & confirmed'],
  ['PREPARING', 'Preparing'],
  ['OUT_FOR_DELIVERY', 'On the way'],
  ['DELIVERED', 'Delivered'],
];

const REASONS = {
  PAYMENT_FAILED: 'the payment was declined',
  PAYMENT_TIMEOUT: 'it was not paid in time',
  USER_CANCELLED: 'you cancelled it',
  PAID_AFTER_CANCEL: 'the payment arrived after it was cancelled (refunded)',
};

/** Shows where the order is in the Saga. The status changes as events travel through Kafka. */
export default function OrderTimeline({ order }) {
  if (order.status === 'CANCELLED') {
    return <div className="message error">Order cancelled: {REASONS[order.cancelReason] || order.cancelReason || 'unknown reason'}.</div>;
  }
  const current = STEPS.findIndex(([s]) => s === order.status);
  return (
    <div className="timeline">
      {STEPS.map(([s, label], i) => (
        <div key={s} className={`step ${i < current ? 'done' : i === current ? 'current' : ''}`}>
          <span className="dot">{i < current ? '✓' : i + 1}</span>
          <span>{label}</span>
        </div>
      ))}
    </div>
  );
}
