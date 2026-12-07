import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { MapPin, CreditCard, CheckCircle2, Plus, ExternalLink } from 'lucide-react';
import { apiRequest } from '../lib/api';
import { formatVnd } from '../lib/format';
import type { Address, Order } from '../lib/types';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';

export function CheckoutPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const { cart, refreshCart } = useCart();
  const { showToast } = useToast();

  const stateIds = (location.state as { cartItemIds?: string[] } | null)?.cartItemIds;
  const cartItemIds =
    stateIds && stateIds.length > 0
      ? stateIds
      : cart.items.filter((i) => i.availabilityStatus === 'AVAILABLE').map((i) => i.itemId);

  const [addresses, setAddresses] = useState<Address[]>([]);
  const [selectedAddressId, setSelectedAddressId] = useState('');
  const [providers, setProviders] = useState<string[]>(['VNPAY']);
  const [selectedProvider, setSelectedProvider] = useState('VNPAY');
  const [showAddAddress, setShowAddAddress] = useState(false);
  const [newAddr, setNewAddr] = useState({
    recipientName: '',
    phone: '',
    street: '',
    ward: '',
    district: '',
    city: 'TP. Hồ Chí Minh',
  });
  const [placing, setPlacing] = useState(false);
  const [placedOrder, setPlacedOrder] = useState<Order | null>(null);

  useEffect(() => {
    apiRequest<Address[]>('/api/addresses')
      .then((list) => {
        setAddresses(list);
        const def = list.find((a) => a.isDefault) ?? list[0];
        if (def) {
          setSelectedAddressId(def.id);
        } else {
          setShowAddAddress(true);
        }
      })
      .catch(() => undefined);

    apiRequest<{ providers: string[] }>('/api/payments/providers')
      .then((res) => {
        if (res.providers?.length) {
          setProviders(res.providers);
          setSelectedProvider(res.providers[0]);
        }
      })
      .catch(() => undefined);
  }, []);

  const handleCreateAddress = async (e: FormEvent) => {
    e.preventDefault();
    try {
      const created = await apiRequest<Address>('/api/addresses', {
        method: 'POST',
        body: { ...newAddr, isDefault: addresses.length === 0 },
      });
      setAddresses((prev) => [created, ...prev]);
      setSelectedAddressId(created.id);
      setShowAddAddress(false);
      setNewAddr({ recipientName: '', phone: '', street: '', ward: '', district: '', city: 'TP. Hồ Chí Minh' });
      showToast('Đã lưu địa chỉ giao hàng mới.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể thêm địa chỉ.', 'error');
    }
  };

  const handlePlaceOrder = async () => {
    if (!selectedAddressId) {
      showToast('Vui lòng chọn hoặc thêm địa chỉ giao hàng.', 'error');
      return;
    }
    if (cartItemIds.length === 0) {
      showToast('Không có sản phẩm nào được chọn để đặt hàng.', 'error');
      navigate('/cart');
      return;
    }
    setPlacing(true);
    try {
      const idempotencyKey = crypto.randomUUID();
      const order = await apiRequest<Order>('/api/orders/checkout', {
        method: 'POST',
        headers: { 'Idempotency-Key': idempotencyKey },
        body: {
          cartItemIds,
          addressId: selectedAddressId,
          paymentMethod: selectedProvider,
          idempotencyKey,
        },
      });
      setPlacedOrder(order);
      await refreshCart();
      showToast('Đặt hàng thành công! Đã giữ tồn kho cho đơn của bạn.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Đặt hàng thất bại.', 'error');
    } finally {
      setPlacing(false);
    }
  };

  if (placedOrder) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-12 sm:px-6">
        <div className="rounded-3xl border border-emerald-200 bg-white p-8 shadow-sm text-center space-y-5">
          <div className="mx-auto flex h-16 w-16 items-center justify-center rounded-full bg-emerald-100 text-emerald-700">
            <CheckCircle2 className="h-9 w-9" />
          </div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">Đặt hàng thành công</h1>
          <p className="text-sm text-slate-600">
            Mã đơn hàng: <span className="font-mono font-semibold text-slate-900">{placedOrder.id}</span>
          </p>
          <div className="rounded-2xl bg-emerald-50/70 border border-emerald-100 p-4 text-left text-sm space-y-1.5">
            <p>
              <span className="text-slate-500">Người nhận:</span>{' '}
              <span className="font-semibold">{placedOrder.shippingRecipientName}</span> ({placedOrder.shippingRecipientPhone})
            </p>
            <p>
              <span className="text-slate-500">Địa chỉ:</span> {placedOrder.shippingAddressText}
            </p>
            <p>
              <span className="text-slate-500">Tổng thanh toán:</span>{' '}
              <span className="font-display text-base font-extrabold text-orange-600">
                {formatVnd(placedOrder.totalAmount)}
              </span>
            </p>
          </div>
          <div className="flex flex-col gap-3 sm:flex-row sm:justify-center pt-2">
            {placedOrder.paymentUrl && (
              <a
                href={placedOrder.paymentUrl}
                target="_blank"
                rel="noreferrer"
                className="inline-flex items-center justify-center gap-2 rounded-xl bg-orange-600 px-5 py-3 text-sm font-bold text-white hover:bg-orange-700"
              >
                Mở cổng thanh toán VNPay <ExternalLink className="h-4 w-4" />
              </a>
            )}
            <Link
              to="/orders"
              className="inline-flex items-center justify-center rounded-xl border border-emerald-600 px-5 py-3 text-sm font-bold text-emerald-800 hover:bg-emerald-50"
            >
              Xem lịch sử đơn hàng
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const chosenItems = cart.items.filter((i) => cartItemIds.includes(i.itemId));
  const totalEstimated = chosenItems.reduce(
    (sum, i) => sum + (i.estimatedUnitPrice ?? 0) * i.quantity,
    0,
  );

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 space-y-6">
      <h1 className="font-display text-2xl font-extrabold text-slate-900">Xác nhận & Thanh toán</h1>

      <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
        <div className="lg:col-span-7 space-y-6">
          <section className="rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
            <div className="flex items-center justify-between">
              <h2 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
                <MapPin className="h-4 w-4 text-emerald-600" /> Địa chỉ giao hàng
              </h2>
              <button
                type="button"
                onClick={() => setShowAddAddress((v) => !v)}
                className="inline-flex items-center gap-1 text-xs font-bold text-emerald-700 hover:underline"
              >
                <Plus className="h-3.5 w-3.5" /> Thêm địa chỉ
              </button>
            </div>

            {addresses.length > 0 && (
              <div className="space-y-2.5">
                {addresses.map((addr) => (
                  <label
                    key={addr.id}
                    className={`flex cursor-pointer items-start gap-3 rounded-xl border p-3.5 transition-colors ${
                      selectedAddressId === addr.id
                        ? 'border-emerald-600 bg-emerald-50/60'
                        : 'border-slate-200 hover:border-emerald-300'
                    }`}
                  >
                    <input
                      type="radio"
                      name="address"
                      checked={selectedAddressId === addr.id}
                      onChange={() => setSelectedAddressId(addr.id)}
                      className="mt-1 text-emerald-600"
                    />
                    <div className="text-sm">
                      <p className="font-bold text-slate-900">
                        {addr.recipientName} · <span className="font-medium text-slate-600">{addr.phone}</span>
                      </p>
                      <p className="text-xs text-slate-600 mt-0.5">{addr.fullAddress}</p>
                    </div>
                  </label>
                ))}
              </div>
            )}

            {showAddAddress && (
              <form onSubmit={handleCreateAddress} className="grid grid-cols-1 gap-3 border-t border-slate-100 pt-4 sm:grid-cols-2">
                <input
                  required
                  placeholder="Tên người nhận"
                  value={newAddr.recipientName}
                  onChange={(e) => setNewAddr((p) => ({ ...p, recipientName: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  required
                  placeholder="Số điện thoại"
                  value={newAddr.phone}
                  onChange={(e) => setNewAddr((p) => ({ ...p, phone: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  required
                  placeholder="Số nhà, tên đường"
                  value={newAddr.street}
                  onChange={(e) => setNewAddr((p) => ({ ...p, street: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm sm:col-span-2"
                />
                <input
                  placeholder="Phường / Xã"
                  value={newAddr.ward}
                  onChange={(e) => setNewAddr((p) => ({ ...p, ward: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  required
                  placeholder="Quận / Huyện"
                  value={newAddr.district}
                  onChange={(e) => setNewAddr((p) => ({ ...p, district: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  required
                  placeholder="Tỉnh / Thành phố"
                  value={newAddr.city}
                  onChange={(e) => setNewAddr((p) => ({ ...p, city: e.target.value }))}
                  className="rounded-lg border border-slate-200 px-3 py-2 text-sm sm:col-span-2"
                />
                <button
                  type="submit"
                  className="sm:col-span-2 rounded-xl bg-emerald-600 px-4 py-2.5 text-sm font-bold text-white hover:bg-emerald-700"
                >
                  Lưu địa chỉ giao hàng
                </button>
              </form>
            )}
          </section>

          <section className="rounded-2xl border border-slate-200 bg-white p-6 space-y-3">
            <h2 className="flex items-center gap-2 font-display text-base font-bold text-slate-900">
              <CreditCard className="h-4 w-4 text-emerald-600" /> Phương thức thanh toán
            </h2>
            <div className="flex flex-wrap gap-3">
              {providers.map((provider) => (
                <label
                  key={provider}
                  className={`flex cursor-pointer items-center gap-2 rounded-xl border px-4 py-3 text-sm font-bold ${
                    selectedProvider === provider
                      ? 'border-emerald-600 bg-emerald-50 text-emerald-950'
                      : 'border-slate-200 text-slate-700'
                  }`}
                >
                  <input
                    type="radio"
                    name="provider"
                    checked={selectedProvider === provider}
                    onChange={() => setSelectedProvider(provider)}
                  />
                  <span>Cổng thanh toán {provider}</span>
                </label>
              ))}
            </div>
          </section>
        </div>

        <div className="lg:col-span-5">
          <div className="sticky top-24 rounded-2xl border border-emerald-200 bg-white p-6 shadow-sm space-y-4">
            <h2 className="font-display text-lg font-bold text-slate-900">Chi tiết thanh toán</h2>
            <div className="divide-y divide-slate-100 text-sm">
              {chosenItems.map((item) => (
                <div key={item.itemId} className="flex justify-between py-2.5">
                  <span className="text-slate-600">
                    SKU {item.skuId.slice(0, 8)} × <strong className="text-slate-900">{item.quantity}</strong>
                  </span>
                  <span className="font-semibold text-slate-900">
                    {formatVnd((item.estimatedUnitPrice ?? 0) * item.quantity)}
                  </span>
                </div>
              ))}
            </div>
            <div className="border-t border-slate-100 pt-3 flex items-baseline justify-between">
              <span className="text-sm font-semibold text-slate-700">Tổng ước tính</span>
              <span className="font-display text-2xl font-extrabold text-orange-600">
                {formatVnd(totalEstimated)}
              </span>
            </div>
            <button
              type="button"
              disabled={placing || chosenItems.length === 0 || !selectedAddressId}
              onClick={() => void handlePlaceOrder()}
              className="w-full rounded-xl bg-orange-600 px-5 py-3.5 text-sm font-bold text-white shadow-sm hover:bg-orange-700 disabled:opacity-50 transition-colors"
            >
              {placing ? 'Đang tạo đơn & giữ tồn kho...' : 'Đặt hàng ngay'}
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
