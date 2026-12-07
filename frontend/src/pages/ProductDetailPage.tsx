import { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { Store, ShoppingBag, ArrowLeft, Minus, Plus, Check, Zap } from 'lucide-react';
import { apiRequest } from '../lib/api';
import { formatVnd } from '../lib/format';
import type { Product, Sku } from '../lib/types';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';
import { useToast } from '../context/ToastContext';

export function ProductDetailPage() {
  const { productId } = useParams();
  const navigate = useNavigate();
  const { isAuthenticated } = useAuth();
  const { addToCart } = useCart();
  const { showToast } = useToast();

  const [product, setProduct] = useState<Product | null>(null);
  const [selectedSku, setSelectedSku] = useState<Sku | null>(null);
  const [activeImageIdx, setActiveImageIdx] = useState(0);
  const [quantity, setQuantity] = useState(1);
  const [loading, setLoading] = useState(true);
  const [submitting, setSubmitting] = useState(false);

  useEffect(() => {
    if (!productId) {
      return;
    }
    setLoading(true);
    apiRequest<Product>(`/api/public/products/${productId}`, { auth: false })
      .then((data) => {
        setProduct(data);
        const active = data.skus.filter((s) => s.status === 'ACTIVE');
        setSelectedSku(active[0] ?? data.skus[0] ?? null);
        setActiveImageIdx(0);
      })
      .catch((err: unknown) => {
        showToast(err instanceof Error ? err.message : 'Không tải được sản phẩm.', 'error');
      })
      .finally(() => setLoading(false));
  }, [productId, showToast]);

  const handleAdd = async (goToCart: boolean) => {
    if (!isAuthenticated) {
      showToast('Vui lòng đăng nhập để thêm sản phẩm vào giỏ.', 'info');
      navigate('/login');
      return;
    }
    if (!selectedSku) {
      showToast('Vui lòng chọn phân loại sản phẩm.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      await addToCart(selectedSku.id, quantity);
      showToast(`Đã thêm ${quantity} × ${product?.name} vào giỏ hàng.`, 'success');
      if (goToCart) {
        navigate('/cart');
      }
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể thêm vào giỏ hàng.', 'error');
    } finally {
      setSubmitting(false);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-6xl px-4 py-10 sm:px-6">
        <div className="h-96 animate-pulse rounded-3xl bg-white border border-slate-200" />
      </div>
    );
  }

  if (!product) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-16 text-center">
        <p className="font-display text-lg font-bold text-slate-900">Không tìm thấy sản phẩm</p>
        <Link to="/" className="mt-4 inline-flex items-center gap-2 text-sm font-semibold text-emerald-700">
          <ArrowLeft className="h-4 w-4" /> Quay về trang chủ
        </Link>
      </div>
    );
  }

  const images = product.images ?? [];
  const mainImage = images[activeImageIdx]?.url;
  const maxSelectable = Math.min(100, Math.max(1, selectedSku?.availableStock ?? 1));

  return (
    <div className="mx-auto max-w-6xl px-4 py-8 sm:px-6 space-y-6">
      <Link to="/" className="inline-flex items-center gap-1.5 text-sm font-semibold text-slate-600 hover:text-emerald-700">
        <ArrowLeft className="h-4 w-4" /> Quay lại gian hàng
      </Link>

      <div className="grid grid-cols-1 gap-8 rounded-3xl border border-slate-200 bg-white p-6 shadow-sm lg:grid-cols-12 sm:p-8">
        <div className="lg:col-span-6 space-y-3">
          <div className="aspect-square overflow-hidden rounded-2xl border border-slate-100 bg-emerald-50">
            {mainImage ? (
              <img src={mainImage} alt={product.name} className="h-full w-full object-cover" />
            ) : (
              <div className="flex h-full items-center justify-center text-sm text-emerald-700">Chưa có hình ảnh</div>
            )}
          </div>
          {images.length > 1 && (
            <div className="flex gap-2.5 overflow-x-auto pb-1">
              {images.map((img, idx) => (
                <button
                  key={img.id}
                  type="button"
                  onClick={() => setActiveImageIdx(idx)}
                  className={`h-16 w-16 shrink-0 overflow-hidden rounded-xl border-2 transition-colors ${
                    idx === activeImageIdx ? 'border-emerald-600' : 'border-transparent opacity-70 hover:opacity-100'
                  }`}
                >
                  <img src={img.url} alt="" className="h-full w-full object-cover" />
                </button>
              ))}
            </div>
          )}
        </div>

        <div className="lg:col-span-6 flex flex-col justify-between space-y-6">
          <div className="space-y-4">
            <Link
              to={`/shops/${product.shopId}`}
              className="inline-flex items-center gap-2 rounded-full border border-emerald-200 bg-emerald-50 px-3.5 py-1 text-xs font-semibold text-emerald-900 hover:bg-emerald-100"
            >
              <Store className="h-3.5 w-3.5 text-emerald-700" />
              {product.shopName}
            </Link>

            <h1 className="font-display text-2xl font-extrabold text-slate-900 sm:text-3xl">
              {product.name}
            </h1>

            <div className="rounded-2xl bg-emerald-50/70 px-5 py-4 border border-emerald-100">
              <p className="text-xs font-semibold text-emerald-800">Giá bán theo phân loại</p>
              <p className="mt-1 font-display text-3xl font-extrabold text-orange-600">
                {formatVnd(selectedSku ? Number(selectedSku.price) : null)}
              </p>
              {selectedSku && (
                <p className="mt-1 text-xs font-medium text-slate-600">
                  Mã SKU: <span className="font-mono">{selectedSku.skuCode}</span> · Tồn khả dụng:{' '}
                  <span className="font-bold text-emerald-800">{selectedSku.availableStock}</span>
                </p>
              )}
            </div>

            {product.description && (
              <p className="text-sm leading-relaxed text-slate-600 whitespace-pre-line">
                {product.description}
              </p>
            )}

            <div className="space-y-2.5">
              <p className="text-sm font-bold text-slate-900">Chọn phân loại</p>
              <div className="flex flex-wrap gap-2.5">
                {product.skus.map((sku) => {
                  const active = sku.id === selectedSku?.id;
                  const disabled = sku.status !== 'ACTIVE' || sku.availableStock <= 0;
                  return (
                    <button
                      key={sku.id}
                      type="button"
                      disabled={disabled}
                      onClick={() => {
                        setSelectedSku(sku);
                        setQuantity(1);
                      }}
                      className={`inline-flex items-center gap-2 rounded-xl border px-3.5 py-2 text-sm font-semibold transition-all ${
                        active
                          ? 'border-emerald-600 bg-emerald-50 text-emerald-950 ring-1 ring-emerald-600'
                          : disabled
                            ? 'border-slate-200 bg-slate-50 text-slate-400 cursor-not-allowed line-through'
                            : 'border-slate-200 bg-white text-slate-800 hover:border-emerald-300'
                      }`}
                    >
                      {active && <Check className="h-4 w-4 text-emerald-600" />}
                      <span>{sku.variantDescription}</span>
                    </button>
                  );
                })}
              </div>
            </div>

            <div className="space-y-2">
              <p className="text-sm font-bold text-slate-900">Số lượng</p>
              <div className="inline-flex items-center rounded-xl border border-slate-200 bg-white">
                <button
                  type="button"
                  aria-label="Giảm số lượng"
                  onClick={() => setQuantity((q) => Math.max(1, q - 1))}
                  className="p-2.5 text-slate-700 hover:bg-slate-50 rounded-l-xl"
                >
                  <Minus className="h-4 w-4" />
                </button>
                <input
                  type="number"
                  min={1}
                  max={maxSelectable}
                  value={quantity}
                  onChange={(e) => {
                    const val = Number.parseInt(e.target.value, 10);
                    if (!Number.isNaN(val)) {
                      setQuantity(Math.min(maxSelectable, Math.max(1, val)));
                    }
                  }}
                  aria-label="Số lượng mua"
                  className="w-16 border-x border-slate-200 py-2 text-center text-sm font-bold text-slate-900 focus:outline-none"
                />
                <button
                  type="button"
                  aria-label="Tăng số lượng"
                  onClick={() => setQuantity((q) => Math.min(maxSelectable, q + 1))}
                  className="p-2.5 text-slate-700 hover:bg-slate-50 rounded-r-xl"
                >
                  <Plus className="h-4 w-4" />
                </button>
              </div>
            </div>
          </div>

          <div className="flex flex-col gap-3 pt-4 sm:flex-row">
            <button
              type="button"
              disabled={submitting || !selectedSku || selectedSku.availableStock <= 0}
              onClick={() => handleAdd(false)}
              className="flex-1 inline-flex items-center justify-center gap-2 rounded-xl border-2 border-emerald-600 bg-white px-5 py-3.5 text-sm font-bold text-emerald-800 hover:bg-emerald-50 disabled:opacity-50 transition-colors"
            >
              <ShoppingBag className="h-4 w-4" />
              Thêm vào giỏ hàng
            </button>
            <button
              type="button"
              disabled={submitting || !selectedSku || selectedSku.availableStock <= 0}
              onClick={() => handleAdd(true)}
              className="flex-1 inline-flex items-center justify-center gap-2 rounded-xl bg-orange-600 px-5 py-3.5 text-sm font-bold text-white shadow-sm hover:bg-orange-700 disabled:opacity-50 transition-colors"
            >
              <Zap className="h-4 w-4" />
              Mua ngay
            </button>
          </div>
        </div>
      </div>
    </div>
  );
}
