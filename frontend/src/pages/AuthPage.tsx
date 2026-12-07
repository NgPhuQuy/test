import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Leaf, KeyRound, MailCheck } from 'lucide-react';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';

export function AuthPage({ mode }: { mode: 'login' | 'register' }) {
  const navigate = useNavigate();
  const { login, register, verifyEmail, loginWithGoogleMock } = useAuth();
  const { showToast } = useToast();

  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [pendingVerifyToken, setPendingVerifyToken] = useState<string | null>(null);
  const [manualVerifyToken, setManualVerifyToken] = useState('');
  const [busy, setBusy] = useState(false);

  const handleLoginSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await login(email, password);
      showToast(`Xin chào ${res.user.fullName}!`, 'success');
      if (res.user.roles.includes('ADMIN')) {
        navigate('/admin');
      } else if (res.user.roles.includes('SELLER')) {
        navigate('/seller');
      } else {
        navigate('/');
      }
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Đăng nhập thất bại.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleRegisterSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setBusy(true);
    try {
      const reg = await register({ email, password, fullName, phone: phone || undefined });
      if (reg.verificationToken) {
        setPendingVerifyToken(reg.verificationToken);
        setManualVerifyToken(reg.verificationToken);
        showToast('Đăng ký thành công! Vui lòng xác minh email để kích hoạt đầy đủ quyền.', 'success');
      } else {
        showToast('Đăng ký thành công! Vui lòng kiểm tra email để xác thực.', 'success');
        navigate('/login');
      }
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Đăng ký thất bại.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const handleVerifyAndLogin = async () => {
    setBusy(true);
    try {
      await verifyEmail(manualVerifyToken.trim());
      await login(email, password);
      showToast('Đã xác minh email và đăng nhập thành công!', 'success');
      navigate('/');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Xác minh thất bại.', 'error');
    } finally {
      setBusy(false);
    }
  };

  const fillDemo = async (demoEmail: string, demoPassword: string) => {
    setEmail(demoEmail);
    setPassword(demoPassword);
    setBusy(true);
    try {
      const res = await login(demoEmail, demoPassword);
      showToast(`Đã đăng nhập nhanh với ${res.user.email}`, 'success');
      if (res.user.roles.includes('ADMIN')) {
        navigate('/admin');
      } else if (res.user.roles.includes('SELLER')) {
        navigate('/seller');
      } else {
        navigate('/');
      }
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể đăng nhập tài khoản mẫu.', 'error');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="mx-auto flex min-h-[75vh] max-w-4xl items-center px-4 py-10 sm:px-6">
      <div className="grid w-full grid-cols-1 overflow-hidden rounded-3xl border border-emerald-200 bg-white shadow-sm md:grid-cols-12">
        <div className="flex flex-col justify-between bg-emerald-900 p-8 text-white md:col-span-5">
          <div className="space-y-4">
            <div className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-white/15">
              <Leaf className="h-6 w-6 text-emerald-200" />
            </div>
            <h1 className="font-display text-2xl font-extrabold">
              {mode === 'login' ? 'Chào mừng trở lại' : 'Tham gia EeasyShopping'}
            </h1>
            <p className="text-sm text-emerald-100/85 leading-relaxed">
              Một tài khoản duy nhất cho hành trình mua sắm, mở gian hàng người bán và quản trị hệ thống minh bạch.
            </p>
          </div>

          {mode === 'login' && (
            <div className="mt-8 space-y-2 border-t border-white/15 pt-5">
              <p className="text-xs font-bold text-emerald-200">Đăng nhập nhanh tài khoản Demo:</p>
              <div className="grid grid-cols-1 gap-2">
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void fillDemo('customer@eeasyshopping.local', 'Customer@123456')}
                  className="rounded-xl bg-white/10 px-3 py-2 text-left text-xs font-semibold hover:bg-white/20 transition-colors"
                >
                  Khách hàng · customer@eeasyshopping.local
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void fillDemo('seller@eeasyshopping.local', 'Seller@123456')}
                  className="rounded-xl bg-white/10 px-3 py-2 text-left text-xs font-semibold hover:bg-white/20 transition-colors"
                >
                  Người bán · seller@eeasyshopping.local
                </button>
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void fillDemo('admin@eeasyshopping.local', 'Admin@123456')}
                  className="rounded-xl bg-orange-600/90 px-3 py-2 text-left text-xs font-semibold hover:bg-orange-600 transition-colors"
                >
                  Quản trị viên · admin@eeasyshopping.local
                </button>
              </div>
            </div>
          )}
        </div>

        <div className="p-8 md:col-span-7">
          {pendingVerifyToken ? (
            <div className="space-y-4">
              <div className="inline-flex h-11 w-11 items-center justify-center rounded-xl bg-emerald-100 text-emerald-700">
                <MailCheck className="h-6 w-6" />
              </div>
              <h2 className="font-display text-xl font-bold text-slate-900">Xác minh email của bạn</h2>
              <p className="text-sm text-slate-600">
                Hệ thống đã cấp mã xác minh môi trường dev cho <strong>{email}</strong>. Nhấn xác nhận để hoàn tất đăng nhập.
              </p>
              <input
                value={manualVerifyToken}
                onChange={(e) => setManualVerifyToken(e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 font-mono text-xs"
              />
              <button
                type="button"
                disabled={busy}
                onClick={() => void handleVerifyAndLogin()}
                className="w-full rounded-xl bg-emerald-600 py-3 text-sm font-bold text-white hover:bg-emerald-700"
              >
                Xác minh & Đăng nhập ngay
              </button>
            </div>
          ) : mode === 'login' ? (
            <form onSubmit={handleLoginSubmit} className="space-y-4">
              <h2 className="font-display text-xl font-bold text-slate-900">Đăng nhập tài khoản</h2>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Email</label>
                <input
                  required
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@example.com"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Mật khẩu</label>
                <input
                  required
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <button
                type="submit"
                disabled={busy}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-emerald-600 py-3 text-sm font-bold text-white hover:bg-emerald-700 disabled:opacity-50"
              >
                <KeyRound className="h-4 w-4" />
                {busy ? 'Đang xử lý...' : 'Đăng nhập'}
              </button>

              <button
                type="button"
                disabled={busy}
                onClick={() => {
                  const targetEmail = email.trim() || `khach.${Date.now()}@gmail.com`;
                  void loginWithGoogleMock(targetEmail, 'Khách Google').then(() => {
                    showToast('Đăng nhập Google thành công!', 'success');
                    navigate('/');
                  }).catch((err: unknown) => {
                    showToast(err instanceof Error ? err.message : 'Google login thất bại.', 'error');
                  });
                }}
                className="w-full rounded-xl border border-slate-200 bg-white py-2.5 text-sm font-semibold text-slate-700 hover:bg-slate-50"
              >
                Tiếp tục với Google
              </button>

              <p className="text-center text-xs text-slate-500 pt-2">
                Chưa có tài khoản?{' '}
                <Link to="/register" className="font-bold text-emerald-700 hover:underline">
                  Đăng ký ngay
                </Link>
              </p>
            </form>
          ) : (
            <form onSubmit={handleRegisterSubmit} className="space-y-4">
              <h2 className="font-display text-xl font-bold text-slate-900">Tạo tài khoản mới</h2>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Họ và tên</label>
                <input
                  required
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder="Nguyễn Văn A"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Email</label>
                <input
                  required
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="name@example.com"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Số điện thoại</label>
                <input
                  value={phone}
                  onChange={(e) => setPhone(e.target.value)}
                  placeholder="0901234567"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <div className="space-y-1">
                <label className="block text-xs font-semibold text-slate-600">Mật khẩu (tối thiểu 8 ký tự)</label>
                <input
                  required
                  minLength={8}
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  placeholder="••••••••"
                  className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
                />
              </div>
              <button
                type="submit"
                disabled={busy}
                className="w-full rounded-xl bg-emerald-600 py-3 text-sm font-bold text-white hover:bg-emerald-700 disabled:opacity-50"
              >
                {busy ? 'Đang đăng ký...' : 'Đăng ký tài khoản'}
              </button>
              <p className="text-center text-xs text-slate-500 pt-2">
                Đã có tài khoản?{' '}
                <Link to="/login" className="font-bold text-emerald-700 hover:underline">
                  Đăng nhập
                </Link>
              </p>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
