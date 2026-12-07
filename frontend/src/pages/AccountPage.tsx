import { useEffect, useState, type FormEvent } from 'react';
import { User, MapPin, Bell, Store, Trash2, Check } from 'lucide-react';
import { apiRequest } from '../lib/api';
import { formatDateTime } from '../lib/format';
import type { Address, NotificationItem, SellerApplication } from '../lib/types';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { StatusBadge } from '../components/StatusBadge';

type TabKey = 'profile' | 'addresses' | 'notifications' | 'seller';

export function AccountPage() {
  const { user, hasRole, refreshProfile } = useAuth();
  const { showToast } = useToast();

  const [tab, setTab] = useState<TabKey>('profile');
  const [profileForm, setProfileForm] = useState({ fullName: user?.fullName ?? '', phone: user?.phone ?? '' });
  const [addresses, setAddresses] = useState<Address[]>([]);
  const [addrForm, setAddrForm] = useState({
    recipientName: '',
    phone: '',
    street: '',
    ward: '',
    district: '',
    city: 'TP. Hồ Chí Minh',
    isDefault: false,
  });
  const [notifications, setNotifications] = useState<NotificationItem[]>([]);
  const [applications, setApplications] = useState<SellerApplication[]>([]);
  const [sellerForm, setSellerForm] = useState({
    shopName: '',
    businessLicense: '',
    idCardNumber: '',
    taxCode: '',
    contactPhone: '',
    address: '',
  });

  useEffect(() => {
    if (user) {
      setProfileForm({ fullName: user.fullName, phone: user.phone ?? '' });
    }
  }, [user]);

  useEffect(() => {
    if (tab === 'addresses') {
      apiRequest<Address[]>('/api/addresses').then(setAddresses).catch(() => undefined);
    } else if (tab === 'notifications') {
      apiRequest<NotificationItem[]>('/api/notifications').then(setNotifications).catch(() => undefined);
    } else if (tab === 'seller') {
      apiRequest<SellerApplication[]>('/api/seller-applications/me')
        .then(setApplications)
        .catch(() => undefined);
    }
  }, [tab]);

  const handleSaveProfile = async (e: FormEvent) => {
    e.preventDefault();
    try {
      await apiRequest('/api/users/me', { method: 'PATCH', body: profileForm });
      await refreshProfile();
      showToast('Đã cập nhật thông tin cá nhân.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Cập nhật thất bại.', 'error');
    }
  };

  const handleCreateAddress = async (e: FormEvent) => {
    e.preventDefault();
    try {
      const created = await apiRequest<Address>('/api/addresses', { method: 'POST', body: addrForm });
      setAddresses((prev) => [created, ...prev]);
      setAddrForm({
        recipientName: '',
        phone: '',
        street: '',
        ward: '',
        district: '',
        city: 'TP. Hồ Chí Minh',
        isDefault: false,
      });
      showToast('Đã thêm địa chỉ mới.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Thêm địa chỉ thất bại.', 'error');
    }
  };

  const handleDeleteAddress = async (id: string) => {
    try {
      await apiRequest(`/api/addresses/${id}`, { method: 'DELETE' });
      setAddresses((prev) => prev.filter((a) => a.id !== id));
      showToast('Đã xóa địa chỉ.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể xóa địa chỉ.', 'error');
    }
  };

  const handleMarkRead = async (id: string) => {
    try {
      const updated = await apiRequest<NotificationItem>(`/api/notifications/${id}/read`, { method: 'PATCH' });
      setNotifications((prev) => prev.map((n) => (n.id === id ? updated : n)));
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Không thể đánh dấu đã đọc.', 'error');
    }
  };

  const handleApplySeller = async (e: FormEvent) => {
    e.preventDefault();
    try {
      const created = await apiRequest<SellerApplication>('/api/seller-applications', {
        method: 'POST',
        body: sellerForm,
      });
      setApplications((prev) => [created, ...prev]);
      showToast('Đã gửi hồ sơ đăng ký bán hàng.', 'success');
    } catch (err: unknown) {
      showToast(err instanceof Error ? err.message : 'Gửi hồ sơ thất bại.', 'error');
    }
  };

  return (
    <div className="mx-auto max-w-5xl px-4 py-8 sm:px-6 space-y-6">
      <div>
        <h1 className="font-display text-2xl font-extrabold text-slate-900">Tài khoản của tôi</h1>
        <p className="text-sm text-slate-600">
          {user?.email} · Vai trò: <span className="font-semibold text-emerald-800">{user?.roles.join(', ')}</span>
        </p>
      </div>

      <div className="flex flex-wrap gap-2 border-b border-slate-200 pb-3">
        {[
          { key: 'profile', label: 'Hồ sơ', icon: User },
          { key: 'addresses', label: 'Sổ địa chỉ', icon: MapPin },
          { key: 'notifications', label: 'Thông báo', icon: Bell },
          { key: 'seller', label: 'Đăng ký bán hàng', icon: Store },
        ].map((item) => {
          const Icon = item.icon;
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => setTab(item.key as TabKey)}
              className={`inline-flex items-center gap-2 rounded-xl px-4 py-2 text-sm font-semibold transition-colors ${
                tab === item.key
                  ? 'bg-emerald-600 text-white'
                  : 'bg-white text-slate-700 border border-slate-200 hover:border-emerald-300'
              }`}
            >
              <Icon className="h-4 w-4" />
              {item.label}
            </button>
          );
        })}
      </div>

      {tab === 'profile' && (
        <form onSubmit={handleSaveProfile} className="max-w-lg rounded-2xl border border-slate-200 bg-white p-6 space-y-4">
          <h2 className="font-display text-lg font-bold text-slate-900">Thông tin cá nhân</h2>
          <div className="space-y-1">
            <label className="block text-xs font-semibold text-slate-600">Họ và tên</label>
            <input
              required
              value={profileForm.fullName}
              onChange={(e) => setProfileForm((p) => ({ ...p, fullName: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
            />
          </div>
          <div className="space-y-1">
            <label className="block text-xs font-semibold text-slate-600">Số điện thoại</label>
            <input
              value={profileForm.phone}
              onChange={(e) => setProfileForm((p) => ({ ...p, phone: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3.5 py-2.5 text-sm"
            />
          </div>
          <button
            type="submit"
            className="rounded-xl bg-emerald-600 px-5 py-2.5 text-sm font-bold text-white hover:bg-emerald-700"
          >
            Lưu thay đổi
          </button>
        </form>
      )}

      {tab === 'addresses' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <div className="lg:col-span-7 space-y-3">
            {addresses.map((addr) => (
              <div key={addr.id} className="flex items-start justify-between gap-4 rounded-2xl border border-slate-200 bg-white p-4">
                <div className="text-sm">
                  <p className="font-bold text-slate-900">
                    {addr.recipientName} · {addr.phone}
                    {addr.isDefault && (
                      <span className="ml-2 rounded-full bg-emerald-100 px-2 py-0.5 text-[11px] font-semibold text-emerald-800">
                        Mặc định
                      </span>
                    )}
                  </p>
                  <p className="text-xs text-slate-600 mt-1">{addr.fullAddress}</p>
                </div>
                <button
                  type="button"
                  onClick={() => void handleDeleteAddress(addr.id)}
                  aria-label="Xóa địa chỉ"
                  className="rounded-lg p-2 text-slate-400 hover:bg-red-50 hover:text-red-600"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
            {addresses.length === 0 && (
              <p className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
                Chưa có địa chỉ nào được lưu.
              </p>
            )}
          </div>

          <form onSubmit={handleCreateAddress} className="lg:col-span-5 rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
            <h2 className="font-display text-base font-bold text-slate-900">Thêm địa chỉ mới</h2>
            <input
              required
              placeholder="Người nhận"
              value={addrForm.recipientName}
              onChange={(e) => setAddrForm((p) => ({ ...p, recipientName: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <input
              required
              placeholder="Số điện thoại"
              value={addrForm.phone}
              onChange={(e) => setAddrForm((p) => ({ ...p, phone: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <input
              required
              placeholder="Số nhà, đường"
              value={addrForm.street}
              onChange={(e) => setAddrForm((p) => ({ ...p, street: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <div className="grid grid-cols-2 gap-2">
              <input
                placeholder="Phường / Xã"
                value={addrForm.ward}
                onChange={(e) => setAddrForm((p) => ({ ...p, ward: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <input
                required
                placeholder="Quận / Huyện"
                value={addrForm.district}
                onChange={(e) => setAddrForm((p) => ({ ...p, district: e.target.value }))}
                className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
            </div>
            <input
              required
              placeholder="Tỉnh / Thành phố"
              value={addrForm.city}
              onChange={(e) => setAddrForm((p) => ({ ...p, city: e.target.value }))}
              className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
            />
            <label className="flex items-center gap-2 text-xs font-medium text-slate-700">
              <input
                type="checkbox"
                checked={addrForm.isDefault}
                onChange={(e) => setAddrForm((p) => ({ ...p, isDefault: e.target.checked }))}
              />
              Đặt làm địa chỉ mặc định
            </label>
            <button type="submit" className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
              Lưu địa chỉ
            </button>
          </form>
        </div>
      )}

      {tab === 'notifications' && (
        <div className="space-y-3">
          {notifications.map((noti) => (
            <div
              key={noti.id}
              className={`flex items-start justify-between gap-4 rounded-2xl border p-4 ${
                noti.isRead ? 'border-slate-200 bg-white' : 'border-emerald-200 bg-emerald-50/50'
              }`}
            >
              <div>
                <div className="flex items-center gap-2">
                  <span className="font-display text-sm font-bold text-slate-900">{noti.title}</span>
                  {!noti.isRead && <span className="h-2 w-2 rounded-full bg-orange-600" />}
                </div>
                <p className="mt-1 text-sm text-slate-600">{noti.content}</p>
                <p className="mt-1 text-xs text-slate-400">{formatDateTime(noti.createdAt)}</p>
              </div>
              {!noti.isRead && (
                <button
                  type="button"
                  onClick={() => void handleMarkRead(noti.id)}
                  className="inline-flex items-center gap-1 rounded-lg border border-emerald-200 bg-white px-3 py-1.5 text-xs font-semibold text-emerald-800 hover:bg-emerald-50 shrink-0"
                >
                  <Check className="h-3.5 w-3.5" /> Đánh dấu đã đọc
                </button>
              )}
            </div>
          ))}
          {notifications.length === 0 && (
            <p className="rounded-2xl border border-dashed border-slate-300 bg-white p-8 text-center text-sm text-slate-500">
              Chưa có thông báo nào.
            </p>
          )}
        </div>
      )}

      {tab === 'seller' && (
        <div className="grid grid-cols-1 gap-6 lg:grid-cols-12">
          <div className="lg:col-span-6 space-y-3">
            <h2 className="font-display text-lg font-bold text-slate-900">Hồ sơ đăng ký bán hàng của bạn</h2>
            {hasRole('SELLER') && (
              <div className="rounded-2xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-950">
                Tài khoản đã được cấp quyền <strong>SELLER</strong>. Bạn có thể quản lý gian hàng tại mục <strong>Kênh Người Bán</strong>.
              </div>
            )}
            {applications.map((app) => (
              <div key={app.id} className="rounded-2xl border border-slate-200 bg-white p-4 space-y-1.5 text-sm">
                <div className="flex items-center justify-between">
                  <span className="font-bold text-slate-900">{app.shopName}</span>
                  <StatusBadge status={app.status} />
                </div>
                <p className="text-xs text-slate-500">CCCD: {app.idCardNumber} · SĐT: {app.contactPhone}</p>
                <p className="text-xs text-slate-600">{app.address}</p>
                {app.rejectionReason && (
                  <p className="text-xs font-semibold text-red-700">Lý do từ chối: {app.rejectionReason}</p>
                )}
              </div>
            ))}
          </div>

          {!hasRole('SELLER') && (
            <form onSubmit={handleApplySeller} className="lg:col-span-6 rounded-2xl border border-slate-200 bg-white p-5 space-y-3">
              <h2 className="font-display text-base font-bold text-slate-900">Nộp hồ sơ mở gian hàng</h2>
              <input
                required
                placeholder="Tên gian hàng dự kiến"
                value={sellerForm.shopName}
                onChange={(e) => setSellerForm((p) => ({ ...p, shopName: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <input
                required
                placeholder="Số CCCD / CMND"
                value={sellerForm.idCardNumber}
                onChange={(e) => setSellerForm((p) => ({ ...p, idCardNumber: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <div className="grid grid-cols-2 gap-2">
                <input
                  placeholder="Mã số thuế (tùy chọn)"
                  value={sellerForm.taxCode}
                  onChange={(e) => setSellerForm((p) => ({ ...p, taxCode: e.target.value }))}
                  className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
                />
                <input
                  placeholder="Giấy phép ĐKKD"
                  value={sellerForm.businessLicense}
                  onChange={(e) => setSellerForm((p) => ({ ...p, businessLicense: e.target.value }))}
                  className="rounded-xl border border-slate-200 px-3 py-2 text-sm"
                />
              </div>
              <input
                required
                placeholder="Số điện thoại liên hệ"
                value={sellerForm.contactPhone}
                onChange={(e) => setSellerForm((p) => ({ ...p, contactPhone: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <input
                required
                placeholder="Địa chỉ trụ sở / kho hàng"
                value={sellerForm.address}
                onChange={(e) => setSellerForm((p) => ({ ...p, address: e.target.value }))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm"
              />
              <button type="submit" className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white hover:bg-emerald-700">
                Gửi hồ sơ xét duyệt
              </button>
            </form>
          )}
        </div>
      )}
    </div>
  );
}
