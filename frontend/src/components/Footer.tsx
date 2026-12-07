import { Leaf } from 'lucide-react';
import { Link } from 'react-router-dom';

export function Footer() {
  return (
    <footer className="mt-16 border-t border-emerald-100 bg-white">
      <div className="mx-auto flex max-w-7xl flex-col gap-6 px-4 py-10 sm:flex-row sm:items-center sm:justify-between sm:px-6">
        <div className="flex items-center gap-2.5">
          <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-emerald-600 text-white">
            <Leaf className="h-4 w-4" />
          </span>
          <div>
            <p className="font-display text-sm font-bold text-emerald-950">EeasyShopping</p>
            <p className="text-xs text-slate-500">Nền tảng thương mại điện tử đa gian hàng · Kiến trúc Microservices</p>
          </div>
        </div>
        <div className="flex flex-wrap gap-5 text-xs font-medium text-slate-600">
          <Link to="/" className="hover:text-emerald-700">Khám phá</Link>
          <Link to="/cart" className="hover:text-emerald-700">Giỏ hàng</Link>
          <Link to="/orders" className="hover:text-emerald-700">Đơn hàng</Link>
          <Link to="/account" className="hover:text-emerald-700">Đăng ký bán hàng</Link>
        </div>
      </div>
    </footer>
  );
}
