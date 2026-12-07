import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Store, PackageCheck } from 'lucide-react';
import { formatVnd } from '../lib/format';
import type { Product } from '../lib/types';

export function ProductCard({ product }: { product: Product }) {
  const [imgFailed, setImgFailed] = useState(false);
  const activeSkus = product.skus.filter((s) => s.status === 'ACTIVE');
  const displaySkus = activeSkus.length > 0 ? activeSkus : product.skus;
  const minPrice =
    displaySkus.length > 0 ? Math.min(...displaySkus.map((s) => Number(s.price))) : null;
  const totalStock = displaySkus.reduce((acc, s) => acc + Math.max(0, s.availableStock), 0);
  const coverUrl = product.images[0]?.url;

  return (
    <Link
      to={`/products/${product.id}`}
      className="group flex flex-col overflow-hidden rounded-2xl border border-slate-200/90 bg-white transition-all duration-200 hover:-translate-y-0.5 hover:border-emerald-300 hover:shadow-md"
    >
      <div className="relative aspect-[4/3] w-full overflow-hidden bg-emerald-50">
        {coverUrl && !imgFailed ? (
          <img
            src={coverUrl}
            alt={product.name}
            loading="lazy"
            onError={() => setImgFailed(true)}
            className="h-full w-full object-cover transition-transform duration-300 group-hover:scale-105"
          />
        ) : (
          <div className="flex h-full w-full items-center justify-center text-emerald-700/40">
            <PackageCheck className="h-12 w-12" />
          </div>
        )}
        {totalStock <= 0 ? (
          <span className="absolute left-3 top-3 rounded-full bg-slate-900/80 px-2.5 py-1 text-[11px] font-semibold text-white">
            Tạm hết hàng
          </span>
        ) : totalStock <= 5 ? (
          <span className="absolute left-3 top-3 rounded-full bg-orange-600 px-2.5 py-1 text-[11px] font-semibold text-white">
            Chỉ còn {totalStock}
          </span>
        ) : null}
      </div>

      <div className="flex flex-1 flex-col justify-between p-4">
        <div>
          <div className="flex items-center gap-1.5 text-xs font-medium text-emerald-700">
            <Store className="h-3.5 w-3.5 shrink-0" />
            <span className="truncate">{product.shopName}</span>
          </div>
          <h3 className="mt-1.5 line-clamp-2 font-display text-base font-bold text-slate-900 group-hover:text-emerald-800">
            {product.name}
          </h3>
        </div>

        <div className="mt-4 flex items-baseline justify-between gap-2 border-t border-slate-100 pt-3">
          <span className="font-display text-lg font-extrabold text-orange-600">
            {formatVnd(minPrice)}
          </span>
          <span className="text-xs font-medium text-slate-500">
            {displaySkus.length} phân loại
          </span>
        </div>
      </div>
    </Link>
  );
}
