import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ShoppingBag,
  Search,
  Store,
  ShieldCheck,
  User,
  Package,
  LogOut,
  Menu,
  X,
  Leaf,
} from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useCart } from '../context/CartContext';

export function Navbar() {
  const { user, isAuthenticated, hasRole, logout } = useAuth();
  const { totalItemsCount } = useCart();
  const navigate = useNavigate();
  const [query, setQuery] = useState('');
  const [mobileOpen, setMobileOpen] = useState(false);

  const handleSearch = (e: FormEvent) => {
    e.preventDefault();
    const trimmed = query.trim();
    navigate(trimmed ? `/?q=${encodeURIComponent(trimmed)}` : '/');
    setMobileOpen(false);
  };

  const handleLogout = async () => {
    await logout();
    navigate('/');
    setMobileOpen(false);
  };

  return (
    <header className="sticky top-0 z-40 border-b border-emerald-100 bg-white/95 backdrop-blur-md">
      <div className="mx-auto flex max-w-7xl items-center justify-between gap-4 px-4 py-3 sm:px-6">
        <Link to="/" className="flex items-center gap-2.5 shrink-0 group">
          <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-emerald-600 text-white shadow-sm transition-colors group-hover:bg-emerald-700">
            <Leaf className="h-5 w-5" />
          </span>
          <div className="flex flex-col leading-none">
            <span className="font-display text-lg font-extrabold tracking-tight text-emerald-950">
              EeasyShopping
            </span>
            <span className="text-[11px] font-medium text-emerald-700">Chợ Việt Tinh Gọn</span>
          </div>
        </Link>

        <form onSubmit={handleSearch} className="hidden md:flex flex-1 max-w-md items-center">
          <div className="relative w-full">
            <Search className="pointer-events-none absolute left-3.5 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Tìm sản phẩm, phụ kiện, thương hiệu..."
              aria-label="Tìm kiếm sản phẩm"
              className="w-full rounded-full border border-slate-200 bg-slate-50 py-2 pl-10 pr-20 text-sm text-slate-900 placeholder:text-slate-400 focus:border-emerald-500 focus:bg-white focus:outline-none"
            />
            <button
              type="submit"
              className="absolute right-1.5 top-1/2 -translate-y-1/2 rounded-full bg-emerald-600 px-3.5 py-1 text-xs font-semibold text-white hover:bg-emerald-700 transition-colors"
            >
              Tìm
            </button>
          </div>
        </form>

        <nav className="hidden md:flex items-center gap-2">
          {isAuthenticated && hasRole('SELLER') && (
            <Link
              to="/seller"
              className="inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-semibold text-emerald-900 hover:bg-emerald-50 transition-colors"
            >
              <Store className="h-4 w-4 text-emerald-600" />
              Kênh Người Bán
            </Link>
          )}

          {isAuthenticated && hasRole('ADMIN') && (
            <Link
              to="/admin"
              className="inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-semibold text-slate-800 hover:bg-slate-100 transition-colors"
            >
              <ShieldCheck className="h-4 w-4 text-orange-600" />
              Quản Trị
            </Link>
          )}

          {isAuthenticated && (
            <Link
              to="/orders"
              className="inline-flex items-center gap-1.5 rounded-lg px-3 py-2 text-sm font-semibold text-slate-700 hover:bg-slate-100 transition-colors"
            >
              <Package className="h-4 w-4 text-slate-600" />
              Đơn Hàng
            </Link>
          )}

          <Link
            to="/cart"
            aria-label="Giỏ hàng"
            className="relative inline-flex items-center gap-1.5 rounded-lg border border-emerald-200 bg-emerald-50/70 px-3 py-2 text-sm font-semibold text-emerald-950 hover:bg-emerald-100 transition-colors"
          >
            <ShoppingBag className="h-4 w-4 text-emerald-700" />
            <span>Giỏ</span>
            {totalItemsCount > 0 && (
              <span className="inline-flex min-w-5 items-center justify-center rounded-full bg-orange-600 px-1.5 py-0.5 text-[11px] font-bold text-white">
                {totalItemsCount}
              </span>
            )}
          </Link>

          {isAuthenticated && user ? (
            <div className="flex items-center gap-1.5 pl-1">
              <Link
                to="/account"
                className="inline-flex items-center gap-2 rounded-lg border border-slate-200 px-3 py-2 text-sm font-semibold text-slate-800 hover:border-emerald-300 hover:bg-emerald-50/40 transition-colors"
              >
                <User className="h-4 w-4 text-emerald-700" />
                <span className="max-w-32 truncate">{user.fullName}</span>
              </Link>
              <button
                type="button"
                onClick={handleLogout}
                title="Đăng xuất"
                aria-label="Đăng xuất"
                className="inline-flex h-9 w-9 items-center justify-center rounded-lg border border-slate-200 text-slate-500 hover:border-red-200 hover:bg-red-50 hover:text-red-700 transition-colors"
              >
                <LogOut className="h-4 w-4" />
              </button>
            </div>
          ) : (
            <div className="flex items-center gap-2 pl-1">
              <Link
                to="/login"
                className="rounded-lg px-3.5 py-2 text-sm font-semibold text-emerald-900 hover:bg-emerald-50 transition-colors"
              >
                Đăng nhập
              </Link>
              <Link
                to="/register"
                className="rounded-lg bg-emerald-600 px-3.5 py-2 text-sm font-semibold text-white shadow-sm hover:bg-emerald-700 transition-colors"
              >
                Đăng ký
              </Link>
            </div>
          )}
        </nav>

        <div className="flex md:hidden items-center gap-2">
          <Link
            to="/cart"
            aria-label="Giỏ hàng"
            className="relative inline-flex items-center justify-center rounded-lg border border-emerald-200 bg-emerald-50 p-2 text-emerald-900"
          >
            <ShoppingBag className="h-5 w-5" />
            {totalItemsCount > 0 && (
              <span className="absolute -right-1.5 -top-1.5 inline-flex min-w-5 items-center justify-center rounded-full bg-orange-600 px-1 text-[10px] font-bold text-white">
                {totalItemsCount}
              </span>
            )}
          </Link>
          <button
            type="button"
            onClick={() => setMobileOpen((v) => !v)}
            aria-label="Mở menu"
            className="inline-flex items-center justify-center rounded-lg border border-slate-200 p-2 text-slate-700"
          >
            {mobileOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {mobileOpen && (
        <div className="border-t border-slate-100 bg-white px-4 py-3 md:hidden space-y-3">
          <form onSubmit={handleSearch} className="flex gap-2">
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Tìm kiếm sản phẩm..."
              className="flex-1 rounded-lg border border-slate-200 px-3 py-2 text-sm"
            />
            <button type="submit" className="rounded-lg bg-emerald-600 px-4 py-2 text-sm font-semibold text-white">
              Tìm
            </button>
          </form>
          <div className="flex flex-col gap-1 text-sm font-semibold">
            {isAuthenticated ? (
              <>
                <Link to="/orders" onClick={() => setMobileOpen(false)} className="rounded-lg px-3 py-2 hover:bg-slate-50">
                  Đơn hàng của tôi
                </Link>
                <Link to="/account" onClick={() => setMobileOpen(false)} className="rounded-lg px-3 py-2 hover:bg-slate-50">
                  Tài khoản ({user?.fullName})
                </Link>
                {hasRole('SELLER') && (
                  <Link to="/seller" onClick={() => setMobileOpen(false)} className="rounded-lg px-3 py-2 text-emerald-800 hover:bg-emerald-50">
                    Kênh Người Bán
                  </Link>
                )}
                {hasRole('ADMIN') && (
                  <Link to="/admin" onClick={() => setMobileOpen(false)} className="rounded-lg px-3 py-2 text-orange-700 hover:bg-orange-50">
                    Quản Trị Hệ Thống
                  </Link>
                )}
                <button
                  type="button"
                  onClick={handleLogout}
                  className="rounded-lg px-3 py-2 text-left text-red-700 hover:bg-red-50"
                >
                  Đăng xuất
                </button>
              </>
            ) : (
              <>
                <Link to="/login" onClick={() => setMobileOpen(false)} className="rounded-lg px-3 py-2 hover:bg-slate-50">
                  Đăng nhập
                </Link>
                <Link to="/register" onClick={() => setMobileOpen(false)} className="rounded-lg bg-emerald-600 px-3 py-2 text-center text-white">
                  Đăng ký
                </Link>
              </>
            )}
          </div>
        </div>
      )}
    </header>
  );
}
