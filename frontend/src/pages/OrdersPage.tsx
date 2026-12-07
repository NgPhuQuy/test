import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Package, Store, MapPin, ExternalLink, XCircle } from 'lucide-react';
import { apiRequest } from '../lib/api';
import { formatDateTime, formatVnd } from '../lib/format';
import type { Order } from '../lib/types';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../context/ToastContext';

export function OrdersPage() {
  const { showToast } = useToast();
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(true);
  const [busyId, setBusyId] = useState<string | null>(null);

  const loadOrders = () => {
    setLoading(true);
    apiRequest<Order[]>('/api/orders')
      .then(setOrders)
      .catch((err: unknown) => showToast(err instanceof Error ? err.message : 'Không tải được đơn hàng.', 'error'))
      .finally(() => setLoading(false));
  };

  useEffect(() => {
    loadOrders();
  }, []);

  const handleCancel = async (orderId: string) => {
    setBusyId(orderId);
    try {
      const updated = await apiRequest<Order>(`/api/orders/${orderId}/cancel`, { method: 'POST' });
      setOrders((prev) => prev.map((o) => (o.id === orderId ? updated : o)));
      showToast('Đã hủy đơn hàng và hoàn trả tồn kho.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể hủy đơn hàng.', 'error');
    } finally {
      setBusyId(null);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-5xl px-4 py-10 sm:px-6 space-y-4">
        <div className="h-44 animate-pulse rounded-2xl bg-white border border-slate-200" />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 space-y-6">
      <div>
        <h1 className="font-display text-2xl font-extrabold text-slate-900">Đơn hàng của tôi</h1>
        <p className="text-sm text-slate-600">Theo dõi trạng thái thanh toán, tách đơn theo cửa hàng và lịch sử giao dịch.</p>
      </div>

      {orders.length === 0 ? (
        <div className="rounded-3xl border border-dashed border-slate-300 bg-white py-16 text-center">
          <Package className="mx-auto h-12 w-12 text-slate-400" />
          <h2 className="mt-3 font-display text-lg font-bold text-slate-900">Bạn chưa có đơn hàng nào</h2>
          <Link
            to="/"
            className="mt-4 inline-flex rounded-xl bg-emerald-600 px-5 py-2.5 text-sm font-bold text-white hover:bg-emerald-700"
          >
            Mua sắm ngay
          </Link>
        </div>
      ) : (
        <div className="space-y-5">
          {orders.map((order) => {
            const canCancel =
              (order.status === 'PENDING_PAYMENT' || order.status === 'PAID') &&
              !order.shopOrders.some((so) => so.status === 'SHIPPED' || so.status === 'DELIVERED');
            return (
              <div key={order.id} className="rounded-2xl border border-slate-200 bg-white p-5 shadow-xs space-y-4">
                <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-3">
                  <div className="space-y-0.5">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <span className="font-mono text-xs font-semibold text-slate-700">#{order.id.slice(0, 8)}</span>
                      <StatusBadge status={order.status} />
                    </div>
                    <p className="text-xs text-slate-500">Đặt lúc: {formatDateTime(order.createdAt)}</p>
                  </div>

                  <div className="flex flex-wrap items-center gap-2.5">
                    <span className="font-display text-lg font-extrabold text-orange-600">
                      {formatVnd(order.totalAmount)}
                    </span>
                    {order.status === 'PENDING_PAYMENT' && order.paymentUrl && (
                      <a
                        href={order.paymentUrl}
                        target="_blank"
                        rel="noreferrer"
                        className="inline-flex items-center gap-1.5 rounded-lg bg-orange-600 px-3 py-1.5 text-xs font-bold text-white hover:bg-orange-700"
                      >
                        Thanh toán VNPay <ExternalLink className="h-3.5 w-3.5" />
                      </a>
                    )}
                    {canCancel && (
                      <button
                        type="button"
                        disabled={busyId === order.id}
                        onClick={() => void handleCancel(order.id)}
                        className="inline-flex items-center gap-1 rounded-lg border border-red-200 px-3 py-1.5 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
                      >
                        <XCircle className="h-3.5 w-3.5" /> Hủy đơn
                      </button>
                    )}
                  </div>
                </div>

                <div className="flex items-start gap-2 rounded-xl bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
                  <MapPin className="h-4 w-4 text-emerald-700 shrink-0 mt-0.5" />
                  <span>
                    <strong className="text-slate-800">{order.shippingRecipientName}</strong> ({order.shippingRecipientPhone}) —{' '}
                    {order.shippingAddressText}
                  </span>
                </div>

                <div className="space-y-3">
                  {order.shopOrders.map((so) => (
                    <div key={so.id} className="rounded-xl border border-slate-100 bg-emerald-50/30 p-3.5 space-y-2.5">
                      <div className="flex items-center justify-between">
                        <Link
                          to={`/shops/${so.shopId}`}
                          className="inline-flex items-center gap-1.5 text-xs font-bold text-emerald-900 hover:underline"
                        >
                          <Store className="h-3.5 w-3.5 text-emerald-700" /> {so.shopName}
                        </Link>
                        <StatusBadge status={so.status} />
                      </div>
                      <div className="divide-y divide-slate-100">
                        {so.items.map((item) => (
                          <div key={item.id} className="flex items-center justify-between py-2 text-sm">
                            <div>
                              <p className="font-semibold text-slate-900">{item.productName}</p>
                              <p className="text-xs text-slate-500">
                                {item.variantDescription || item.skuCode} · SL: {item.quantity} × {formatVnd(item.unitPrice)}
                              </p>
                            </div>
                            <span className="font-bold text-slate-900">{formatVnd(item.lineTotal)}</span>
                          </div>
                        ))}
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
