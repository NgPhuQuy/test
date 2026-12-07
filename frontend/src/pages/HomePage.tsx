import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { Sparkles, ArrowRight, ShieldCheck, Truck, CreditCard, PackageSearch } from 'lucide-react';
import { apiRequest } from '../lib/api';
import type { Category, PageResponse, Product } from '../lib/types';
import { ProductCard } from '../components/ProductCard';

export function HomePage() {
  const [searchParams, setSearchParams] = useSearchParams();
  const queryParam = searchParams.get('q') || '';
  const categoryParam = searchParams.get('categoryId') || '';

  const [categories, setCategories] = useState<Category[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    apiRequest<Category[]>('/api/public/categories', { auth: false })
      .then(setCategories)
      .catch(() => setCategories([]));
  }, []);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    const params = new URLSearchParams();
    if (queryParam) {
      params.set('q', queryParam);
    }
    if (categoryParam) {
      params.set('categoryId', categoryParam);
    }
    params.set('size', '24');

    apiRequest<PageResponse<Product>>(`/api/public/products?${params.toString()}`, { auth: false })
      .then((res) => {
        if (active) {
          setProducts(res.content ?? []);
        }
      })
      .catch((err: unknown) => {
        if (active) {
          setError(err instanceof Error ? err.message : 'Không tải được danh sách sản phẩm.');
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, [queryParam, categoryParam]);

  const selectCategory = (id: string) => {
    const next = new URLSearchParams(searchParams);
    if (id) {
      next.set('categoryId', id);
    } else {
      next.delete('categoryId');
    }
    setSearchParams(next);
  };

  return (
    <div className="mx-auto max-w-7xl px-4 py-8 sm:px-6 space-y-10">
      <section className="relative overflow-hidden rounded-3xl border border-emerald-200 bg-gradient-to-br from-emerald-900 via-emerald-800 to-teal-900 px-6 py-10 text-white shadow-sm sm:px-10 sm:py-14">
        <div className="relative z-10 max-w-2xl space-y-5">
          <div className="inline-flex items-center gap-2 rounded-full bg-white/15 px-3.5 py-1 text-xs font-semibold text-emerald-100 backdrop-blur-sm">
            <Sparkles className="h-3.5 w-3.5 text-orange-300" />
            <span>Mua sắm minh bạch · Giữ hàng tức thì · Thanh toán VNPay</span>
          </div>
          <h1 className="font-display text-3xl font-extrabold leading-tight tracking-tight sm:text-5xl">
            Chọn lọc tinh gọn cho cuộc sống hiện đại
          </h1>
          <p className="text-sm leading-relaxed text-emerald-100/90 sm:text-base">
            Khám phá sản phẩm chính hãng từ các nhà bán hàng Việt đã được xác minh, giá niêm yết theo từng phân loại và đặt giữ tồn kho tự động khi thanh toán.
          </p>
          <div className="flex flex-wrap gap-3 pt-1">
            <a
              href="#catalog"
              className="inline-flex items-center gap-2 rounded-xl bg-orange-600 px-5 py-3 text-sm font-bold text-white shadow-sm hover:bg-orange-700 transition-colors"
            >
              Khám phá gian hàng
              <ArrowRight className="h-4 w-4" />
            </a>
            <Link
              to="/account"
              className="inline-flex items-center gap-2 rounded-xl border border-white/25 bg-white/10 px-5 py-3 text-sm font-semibold text-white hover:bg-white/20 transition-colors"
            >
              Mở gian hàng bán
            </Link>
          </div>
        </div>

        <div className="mt-8 grid grid-cols-1 gap-3 border-t border-white/15 pt-6 sm:grid-cols-3">
          <div className="flex items-center gap-3 text-xs text-emerald-100">
            <ShieldCheck className="h-5 w-5 text-emerald-300 shrink-0" />
            <span>Xác thực danh tính nhà bán hàng & kiểm toán giao dịch</span>
          </div>
          <div className="flex items-center gap-3 text-xs text-emerald-100">
            <Truck className="h-5 w-5 text-emerald-300 shrink-0" />
            <span>Tách đơn thông minh theo từng cửa hàng</span>
          </div>
          <div className="flex items-center gap-3 text-xs text-emerald-100">
            <CreditCard className="h-5 w-5 text-emerald-300 shrink-0" />
            <span>Hỗ trợ cổng thanh toán VNPay HMAC-SHA512</span>
          </div>
        </div>
      </section>

      <section id="catalog" className="space-y-6">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <h2 className="font-display text-2xl font-bold text-slate-900">
              {queryParam ? `Kết quả cho "${queryParam}"` : 'Sản phẩm nổi bật'}
            </h2>
            <p className="text-sm text-slate-600">
              {loading ? 'Đang tải danh mục...' : `Hiển thị ${products.length} sản phẩm đang mở bán`}
            </p>
          </div>
          {(queryParam || categoryParam) && (
            <button
              type="button"
              onClick={() => setSearchParams({})}
              className="self-start rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Xóa bộ lọc
            </button>
          )}
        </div>

        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            onClick={() => selectCategory('')}
            className={`rounded-full border px-4 py-1.5 text-xs font-semibold transition-colors ${
              !categoryParam
                ? 'border-emerald-600 bg-emerald-600 text-white'
                : 'border-slate-200 bg-white text-slate-700 hover:border-emerald-300'
            }`}
          >
            Tất cả danh mục
          </button>
          {categories.map((cat) => (
            <button
              key={cat.id}
              type="button"
              onClick={() => selectCategory(cat.id)}
              className={`rounded-full border px-4 py-1.5 text-xs font-semibold transition-colors ${
                categoryParam === cat.id
                  ? 'border-emerald-600 bg-emerald-600 text-white'
                  : 'border-slate-200 bg-white text-slate-700 hover:border-emerald-300'
              }`}
            >
              {cat.name}
            </button>
          ))}
        </div>

        {error && (
          <div className="rounded-2xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
            {error}
          </div>
        )}

        {loading ? (
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {Array.from({ length: 8 }).map((_, idx) => (
              <div key={idx} className="h-72 animate-pulse rounded-2xl border border-slate-200 bg-white p-4">
                <div className="h-40 rounded-xl bg-slate-100" />
                <div className="mt-4 h-4 w-2/3 rounded bg-slate-100" />
                <div className="mt-2 h-4 w-1/3 rounded bg-slate-100" />
              </div>
            ))}
          </div>
        ) : products.length === 0 ? (
          <div className="flex flex-col items-center justify-center rounded-2xl border border-dashed border-slate-300 bg-white py-16 text-center">
            <PackageSearch className="h-12 w-12 text-slate-400" />
            <h3 className="mt-3 font-display text-lg font-bold text-slate-900">Chưa tìm thấy sản phẩm phù hợp</h3>
            <p className="mt-1 text-sm text-slate-500">Thử từ khóa khác hoặc chuyển về tất cả danh mục.</p>
          </div>
        ) : (
          <div className="grid grid-cols-1 gap-5 sm:grid-cols-2 lg:grid-cols-4">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
