import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { Store, Package, Layers, ClipboardList, Upload, Trash2 } from 'lucide-react';
import { ApiError, apiRequest } from '../lib/api';
import { formatDateTime, formatVnd } from '../lib/format';
import type { Category, PageResponse, Product, Shop, ShopCollection, ShopOrder } from '../lib/types';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';

type SellerTab = 'products' | 'orders' | 'collections' | 'shop';

const NEXT_ORDER_STATUS: Record<string, string[]> = {
  CONFIRMED: ['PACKING', 'CANCELLED'],
  PACKING: ['SHIPPED'],
  SHIPPED: ['DELIVERED'],
};

export function SellerPage() {
  const { showToast } = useToast();

  const [shop, setShop] = useState<Shop | null>(null);
  const [noShop, setNoShop] = useState(false);
  const [loading, setLoading] = useState(true);
  const [tab, setTab] = useState<SellerTab>('products');

  const [categories, setCategories] = useState<Category[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [collections, setCollections] = useState<ShopCollection[]>([]);
  const [sellerOrders, setSellerOrders] = useState<ShopOrder[]>([]);

  const [shopForm, setShopForm] = useState({ name: '', description: '', address: '', phone: '' });
  const [prodForm, setProdForm] = useState({
    name: '',
    description: '',
    categoryId: '',
    skuCode: '',
    variantDescription: 'Tiêu chuẩn',
    price: '150000',
    initialStock: '20',
    imageUrl: '',
  });
  const [stockDrafts, setStockDrafts] = useState<Record<string, string>>({});
  const [colForm, setColForm] = useState({ name: '', description: '' });
  const [uploading, setUploading] = useState(false);

  const loadShopData = async () => {
    setLoading(true);
    try {
      const myShop = await apiRequest<Shop>('/api/shops/me');
      setShop(myShop);
      setNoShop(false);
      setShopForm({
        name: myShop.name,
        description: myShop.description ?? '',
        address: myShop.address,
        phone: myShop.phone ?? '',
      });

      const [cats, prods, cols, orders] = await Promise.all([
        apiRequest<Category[]>('/api/public/categories', { auth: false }),
        apiRequest<PageResponse<Product>>(`/api/shops/${myShop.id}/products?size=100`),
        apiRequest<ShopCollection[]>(`/api/shops/${myShop.id}/collections`),
        apiRequest<ShopOrder[]>('/api/seller/orders'),
      ]);
      const prodList = prods.content ?? [];
      setCategories(cats);
      setProducts(prodList);
      setCollections(cols);
      setSellerOrders(orders);

      const drafts: Record<string, string> = {};
      for (const p of prodList) {
        for (const s of p.skus) {
          drafts[s.id] = String(s.stockQuantity);
        }
      }
      setStockDrafts(drafts);
    } catch (err: unknown) {
      if (err instanceof ApiError && err.status === 404) {
        setNoShop(true);
        setShop(null);
      } else {
        showToast(err instanceof Error ? err.message : 'Không tải được dữ liệu người bán.', 'error');
      }
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadShopData();
  }, []);

  const handleCreateShop = async (e: FormEvent) => {
    e.preventDefault();
    try {
      await apiRequest<Shop>('/api/shops', { method: 'POST', body: shopForm });
      showToast('Đã tạo gian hàng mới!', 'success');
      await loadShopData();
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Tạo gian hàng thất bại.', 'error');
    }
  };

  const handleUpdateShop = async (e: FormEvent) => {
    e.preventDefault();
    if (!shop) {
      return;
    }
    try {
      const updated = await apiRequest<Shop>(`/api/shops/${shop.id}`, { method: 'PATCH', body: shopForm });
      setShop(updated);
      showToast('Đã cập nhật thông tin gian hàng.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Cập nhật thất bại.', 'error');
    }
  };

  const handleImageUpload = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) {
      return;
    }
    setUploading(true);
    try {
      const formData = new FormData();
      formData.append('file', file);
      const uploaded = await apiRequest<{ url: string }>('/api/media/upload', {
        method: 'POST',
        body: formData,
      });
      setProdForm((p) => ({ ...p, imageUrl: uploaded.url }));
      showToast('Đã tải ảnh lên MinIO thành công.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Upload ảnh thất bại.', 'error');
    } finally {
      setUploading(false);
    }
  };

  const handleCreateProduct = async (e: FormEvent) => {
    e.preventDefault();
    if (!shop) {
      return;
    }
    try {
      await apiRequest<Product>(`/api/shops/${shop.id}/products`, {
        method: 'POST',
        body: {
          name: prodForm.name,
          description: prodForm.description,
          status: 'ACTIVE',
          categoryIds: prodForm.categoryId ? [prodForm.categoryId] : [],
          imageUrls: prodForm.imageUrl ? [prodForm.imageUrl] : [],
          skus: [
            {
              skuCode: prodForm.skuCode || `SKU-${Date.now()}`,
              variantDescription: prodForm.variantDescription,
              price: Number(prodForm.price),
              initialStock: Number(prodForm.initialStock),
              status: 'ACTIVE',
            },
          ],
        },
      });
      setProdForm({
        name: '',
        description: '',
        categoryId: '',
        skuCode: '',
        variantDescription: 'Tiêu chuẩn',
        price: '150000',
        initialStock: '20',
        imageUrl: '',
      });
      showToast('Đã tạo sản phẩm mới.', 'success');
      await loadShopData();
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Tạo sản phẩm thất bại.', 'error');
    }
  };

  const handleUpdateStock = async (skuId: string) => {
    const qty = Number.parseInt(stockDrafts[skuId] ?? '0', 10);
    try {
      await apiRequest(`/api/skus/${skuId}/inventory`, {
        method: 'PUT',
        body: { stockQuantity: qty },
      });
      showToast('Đã cập nhật tồn kho.', 'success');
      await loadShopData();
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Cập nhật tồn kho thất bại.', 'error');
    }
  };

  const handleDeleteProduct = async (productId: string) => {
    try {
      await apiRequest(`/api/products/${productId}`, { method: 'DELETE' });
      setProducts((prev) => prev.filter((p) => p.id !== productId));
      showToast('Đã xóa sản phẩm.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể xóa sản phẩm.', 'error');
    }
  };

  const handleCreateCollection = async (e: FormEvent) => {
    e.preventDefault();
    if (!shop) {
      return;
    }
    try {
      await apiRequest(`/api/shops/${shop.id}/collections`, {
        method: 'POST',
        body: { ...colForm, status: 'ACTIVE' },
      });
      setColForm({ name: '', description: '' });
      showToast('Đã tạo bộ sưu tập.', 'success');
      await loadShopData();
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Tạo bộ sưu tập thất bại.', 'error');
    }
  };

  const handleOrderTransition = async (shopOrderId: string, nextStatus: string) => {
    try {
      const updated = await apiRequest<ShopOrder>(`/api/seller/orders/${shopOrderId}/status`, {
        method: 'PATCH',
        body: { status: nextStatus },
      });
      setSellerOrders((prev) => prev.map((o) => (o.id === shopOrderId ? updated : o)));
      showToast(`Đã chuyển đơn sang ${nextStatus}.`, 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Cập nhật trạng thái đơn thất bại.', 'error');
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6">
        <div className="h-64 animate-pulse rounded-3xl bg-white border border-slate-200" />
      </div>
    );
  }

  if (noShop) {
    return (
      <div className="mx-auto max-w-xl px-4 py-12 sm:px-6">
        <form onSubmit={handleCreateShop} className="rounded-3xl border border-emerald-200 bg-white p-8 shadow-sm space-y-4">
          <div className="inline-flex h-12 w-12 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-700">
            <Store className="h-6 w-6" />
          </div>
          <h1 className="font-display text-2xl font-extrabold text-slate-900">Khởi tạo cửa hàng đầu tiên</h1>
          <p className="text-sm text-slate-600">Tài khoản Seller của bạn đã được duyệt. Hãy thiết lập gian hàng để bắt đầu đăng bán.</p>
          <input
            required
            placeholder="Tên cửa hàng"
            value={shopForm.name}
            onChange={(e) => setShopForm((p) => ({ ...p, name: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <textarea
            placeholder="Mô tả cửa hàng"
            value={shopForm.description}
            onChange={(e) => setShopForm((p) => ({ ...p, description: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <input
            required
            placeholder="Địa chỉ trụ sở"
            value={shopForm.address}
            onChange={(e) => setShopForm((p) => ({ ...p, address: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <input
            placeholder="Số điện thoại"
            value={shopForm.phone}
            onChange={(e) => setShopForm((p) => ({ ...p, phone: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <button type="submit" className="w-full rounded-xl bg-emerald-600 py-3 text-sm font-bold text-white hover:bg-emerald-700">
            Tạo gian hàng ngay
          </button>
        </form>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border border-emerald-200 bg-white p-5">
        <div>
          <div className="flex items-center gap-2.5">
            <h1 className="font-display text-xl font-extrabold text-slate-900">{shop?.name}</h1>
            {shop && <StatusBadge status={shop.status} />}
          </div>
          <p className="text-xs text-slate-500 mt-0.5">{shop?.address}</p>
        </div>

        <div className="flex flex-wrap gap-2">
          {[
            { id: 'products', label: `Sản phẩm (${products.length})`, icon: Package },
            { id: 'orders', label: `Đơn bán (${sellerOrders.length})`, icon: ClipboardList },
            { id: 'collections', label: `Bộ sưu tập (${collections.length})`, icon: Layers },
            { id: 'shop', label: 'Hồ sơ Shop', icon: Store },
          ].map((t) => {
            const Icon = t.icon;
            return (
              <button
                key={t.id}
                type="button"
                onClick={() => setTab(t.id as SellerTab)}
                className={`inline-flex items-center gap-1.5 rounded-xl px-3.5 py-2 text-xs font-bold ${
                  tab === t.id ? 'bg-emerald-600 text-white' : 'border border-slate-200 bg-white text-slate-700'
                }`}
              >
                <Icon className="h-4 w-4" />
                {t.label}
              </button>
            );
          })}
        </div>
      </div>

      {tab === 'products' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <form onSubmit={handleCreateProduct} className="lg:col-span-4 rounded-2xl border border-slate-200 bg-white p-5 space-y-3 self-start">
            <h2 className="font-display text-base font-bold text-slate-900">Đăng sản phẩm mới</h2>
            <input
              required
              placeholder="Tên sản phẩm"
              value={prodForm.name}
              onChange={(e) => setProdForm((p) => ({ ...p, name: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <textarea
              placeholder="Mô tả chi tiết"
              value={prodForm.description}
              onChange={(e) => setProdForm((p) => ({ ...p, description: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <select
              value={prodForm.categoryId}
              onChange={(e) => setProdForm((p) => ({ ...p, categoryId: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm bg-white"
            >
              <option value="">-- Chọn danh mục --</option>
              {categories.map((c) => (
                <option key={c.id} value={c.id}>{c.name}</option>
              ))}
            </select>
            <div className="grid grid-cols-2 gap-2">
              <input
                placeholder="Mã SKU"
                value={prodForm.skuCode}
                onChange={(e) => setProdForm((p) => ({ ...p, skuCode: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <input
                required
                placeholder="Phân loại"
                value={prodForm.variantDescription}
                onChange={(e) => setProdForm((p) => ({ ...p, variantDescription: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input
                required
                type="number"
                min={1000}
                placeholder="Giá (VND)"
                value={prodForm.price}
                onChange={(e) => setProdForm((p) => ({ ...p, price: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <input
                required
                type="number"
                min={0}
                placeholder="Tồn kho"
                value={prodForm.initialStock}
                onChange={(e) => setProdForm((p) => ({ ...p, initialStock: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
            </div>
            <div className="space-y-1.5">
              <label className="flex cursor-pointer items-center justify-center gap-2 rounded-xl border border-dashed border-emerald-300 bg-emerald-50/50 py-2.5 text-xs font-semibold text-emerald-800 hover:bg-emerald-50">
                <Upload className="h-4 w-4" />
                {uploading ? 'Đang tải lên MinIO...' : 'Tải ảnh sản phẩm lên MinIO'}
                <input type="file" accept="image/*" onChange={handleImageUpload} className="hidden" />
              </label>
              {prodForm.imageUrl && (
                <p className="truncate text-[11px] text-emerald-700 font-mono">{prodForm.imageUrl}</p>
              )}
            </div>
            <button type="submit" className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
              Đăng bán sản phẩm
            </button>
          </form>

          <div className="lg:col-span-8 space-y-3">
            {products.map((prod) => (
              <div key={prod.id} className="rounded-2xl border border-slate-200 bg-white p-4 space-y-3">
                <div className="flex items-start justify-between gap-4">
                  <div className="flex items-center gap-3">
                    {prod.images[0]?.url && (
                      <img src={prod.images[0].url} alt="" className="h-14 w-14 rounded-xl object-cover border border-slate-100" />
                    )}
                    <div>
                      <div className="flex items-center gap-2">
                        <h3 className="font-display text-sm font-bold text-slate-900">{prod.name}</h3>
                        <StatusBadge status={prod.status} />
                      </div>
                      <p className="text-xs text-slate-500">{prod.skus.length} SKU</p>
                    </div>
                  </div>
                  <button
                    type="button"
                    onClick={() => void handleDeleteProduct(prod.id)}
                    aria-label="Xóa sản phẩm"
                    className="rounded-lg p-2 text-slate-400 hover:bg-red-50 hover:text-red-600"
                  >
                    <Trash2 className="h-4 w-4" />
                  </button>
                </div>

                <div className="divide-y divide-slate-100 text-xs">
                  {prod.skus.map((sku) => (
                    <div key={sku.id} className="flex flex-wrap items-center justify-between gap-2 py-2">
                      <div>
                        <span className="font-semibold text-slate-900">{sku.variantDescription}</span>{' '}
                        <span className="font-mono text-slate-400">({sku.skuCode})</span> —{' '}
                        <strong className="text-orange-600">{formatVnd(sku.price)}</strong>
                      </div>
                      <div className="flex items-center gap-2">
                        <span className="text-slate-500">Khả dụng: {sku.availableStock}</span>
                        <input
                          type="number"
                          min={0}
                          value={stockDrafts[sku.id] ?? String(sku.stockQuantity)}
                          onChange={(e) => setStockDrafts((p) => ({ ...p, [sku.id]: e.target.value }))}
                          className="w-20 rounded-lg border border-slate-200 px-2 py-1 text-center font-semibold"
                        />
                        <button
                          type="button"
                          onClick={() => void handleUpdateStock(sku.id)}
                          className="rounded-lg bg-emerald-600 px-2.5 py-1 font-semibold text-white hover:bg-emerald-700"
                        >
                          Lưu kho
                        </button>
                      </div>
                    </div>
                  ))}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'orders' && (
        <div className="space-y-3">
          {sellerOrders.map((so) => {
            const nextStatuses = NEXT_ORDER_STATUS[so.status] ?? [];
            return (
              <div key={so.id} className="rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
                <div className="flex flex-wrap items-center justify-between gap-3">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-mono text-xs font-bold">ShopOrder #{so.id.slice(0, 8)}</span>
                      <StatusBadge status={so.status} />
                    </div>
                    <p className="text-xs text-slate-500 mt-0.5">
                      {formatDateTime(so.createdAt)} · Người nhận: {so.shippingRecipientName} ({so.shippingRecipientPhone})
                    </p>
                  </div>
                  <div className="flex flex-wrap items-center gap-2">
                    <span className="font-display text-base font-extrabold text-orange-600">
                      {formatVnd(so.subtotalAmount)}
                    </span>
                    {nextStatuses.map((st) => (
                      <button
                        key={st}
                        type="button"
                        onClick={() => void handleOrderTransition(so.id, st)}
                        className={`rounded-lg px-3 py-1.5 text-xs font-bold ${
                          st === 'CANCELLED'
                            ? 'border border-red-200 text-red-700 hover:bg-red-50'
                            : 'bg-emerald-600 text-white hover:bg-emerald-700'
                        }`}
                      >
                        Chuyển {st}
                      </button>
                    ))}
                  </div>
                </div>
                <div className="divide-y divide-slate-100 text-xs">
                  {so.items.map((item) => (
                    <div key={item.id} className="flex justify-between py-1.5">
                      <span>{item.productName} ({item.variantDescription}) × {item.quantity}</span>
                      <span className="font-semibold">{formatVnd(item.lineTotal)}</span>
                    </div>
                  ))}
                </div>
              </div>
            );
          })}
          {sellerOrders.length === 0 && (
            <p className="rounded-2xl border border-dashed border-slate-300 bg-white p-10 text-center text-sm text-slate-500">
              Chưa có đơn hàng nào cho gian hàng này.
            </p>
          )}
        </div>
      )}

      {tab === 'collections' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <form onSubmit={handleCreateCollection} className="lg:col-span-4 rounded-2xl border border-slate-200 bg-white p-5 space-y-3 self-start">
            <h2 className="font-display text-base font-bold text-slate-900">Tạo bộ sưu tập</h2>
            <input
              required
              placeholder="Tên bộ sưu tập"
              value={colForm.name}
              onChange={(e) => setColForm((p) => ({ ...p, name: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <textarea
              placeholder="Mô tả"
              value={colForm.description}
              onChange={(e) => setColForm((p) => ({ ...p, description: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <button type="submit" className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
              Tạo bộ sưu tập
            </button>
          </form>

          <div className="lg:col-span-8 space-y-3">
            {collections.map((col) => (
              <div key={col.id} className="rounded-2xl border border-slate-200 bg-white p-4 space-y-2">
                <div className="flex items-center justify-between">
                  <h3 className="font-display text-sm font-bold text-slate-900">{col.name}</h3>
                  <StatusBadge status={col.status} />
                </div>
                {col.description && <p className="text-xs text-slate-600">{col.description}</p>}
                <p className="text-xs text-slate-500">{col.items.length} sản phẩm trong bộ sưu tập</p>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'shop' && (
        <form onSubmit={handleUpdateShop} className="max-w-lg rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
          <h2 className="font-display text-lg font-bold text-slate-900">Thông tin gian hàng</h2>
          <input
            required
            value={shopForm.name}
            onChange={(e) => setShopForm((p) => ({ ...p, name: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <textarea
            value={shopForm.description}
            onChange={(e) => setShopForm((p) => ({ ...p, description: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <input
            required
            value={shopForm.address}
            onChange={(e) => setShopForm((p) => ({ ...p, address: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <input
            value={shopForm.phone}
            onChange={(e) => setShopForm((p) => ({ ...p, phone: e.target.value }))}
            className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
          />
          <button type="submit" className="rounded-xl bg-emerald-600 px-5 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
            Cập nhật gian hàng
          </button>
        </form>
      )}
    </div>
  );
}
