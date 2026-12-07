import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { Store, MapPin, Phone, Layers } from 'lucide-react';
import { apiRequest } from '../lib/api';
import type { PageResponse, Product, Shop, ShopCollection } from '../lib/types';
import { ProductCard } from '../components/ProductCard';
import { StatusBadge } from '../components/StatusBadge';

export function ShopPage() {
  const { shopId } = useParams();
  const [shop, setShop] = useState<Shop | null>(null);
  const [collections, setCollections] = useState<ShopCollection[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [selectedCollectionId, setSelectedCollectionId] = useState<string>('');
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!shopId) {
      return;
    }
    setLoading(true);
    Promise.all([
      apiRequest<Shop>(`/api/public/shops/${shopId}`, { auth: false }),
      apiRequest<ShopCollection[]>(`/api/public/shops/${shopId}/collections`, { auth: false }),
      apiRequest<PageResponse<Product>>(`/api/public/products?shopId=${shopId}&size=30`, { auth: false }),
    ])
      .then(([shopData, colData, prodData]) => {
        setShop(shopData);
        setCollections(colData);
        setProducts(prodData.content ?? []);
      })
      .finally(() => setLoading(false));
  }, [shopId]);

  if (loading) {
    return (
      <div className="mx-auto max-w-7xl px-4 py-10 sm:px-6">
        <div className="h-48 animate-pulse rounded-3xl bg-white border border-slate-200" />
      </div>
    );
  }

  if (!shop) {
    return (
      <div className="mx-auto max-w-xl px-4 py-16 text-center">
        <p className="font-display text-lg font-bold text-slate-900">Không tìm thấy cửa hàng</p>
        <Link to="/" className="mt-3 inline-block text-sm font-semibold text-emerald-700">
          Về trang chủ
        </Link>
      </div>
    );
  }

  const activeCollection = collections.find((c) => c.id === selectedCollectionId);
  const visibleProducts = activeCollection
    ? products.filter((p) => activeCollection.items.some((item) => item.productId === p.id))
    : products;

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 space-y-8">
      <section className="rounded-3xl border border-emerald-200 bg-white p-6 shadow-sm sm:p-8">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-start gap-4">
            <div className="flex h-16 w-16 shrink-0 items-center justify-center rounded-2xl bg-emerald-100 text-emerald-800">
              <Store className="h-8 w-8" />
            </div>
            <div>
              <div className="flex items-center gap-2.5">
                <h1 className="font-display text-2xl font-extrabold text-slate-900">{shop.name}</h1>
                <StatusBadge status={shop.status} />
              </div>
              {shop.description && <p className="mt-1 text-sm text-slate-600">{shop.description}</p>}
              <div className="mt-2.5 flex flex-wrap gap-4 text-xs font-medium text-slate-500">
                <span className="inline-flex items-center gap-1">
                  <MapPin className="h-3.5 w-3.5 text-emerald-600" /> {shop.address}
                </span>
                {shop.phone && (
                  <span className="inline-flex items-center gap-1">
                    <Phone className="h-3.5 w-3.5 text-emerald-600" /> {shop.phone}
                  </span>
                )}
              </div>
            </div>
          </div>
        </div>
      </section>

      {collections.length > 0 && (
        <div className="flex flex-wrap items-center gap-2">
          <span className="inline-flex items-center gap-1 text-xs font-bold text-slate-600 mr-1">
            <Layers className="h-4 w-4 text-emerald-700" /> Bộ sưu tập:
          </span>
          <button
            type="button"
            onClick={() => setSelectedCollectionId('')}
            className={`rounded-full border px-4 py-1.5 text-xs font-semibold ${
              !selectedCollectionId
                ? 'border-emerald-600 bg-emerald-600 text-white'
                : 'border-slate-200 bg-white text-slate-700'
            }`}
          >
            Tất cả ({products.length})
          </button>
          {collections.map((col) => (
            <button
              key={col.id}
              type="button"
              onClick={() => setSelectedCollectionId(col.id)}
              className={`rounded-full border px-4 py-1.5 text-xs font-semibold ${
                selectedCollectionId === col.id
                  ? 'border-emerald-600 bg-emerald-600 text-white'
                  : 'border-slate-200 bg-white text-slate-700'
              }`}
            >
              {col.name} ({col.items.length})
            </button>
          ))}
        </div>
      )}

      <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
        {visibleProducts.map((product) => (
          <ProductCard key={product.id} product={product} />
        ))}
      </div>
    </div>
  );
}
