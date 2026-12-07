import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ShoppingBag, Trash2, Minus, Plus, ArrowRight, AlertTriangle } from 'lucide-react';
import { ApiError, apiRequest } from '../lib/api';
import { formatVnd } from '../lib/format';
import type { PageResponse, Product } from '../lib/types';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';

interface SkuMeta {
  productId: string;
  productName: string;
  variantDescription: string;
  shopName: string;
  imageUrl?: string;
}

export function CartPage() {
  const navigate = useNavigate();
  const { cart, loading, refreshCart, updateQuantity, removeItem, clearCart } = useCart();
  const { showToast } = useToast();

  const [selectedIds, setSelectedIds] = useState<Record<string, boolean>>({});
  const [skuLookup, setSkuLookup] = useState<Record<string, SkuMeta>>({});
  const [busyItemId, setBusyItemId] = useState<string | null>(null);

  useEffect(() => {
    void refreshCart().catch(() => undefined);
  }, [refreshCart]);

  useEffect(() => {
    apiRequest<PageResponse<Product>>('/api/public/products?size=100', { auth: false })
      .then((res) => {
        const map: Record<string, SkuMeta> = {};
        for (const prod of res.content ?? []) {
          for (const sku of prod.skus ?? []) {
            map[sku.id] = {
              productId: prod.id,
              productName: prod.name,
              variantDescription: sku.variantDescription,
              shopName: prod.shopName,
              imageUrl: prod.images[0]?.url,
            };
          }
        }
        setSkuLookup(map);
      })
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    setSelectedIds((prev) => {
      const next: Record<string, boolean> = {};
      for (const item of cart.items) {
        if (item.availabilityStatus === 'AVAILABLE') {
          next[item.itemId] = prev[item.itemId] ?? true;
        }
      }
      return next;
    });
  }, [cart.items]);

  const handleQtyChange = async (itemId: string, nextQty: number, version: number) => {
    if (nextQty < 1 || nextQty > 100) {
      return;
    }
    setBusyItemId(itemId);
    try {
      await updateQuantity(itemId, nextQty, version);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.status === 409) {
        showToast('Giỏ hàng vừa thay đổi từ phiên khác, đã tải lại dữ liệu mới nhất.', 'info');
        await refreshCart();
      } else {
        showToast(err instanceof Error ? err.message : 'Cập nhật số lượng thất bại.', 'error');
      }
    } finally {
      setBusyItemId(null);
    }
  };

  const handleRemove = async (itemId: string) => {
    setBusyItemId(itemId);
    try {
      await removeItem(itemId);
      showToast('Đã xóa sản phẩm khỏi giỏ hàng.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể xóa sản phẩm.', 'error');
    } finally {
      setBusyItemId(null);
    }
  };

  const selectedItems = useMemo(
    () => cart.items.filter((i) => selectedIds[i.itemId] && i.availabilityStatus === 'AVAILABLE'),
    [cart.items, selectedIds],
  );

  const estimatedTotal = useMemo(
    () =>
      selectedItems.reduce(
        (sum, item) => sum + (item.estimatedUnitPrice ?? 0) * item.quantity,
        0,
      ),
    [selectedItems],
  );

  const proceedCheckout = () => {
    if (selectedItems.length === 0) {
      showToast('Vui lòng chọn ít nhất 1 sản phẩm khả dụng để thanh toán.', 'error');
      return;
    }
    const ids = selectedItems.map((i) => i.itemId);
    navigate('/checkout', { state: { cartItemIds: ids } });
  };

  if (loading && cart.items.length === 0) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <div className="h-64 animate-pulse rounded-2xl bg-white border border-slate-200" />
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">Giỏ hàng của bạn</h1>
          <p className="text-sm text-slate-600">
            Giá hiển thị được đồng bộ trực tiếp từ cửa hàng (giá chốt kiểm tra lại khi giữ tồn kho).
          </p>
        </div>
        {cart.items.length > 0 && (
          <button
            type="button"
            onClick={() => void clearCart().then(() => showToast('Đã dọn sạch giỏ hàng.', 'success'))}
            className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-white px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
          >
            <Trash2 className="h-3.5 w-3.5" /> Xóa tất cả
          </button>
        )}
      </div>

      {cart.items.length === 0 ? (
        <div className="flex flex-col items-center justify-center rounded-3xl border border-dashed border-slate-300 bg-white py-16 text-center">
          <ShoppingBag className="h-12 w-12 text-emerald-600/50" />
          <h2 className="mt-4 font-display text-lg font-bold text-slate-900">Giỏ hàng đang trống</h2>
          <p className="mt-1 text-sm text-slate-500">Hãy chọn vài món đồ ưng ý từ các gian hàng nhé.</p>
          <Link
            to="/"
            className="mt-5 inline-flex items-center gap-2 rounded-xl bg-emerald-600 px-5 py-2.5 text-sm font-bold text-white hover:bg-emerald-700"
          >
            Tiếp tục mua sắm
          </Link>
        </div>
      ) : (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <div className="lg:col-span-8 space-y-3">
            {cart.items.map((item) => {
              const meta = skuLookup[item.skuId];
              const isAvailable = item.availabilityStatus === 'AVAILABLE';
              const busy = busyItemId === item.itemId;
              return (
                <div
                  key={item.itemId}
                  className="flex flex-col gap-4 rounded-2xl border border-slate-200 bg-white p-4 shadow-xs sm:flex-row sm:items-center"
                >
                  <div className="flex items-center gap-3 flex-1 min-w-0">
                    <input
                      type="checkbox"
                      disabled={!isAvailable}
                      checked={Boolean(selectedIds[item.itemId])}
                      onChange={(e) =>
                        setSelectedIds((prev) => ({ ...prev, [item.itemId]: e.target.checked }))
                      }
                      aria-label={`Chọn ${meta?.productName ?? item.skuId}`}
                      className="h-4 w-4 rounded border-slate-300 text-emerald-600 focus:ring-emerald-500"
                    />
                    <div className="h-20 w-20 shrink-0 overflow-hidden rounded-xl border border-slate-100 bg-emerald-50">
                      {meta?.imageUrl ? (
                        <img src={meta.imageUrl} alt={meta.productName} className="h-full w-full object-cover" />
                      ) : (
                        <div className="flex h-full items-center justify-center text-emerald-700/40">
                          <ShoppingBag className="h-6 w-6" />
                        </div>
                      )}
                    </div>
                    <div className="min-w-0 flex-1">
                      <div className="flex flex-wrap items-center gap-2">
                        <StatusBadge status={item.availabilityStatus} />
                        {meta?.shopName && (
                          <span className="text-xs font-medium text-slate-500">{meta.shopName}</span>
                        )}
                      </div>
                      <Link
                        to={meta ? `/products/${meta.productId}` : '/'}
                        className="mt-1 block truncate font-display text-sm font-bold text-slate-900 hover:text-emerald-700"
                      >
                        {meta?.productName ?? `SKU ${item.skuId.slice(0, 8)}`}
                      </Link>
                      {meta?.variantDescription && (
                        <p className="text-xs text-slate-500">Phân loại: {meta.variantDescription}</p>
                      )}
                      <p className="mt-1 font-display text-sm font-extrabold text-orange-600">
                        {item.priceUnavailable ? (
                          <span className="inline-flex items-center gap-1 text-amber-700">
                            <AlertTriangle className="h-3.5 w-3.5" /> Tạm không lấy được giá
                          </span>
                        ) : (
                          formatVnd(item.estimatedUnitPrice)
                        )}
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center justify-between gap-3 sm:justify-end">
                    <div className="inline-flex items-center rounded-lg border border-slate-200">
                      <button
                        type="button"
                        disabled={busy || item.quantity <= 1}
                        onClick={() => void handleQtyChange(item.itemId, item.quantity - 1, item.version)}
                        aria-label="Giảm số lượng"
                        className="p-2 text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                      >
                        <Minus className="h-3.5 w-3.5" />
                      </button>
                      <span className="w-10 text-center text-sm font-bold">{item.quantity}</span>
                      <button
                        type="button"
                        disabled={busy || !isAvailable || item.quantity >= 100}
                        onClick={() => void handleQtyChange(item.itemId, item.quantity + 1, item.version)}
                        aria-label="Tăng số lượng"
                        className="p-2 text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                      >
                        <Plus className="h-3.5 w-3.5" />
                      </button>
                    </div>

                    <button
                      type="button"
                      disabled={busy}
                      onClick={() => void handleRemove(item.itemId)}
                      aria-label="Xóa sản phẩm"
                      className="rounded-lg p-2 text-slate-400 hover:bg-red-50 hover:text-red-600 transition-colors"
                    >
                      <Trash2 className="h-4 w-4" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>

          <div className="lg:col-span-4">
            <div className="sticky top-24 rounded-2xl border border-emerald-200 bg-white p-6 shadow-sm space-y-4">
              <h2 className="font-display text-lg font-bold text-slate-900">Tóm tắt đơn hàng</h2>
              <div className="space-y-2 text-sm">
                <div className="flex justify-between text-slate-600">
                  <span>Sản phẩm đã chọn</span>
                  <span className="font-semibold text-slate-900">{selectedItems.length} dòng hàng</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>Tạm tính tiền hàng</span>
                  <span className="font-display text-lg font-extrabold text-orange-600">
                    {formatVnd(estimatedTotal)}
                  </span>
                </div>
              </div>
              <button
                type="button"
                disabled={selectedItems.length === 0}
                onClick={proceedCheckout}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-orange-600 px-5 py-3.5 text-sm font-bold text-white shadow-sm hover:bg-orange-700 disabled:opacity-50 transition-colors"
              >
                Tiến hành đặt hàng
                <ArrowRight className="h-4 w-4" />
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
